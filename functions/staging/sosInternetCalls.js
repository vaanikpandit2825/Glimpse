"use strict";
const { randomUUID } = require("node:crypto");
const { database } = require("./firebase");
const { validKey } = require("./createSos");
const {
    getActiveEvent,
    isAuthorizedRecipient
} = require("./sosNotifications");
const MAX_CALL_ROUNDS = 5;
const RING_DURATION_MS = 30000;
const ROUND_INTERVAL_MS = 90000;
const MAX_ESCALATION_AGE_MS = 15 * 60 * 1000;
function isCallingEnabled() {
    return process.env.GLIMPSE_STAGING_SOS_ENABLED === "true" &&
        process.env.GLIMPSE_STAGING_PUSH_ENABLED === "true" &&
        process.env.GLIMPSE_STAGING_CALLS_ENABLED === "true";
}
function getCallRef(senderUid, eventId) {
    return database.ref(
        `sosInternetCalls/${senderUid}/${eventId}`
    );
}
async function getEligibleRecipients(senderUid, eventId) {
    const event = await getActiveEvent(senderUid, eventId);
    if (!event) {
        return [];
    }
    const recipients = Object.entries(event.recipientUids || {})
        .filter(([uid, enabled]) =>
            validKey(uid) &&
            uid !== senderUid &&
            enabled === true
        )
        .map(([uid]) => uid);
    const eligible = [];
    for (const recipientUid of recipients) {
        if (
            await isAuthorizedRecipient(
                senderUid,
                eventId,
                recipientUid
            )
        ) {
            eligible.push(recipientUid);
        }
    }
    return eligible;
}
async function stopInternetCalls(
    senderUid,
    eventId,
    reason
) {
    if (!validKey(senderUid) || !validKey(eventId)) {
        return;
    }
    const allowedReasons = [
        "acknowledged",
        "inactive",
        "expired",
        "retry_limit_reached",
        "no_eligible_recipients"
    ];
    if (!allowedReasons.includes(reason)) {
        throw new Error("Invalid call stop reason");
    }
    await getCallRef(senderUid, eventId).transaction(
        current => {
            if (!current || current.status === "stopped") {
                return;
            }
            const now = Date.now();
            const sessions = {};
            for (
                const [uid, session]
                of Object.entries(current.sessions || {})
            ) {
                sessions[uid] = {
                    ...session,
                    status: [
                        "offered",
                        "ringing",
                        "answered",
                        "connecting",
                        "connected"
                    ].includes(session.status)
                        ? "ended"
                        : session.status,
                    updatedAt: now
                };
            }
            return {
                ...current,
                sessions,
                status: "stopped",
                stopReason: reason,
                stoppedAt: now,
                nextRoundAt: 0,
                updatedAt: now
            };
        },
        undefined,
        false
    );
}
async function getStopReason(senderUid, eventId) {
    const [eventSnapshot, acknowledgmentSnapshot] =
        await Promise.all([
            database.ref(
                `sosEvents/${senderUid}/${eventId}`
            ).get(),
            database.ref(
                `sosAcknowledgements/${senderUid}/${eventId}`
            ).get()
        ]);
    const event = eventSnapshot.val();
    if (acknowledgmentSnapshot.exists()) {
        return "acknowledged";
    }
    if (
        !event ||
        event.id !== eventId ||
        event.userUid !== senderUid ||
        event.status !== "active"
    ) {
        return "inactive";
    }
    const age = Date.now() - event.createdAt;
    if (
        !Number.isSafeInteger(event.createdAt) ||
        age < 0 ||
        age > MAX_ESCALATION_AGE_MS
    ) {
        return "expired";
    }
    return null;
}
async function initializeInternetCalls(senderUid, eventId) {
    if (
        !isCallingEnabled() ||
        !validKey(senderUid) ||
        !validKey(eventId)
    ) {
        return false;
    }
    const escalationSnapshot = await database
        .ref(`sosEscalationState/${senderUid}/${eventId}`)
        .get();
    const escalation = escalationSnapshot.val();
    if (
        escalation?.status !== "awaiting_calls" ||
        escalation.lastCompletedStage !== 2 ||
        !(await getActiveEvent(senderUid, eventId))
    ) {
        return false;
    }
    const result = await getCallRef(
        senderUid,
        eventId
    ).transaction(
        current => {
            if (current) {
                return;
            }
            const now = Date.now();
            return {
                senderUid,
                eventId,
                status: "waiting",
                round: 0,
                nextRoundAt: now,
                createdAt: now,
                updatedAt: now
            };
        },
        undefined,
        false
    );
    return result.committed;
}
async function createCallRound(senderUid, eventId) {
    if (
        !isCallingEnabled() ||
        !validKey(senderUid) ||
        !validKey(eventId)
    ) {
        return null;
    }
    const reason = await getStopReason(senderUid, eventId);
    if (reason) {
        await stopInternetCalls(senderUid, eventId, reason);
        return null;
    }
    const ref = getCallRef(senderUid, eventId);
    const current = (await ref.get()).val();
    if (
        !current ||
        current.status !== "waiting" ||
        !Number.isSafeInteger(current.round) ||
        current.nextRoundAt > Date.now()
    ) {
        return null;
    }
    if (current.round >= MAX_CALL_ROUNDS) {
        await stopInternetCalls(
            senderUid,
            eventId,
            "retry_limit_reached"
        );
        return null;
    }
    const recipients = await getEligibleRecipients(
        senderUid,
        eventId
    );
    if (recipients.length === 0) {
        await stopInternetCalls(
            senderUid,
            eventId,
            "no_eligible_recipients"
        );
        return null;
    }
    const nextRound = current.round + 1;
    const sessionIds = Object.fromEntries(
        recipients.map(uid => [uid, randomUUID()])
    );
    if (!(await getActiveEvent(senderUid, eventId))) {
        return null;
    }
    const result = await ref.transaction(
        latest => {
            const now = Date.now();
            if (
                !latest ||
                latest.status !== "waiting" ||
                latest.round !== current.round ||
                latest.nextRoundAt > now ||
                nextRound > MAX_CALL_ROUNDS
            ) {
                return;
            }
            const sessions = {};
            for (const recipientUid of recipients) {
                sessions[recipientUid] = {
                    callId: sessionIds[recipientUid],
                    senderUid,
                    recipientUid,
                    eventId,
                    round: nextRound,
                    status: "offered",
                    createdAt: now,
                    expiresAt: now + RING_DURATION_MS,
                    updatedAt: now
                };
            }
            return {
                ...latest,
                status: "ringing",
                round: nextRound,
                roundStartedAt: now,
                ringUntil: now + RING_DURATION_MS,
                nextRoundAt: now + ROUND_INTERVAL_MS,
                sessions,
                updatedAt: now
            };
        },
        undefined,
        false
    );
    if (!result.committed) {
        return null;
    }
    const stopReason = await getStopReason(
        senderUid,
        eventId
    );
    if (stopReason) {
        await stopInternetCalls(
            senderUid,
            eventId,
            stopReason
        );
        return null;
    }
    return result.snapshot.val();
}
async function expireCallRound(senderUid, eventId) {
    const ref = getCallRef(senderUid, eventId);
    await ref.transaction(
        current => {
            const now = Date.now();
            if (
                !current ||
                current.status !== "ringing" ||
                current.ringUntil > now
            ) {
                return;
            }
            const sessions = {};
            for (
                const [uid, session]
                of Object.entries(current.sessions || {})
            ) {
                sessions[uid] = {
                    ...session,
                    status: [
                        "offered",
                        "ringing"
                    ].includes(session.status)
                        ? "missed"
                        : session.status,
                    updatedAt: now
                };
            }
            const exhausted = current.round >= MAX_CALL_ROUNDS;
            return {
                ...current,
                sessions,
                status: exhausted ? "stopped" : "waiting",
                stopReason: exhausted
                    ? "retry_limit_reached"
                    : null,
                nextRoundAt: exhausted
                    ? 0
                    : Math.max(now, current.nextRoundAt || 0),
                roundFinishedAt: now,
                updatedAt: now
            };
        },
        undefined,
        false
    );
}
async function reconcileInternetCalls(senderUid, eventId) {
    if (
        !isCallingEnabled() ||
        !validKey(senderUid) ||
        !validKey(eventId)
    ) {
        return null;
    }
    const reason = await getStopReason(senderUid, eventId);
    if (reason) {
        await stopInternetCalls(senderUid, eventId, reason);
        return null;
    }
    const ref = getCallRef(senderUid, eventId);
    let state = (await ref.get()).val();
    if (!state) {
        await initializeInternetCalls(senderUid, eventId);
        state = (await ref.get()).val();
    }
    if (!state || state.status === "stopped") {
        return null;
    }
    if (
        state.status === "ringing" &&
        state.ringUntil <= Date.now()
    ) {
        await expireCallRound(senderUid, eventId);
        state = (await ref.get()).val();
    }
    if (
        state?.status === "waiting" &&
        state.nextRoundAt <= Date.now()
    ) {
        await createCallRound(senderUid, eventId);
        state = (await ref.get()).val();
    }
    return state || null;
}
module.exports = {
    isCallingEnabled,
    initializeInternetCalls,
    createCallRound,
    expireCallRound,
    stopInternetCalls,
    reconcileInternetCalls
};