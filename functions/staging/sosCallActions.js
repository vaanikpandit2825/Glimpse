"use strict";
const { database } = require("./firebase");
const { validKey } = require("./createSos");
const {
    getActiveEvent,
    isAuthorizedRecipient
} = require("./sosNotifications");
const {
    isCallingEnabled
} = require("./sosInternetCalls");
const CONNECTION_TIMEOUT_MS = 60000;
const MAX_CALL_ROUNDS = 5;
function getCallRef(senderUid, eventId) {
    return database.ref(
        `sosInternetCalls/${senderUid}/${eventId}`
    );
}
async function processRecipientAction(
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
        ![`${session.callId}:answer`, `${session.callId}:decline`].includes(session.response)
    ) {
        return false;
    }
    if (
        !(await isAuthorizedRecipient(
            senderUid,
            eventId,
            recipientUid
        ))
    ) {
        return false;
    }
    const result = await getCallRef(
        senderUid,
        eventId
    ).transaction(
        current => {
            const now = Date.now();
            const latest = current?.sessions?.[recipientUid];
            if (
                !current ||
                current.status !== "ringing" ||
                current.ringUntil <= now ||
                !latest ||
                latest.callId !== session.callId ||
                latest.response !== session.response ||
                latest.expiresAt <= now ||
                !["offered", "ringing"].includes(latest.status)
            ) {
                return;
            }
            const sessions = {
                ...current.sessions
            };
            if (latest.response === `${latest.callId}:decline`) {
                sessions[recipientUid] = {
                    ...latest,
                    status: "declined",
                    responseProcessedAt: now,
                    updatedAt: now
                };
                return {
                    ...current,
                    sessions,
                    updatedAt: now
                };
            }
            for (
                const [uid, otherSession]
                of Object.entries(sessions)
            ) {
                if (uid === recipientUid) {
                    sessions[uid] = {
                        ...otherSession,
                        status: "answered",
                        answeredAt: now,
                        expiresAt: now + CONNECTION_TIMEOUT_MS,
                        responseProcessedAt: now,
                        updatedAt: now
                    };
                } else if (
                    ["offered", "ringing"].includes(
                        otherSession.status
                    )
                ) {
                    sessions[uid] = {
                        ...otherSession,
                        status: "ended",
                        endReason: "answered_elsewhere",
                        updatedAt: now
                    };
                }
            }
            return {
                ...current,
                sessions,
                status: "connecting",
                selectedRecipientUid: recipientUid,
                selectedCallId: latest.callId,
                answeredAt: now,
                connectionDeadline:
                    now + CONNECTION_TIMEOUT_MS,
                updatedAt: now
            };
        },
        undefined,
        false
    );
    return result.committed;
}
async function expireConnectingCall(senderUid, eventId) {
    await getCallRef(senderUid, eventId).transaction(
        current => {
            const now = Date.now();
            if (
                !current ||
                current.status !== "connecting" ||
                current.connectionDeadline > now
            ) {
                return;
            }
            const sessions = {
                ...current.sessions
            };
            const uid = current.selectedRecipientUid;
            if (uid && sessions[uid]) {
                sessions[uid] = {
                    ...sessions[uid],
                    status: "ended",
                    endReason: "connection_timeout",
                    updatedAt: now
                };
            }
            const exhausted =
                current.round >= MAX_CALL_ROUNDS;
            return {
                ...current,
                sessions,
                status: exhausted ? "stopped" : "waiting",
                stopReason: exhausted
                    ? "retry_limit_reached"
                    : null,
                selectedRecipientUid: null,
                selectedCallId: null,
                connectionDeadline: null,
                nextRoundAt: exhausted
                    ? 0
                    : Math.max(
                        now,
                        current.nextRoundAt || 0
                    ),
                updatedAt: now
            };
        },
        undefined,
        false
    );
}
async function processCallActions(senderUid, eventId) {
    if (
        !isCallingEnabled() ||
        !validKey(senderUid) ||
        !validKey(eventId) ||
        !(await getActiveEvent(senderUid, eventId))
    ) {
        return;
    }
    const snapshot = await getCallRef(
        senderUid,
        eventId
    ).get();
    const state = snapshot.val();
    if (!state) {
        return;
    }
    if (state.status === "connecting") {
        if (state.connectionDeadline <= Date.now()) {
            await expireConnectingCall(
                senderUid,
                eventId
            );
        }
        return;
    }
    if (state.status !== "ringing") {
        return;
    }
    for (
        const [recipientUid, session]
        of Object.entries(state.sessions || {})
    ) {
        if (
            !["offered", "ringing"].includes(
                session.status
            ) ||
            ![
                `${session.callId}:answer`,
                `${session.callId}:decline`
            ].includes(session.response)
        ) {
            continue;
        }
        const committed = await processRecipientAction(
            senderUid,
            eventId,
            recipientUid,
            session
        );
        if (committed && latest.response === `${latest.callId}:decline`) {
            break;
        }
    }
}
module.exports = {
    processCallActions
};