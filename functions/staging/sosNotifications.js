"use strict";
const { auth, database, messaging } = require("./firebase");
const { validKey } = require("./createSos");
const MAX_ESCALATION_AGE_MS = 15 * 60 * 1000;
const MAX_BATCH_SIZE = 500;
async function getActiveEvent(senderUid, eventId) {
    if (
        process.env.GLIMPSE_STAGING_SOS_ENABLED !== "true" ||
        process.env.GLIMPSE_STAGING_PUSH_ENABLED !== "true" ||
        !validKey(senderUid) ||
        !validKey(eventId)
    ) {
        return null;
    }
    const [eventSnapshot, acknowledgmentSnapshot] =
        await Promise.all([
            database.ref(`sosEvents/${senderUid}/${eventId}`).get(),
            database.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get()
        ]);
    const event = eventSnapshot.val();
    const age = Date.now() - event?.createdAt;
    if (
        !event ||
        event.id !== eventId ||
        event.userUid !== senderUid ||
        event.status !== "active" ||
        acknowledgmentSnapshot.exists() ||
        !Number.isSafeInteger(event.createdAt) ||
        age < 0 ||
        age > MAX_ESCALATION_AGE_MS
    ) {
        return null;
    }
    return event;
}
async function isAuthorizedRecipient(senderUid, eventId, recipientUid) {
    if (
        !validKey(recipientUid) ||
        recipientUid === senderUid
    ) {
        return false;
    }
    const event = await getActiveEvent(senderUid, eventId);
    if (!event || event.recipientUids?.[recipientUid] !== true) {
        return false;
    }
    const contactSnapshot = await database
        .ref(`emergencyContacts/${senderUid}/${recipientUid}`)
        .get();
    if (contactSnapshot.val()?.status !== "accepted") {
        return false;
    }
    try {
        const user = await auth.getUser(recipientUid);
        return !user.disabled;
    } catch (error) {
        if (error.code === "auth/user-not-found") {
            return false;
        }
        throw error;
    }
}
async function getRecipientTokens(recipientUid) {
    const snapshot = await database
        .ref(`fcmTokens/${recipientUid}`)
        .get();
    return Object.entries(snapshot.val() || {})
        .filter(([token, enabled]) =>
            enabled === true &&
            typeof token === "string" &&
            token.length > 0 &&
            token.length <= 4096 &&
            token.trim() === token
        )
        .map(([token]) => token);
}
async function recordNotificationResult(senderUid, eventId, stage, result) {
    const statusRef = database.ref(
        `sosPublicStatus/${senderUid}/${eventId}/notifications/${stage}`
    );
    await statusRef.transaction(
        current => ({
            acceptedByFcm: Math.max(
                Number.isSafeInteger(current?.acceptedByFcm)
                    ? current.acceptedByFcm
                    : 0,
                result.acceptedByFcm
            ),
            failedByFcm: result.failedByFcm,
            eligibleRecipients: result.eligibleRecipients,
            simulated: false,
            interrupted: result.interrupted,
            updatedAt: Date.now()
        }),
        undefined,
        false
    );
}
async function sendSosNotificationStage(
    senderUid,
    eventId,
    stage,
    messageType
) {
    if (
        !validKey(senderUid) ||
        !validKey(eventId) ||
        ![1, 2].includes(stage) ||
        !validKey(messageType)
    ) {
        throw new Error("Invalid SOS notification parameters");
    }
    if (
        process.env.GLIMPSE_STAGING_SOS_ENABLED !== "true" ||
        process.env.GLIMPSE_STAGING_PUSH_ENABLED !== "true"
    ) {
        throw new Error("Staging push delivery is disabled");
    }
    const result = {
        acceptedByFcm: 0,
        failedByFcm: 0,
        eligibleRecipients: 0,
        interrupted: false
    };
    const event = await getActiveEvent(senderUid, eventId);
    if (!event) {
        return {
            ...result,
            interrupted: true
        };
    }
    const recipientUids = Object.entries(event.recipientUids || {})
        .filter(([uid, enabled]) =>
            validKey(uid) &&
            uid !== senderUid &&
            enabled === true
        )
        .map(([uid]) => uid);
    const usedTokens = new Set();
    try {
        for (const recipientUid of recipientUids) {
            if (!(await getActiveEvent(senderUid, eventId))) {
                result.interrupted = true;
                break;
            }
            if (
                !(await isAuthorizedRecipient(
                    senderUid,
                    eventId,
                    recipientUid
                ))
            ) {
                continue;
            }
            result.eligibleRecipients++;
            const tokens = (await getRecipientTokens(recipientUid))
                .filter(token => !usedTokens.has(token));
            for (
                let index = 0;
                index < tokens.length;
                index += MAX_BATCH_SIZE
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
                const batch = tokens.slice(
                    index,
                    index + MAX_BATCH_SIZE
                );
                for (const token of batch) {
                    usedTokens.add(token);
                }
                try {
                    const response = await messaging.sendEachForMulticast({
                        tokens: batch,
                        data: {
                            type: messageType,
                            senderUid,
                            eventId,
                            recipientUid,
                            stage: String(stage)
                        },
                        android: {
                            priority: "high",
                            ttl: stage === 1 ? 30000 : 60000
                        }
                    });
                    result.acceptedByFcm += response.successCount;
                    result.failedByFcm += response.failureCount;
                } catch (error) {
                    result.failedByFcm += batch.length;
                    console.error("SOS notification batch failed");
                }
            }
        }
        if (!(await getActiveEvent(senderUid, eventId))) {
            result.interrupted = true;
        }
    } finally {
        try {
            await recordNotificationResult(
                senderUid,
                eventId,
                stage,
                result
            );
        } catch (error) {
            console.error("Unable to record SOS notification status");
        }
    }
    return result;
}
module.exports = {
    getActiveEvent,
    isAuthorizedRecipient,
    getRecipientTokens,
    sendSosNotificationStage
};s