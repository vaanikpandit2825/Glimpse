"use strict";
const { randomUUID } = require("node:crypto");
const { database, messaging } = require("./firebase");
const { validKey } = require("./createSos");
const { processCallActions } = require("./sosCallActions");
const {
    isAuthorizedRecipient,
    getRecipientTokens
} = require("./sosNotifications");
const {
    isCallingEnabled,
    reconcileInternetCalls
} = require("./sosInternetCalls");
const POLL_INTERVAL_MS = 1000;
const NOTIFICATION_LEASE_MS = 10000;
const MAX_NOTIFICATION_ATTEMPTS = 2;
let running = false;
let processing = false;
let timer = null;
function getSessionRef(senderUid, eventId, recipientUid) {
    return database.ref(
        `sosInternetCalls/${senderUid}/${eventId}/sessions/${recipientUid}`
    );
}
function isRingingSession(session, callId) {
    return Boolean(
        session &&
        session.callId === callId &&
        ["offered", "ringing"].includes(session.status) &&
        Number.isSafeInteger(session.expiresAt) &&
        session.expiresAt > Date.now()
    );
}
async function claimNotification(ref, callId) {
    const leaseId = randomUUID();
    const result = await ref.transaction(
        current => {
            const now = Date.now();
            if (
                !isRingingSession(current, callId) ||
                current.notificationStatus === "sent" ||
                (current.notificationAttempts || 0) >=
                    MAX_NOTIFICATION_ATTEMPTS ||
                (current.notificationLeaseUntil || 0) > now ||
                (current.notificationRetryAt || 0) > now
            ) {
                return;
            }
            return {
                ...current,
                notificationStatus: "processing",
                notificationAttempts:
                    (current.notificationAttempts || 0) + 1,
                notificationLeaseId: leaseId,
                notificationLeaseUntil:
                    now + NOTIFICATION_LEASE_MS
            };
        },
        undefined,
        false
    );
    return result.committed ? leaseId : null;
}
async function finishNotification(
    ref,
    callId,
    leaseId,
    accepted,
    failed
) {
    await ref.transaction(
        current => {
            if (
                !isRingingSession(current, callId) ||
                current.notificationLeaseId !== leaseId
            ) {
                return;
            }
            return {
                ...current,
                notificationStatus: accepted > 0
                    ? "sent"
                    : "failed",
                notificationAccepted: accepted,
                notificationFailed: failed,
                notificationLeaseId: null,
                notificationLeaseUntil: null,
                notificationRetryAt: accepted > 0
                    ? 0
                    : Date.now() + 3000,
                updatedAt: Date.now()
            };
        },
        undefined,
        false
    );
}
async function sendIncomingCall(
    senderUid,
    eventId,
    recipientUid,
    session
) {
    if (
        !isCallingEnabled() ||
        !validKey(senderUid) ||
        !validKey(eventId) ||
        !validKey(recipientUid) ||
        !validKey(session?.callId) ||
        session.senderUid !== senderUid ||
        session.recipientUid !== recipientUid ||
        session.eventId !== eventId ||
        !isRingingSession(session, session.callId)
    ) {
        return;
    }
    if (
        !(await isAuthorizedRecipient(
            senderUid,
            eventId,
            recipientUid
        ))
    ) {
        return;
    }
    const ref = getSessionRef(
        senderUid,
        eventId,
        recipientUid
    );
    const leaseId = await claimNotification(
        ref,
        session.callId
    );
    if (!leaseId) {
        return;
    }
    let accepted = 0;
    let failed = 0;
    try {
        const tokens = [...new Set(
            await getRecipientTokens(recipientUid)
        )];
        for (
            let index = 0;
            index < tokens.length;
            index += 500
        ) {
            if (
                !(await isAuthorizedRecipient(
                    senderUid,
                    eventId,
                    recipientUid
                ))
            ) {
                break;
            }
            const latest = (await ref.get()).val();
            if (
                !isRingingSession(latest, session.callId) ||
                latest.notificationLeaseId !== leaseId ||
                latest.notificationLeaseUntil <= Date.now()
            ) {
                break;
            }
            const ttl = latest.expiresAt - Date.now();
            if (ttl <= 0) {
                break;
            }
            const batch = tokens.slice(index, index + 500);
            try {
                const response =
                    await messaging.sendEachForMulticast({
                        tokens: batch,
                        data: {
                            type: "SOS_CALL",
                            senderUid,
                            recipientUid,
                            eventId,
                            callId: session.callId,
                            round: String(session.round),
                            expiresAt: String(latest.expiresAt)
                        },
                        android: {
                            priority: "high",
                            ttl
                        }
                    });
                accepted += response.successCount;
                failed += response.failureCount;
            } catch (error) {
                failed += batch.length;
                console.error("Emergency call invitation failed");
            }
        }
    } finally {
        await finishNotification(
            ref,
            session.callId,
            leaseId,
            accepted,
            failed
        );
    }
}
async function processCall(senderUid, eventId) {
    await processCallActions(senderUid, eventId);
    const state = await reconcileInternetCalls(
        senderUid,
        eventId
    );
    if (!state || state.status !== "ringing") {
        return;
    }
    for (
        const [recipientUid, session]
        of Object.entries(state.sessions || {})
    ) {
        if (!running || !isCallingEnabled()) {
            break;
        }
        await sendIncomingCall(
            senderUid,
            eventId,
            recipientUid,
            session
        );
    }
}
async function processCalls() {
    if (!running || processing) {
        return;
    }
    processing = true;
    try {
        if (!isCallingEnabled()) {
            return;
        }
        const [escalationSnapshot, callsSnapshot] =
            await Promise.all([
                database.ref("sosEscalationState").get(),
                database.ref("sosInternetCalls").get()
            ]);
        const targets = new Map();
        for (
            const [senderUid, events]
            of Object.entries(escalationSnapshot.val() || {})
        ) {
            if (!validKey(senderUid)) {
                continue;
            }
            for (
                const [eventId, state]
                of Object.entries(events || {})
            ) {
                if (
                    validKey(eventId) &&
                    state?.status === "awaiting_calls"
                ) {
                    targets.set(
                        `${senderUid}:${eventId}`,
                        { senderUid, eventId }
                    );
                }
            }
        }
        for (
            const [senderUid, events]
            of Object.entries(callsSnapshot.val() || {})
        ) {
            if (!validKey(senderUid)) {
                continue;
            }
            for (
                const [eventId, state]
                of Object.entries(events || {})
            ) {
                if (
                    validKey(eventId) &&
                    state &&
                    state.status !== "stopped"
                ) {
                    targets.set(
                        `${senderUid}:${eventId}`,
                        { senderUid, eventId }
                    );
                }
            }
        }
        for (const target of targets.values()) {
            if (!running || !isCallingEnabled()) {
                break;
            }
            try {
                await processCall(
                    target.senderUid,
                    target.eventId
                );
            } catch (error) {
                console.error("Emergency call processing failed");
            }
        }
    } catch (error) {
        console.error("Emergency call scheduler cycle failed");
    } finally {
        processing = false;
        if (running) {
            timer = setTimeout(
                processCalls,
                POLL_INTERVAL_MS
            );
        }
    }
}
function startCallNotifications() {
    if (running) {
        return;
    }
    if (!isCallingEnabled()) {
        throw new Error("Staging emergency calling is disabled");
    }
    running = true;
    console.log("Emergency call scheduler started");
    void processCalls();
}
async function stopCallNotifications() {
    running = false;
    if (timer) {
        clearTimeout(timer);
        timer = null;
    }
    while (processing) {
        await new Promise(resolve => setTimeout(resolve, 100));
    }
    console.log("Emergency call scheduler stopped");
}
module.exports = {
    startCallNotifications,
    stopCallNotifications
};