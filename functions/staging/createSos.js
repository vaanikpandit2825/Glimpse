"use strict";
const { auth, database } = require("./firebase");
const { HttpsError } = require("firebase-functions/v2/https");
const CREATION_WINDOW_MS = 5 * 60 * 1000;
const MAX_CREATIONS_PER_WINDOW = 5;
const REQUEST_MAX_AGE_MS = 120000;
function validKey(value) {
    return typeof value === "string" &&
        /^[A-Za-z0-9_-]{1,128}$/.test(value) &&
        !["__proto__", "constructor", "prototype"].includes(value);
}
function validEvent(event, id, uid) {
    return validKey(id) &&
        event &&
        event.id === id &&
        event.userUid === uid;
}
function findActiveEvent(events, uid) {
    return Object.entries(events || {})
        .filter(([id, event]) =>
            validEvent(event, id, uid) &&
            event.status === "active"
        )
        .map(([, event]) => event)
        .sort((a, b) => b.createdAt - a.createdAt)[0] || null;
}
function getCreationLimit(events, uid, now) {
    const recent = Object.entries(events || {})
        .filter(([id, event]) =>
            validEvent(event, id, uid) &&
            Number.isSafeInteger(event.createdAt) &&
            event.createdAt > now - CREATION_WINDOW_MS &&
            event.createdAt <= now
        )
        .map(([, event]) => event.createdAt)
        .sort((a, b) => a - b);
    if (recent.length < MAX_CREATIONS_PER_WINDOW) {
        return 0;
    }
    return Math.max(
        1,
        Math.ceil(
            (recent[recent.length - MAX_CREATIONS_PER_WINDOW] +
                CREATION_WINDOW_MS - now) / 1000
        )
    );
}
function requireCreationLimit(events, uid, now) {
    const retryAfterSeconds = getCreationLimit(events, uid, now);
    if (retryAfterSeconds > 0) {
        throw new HttpsError(
            "resource-exhausted",
            `Too many new SOS requests. Try again in ${retryAfterSeconds} seconds. If you need immediate help, contact emergency services directly.`,
            { retryAfterSeconds }
        );
    }
}
function sanitizeLocation(location, now) {
    if (
        !location ||
        !Number.isFinite(location.latitude) ||
        !Number.isFinite(location.longitude) ||
        !Number.isSafeInteger(location.timestamp) ||
        location.latitude < -90 ||
        location.latitude > 90 ||
        location.longitude < -180 ||
        location.longitude > 180 ||
        location.timestamp <= 0 ||
        location.timestamp > now
    ) {
        return {};
    }
    return {
        latitude: location.latitude,
        longitude: location.longitude,
        locationTimestamp: location.timestamp
    };
}
function validateRequest(uid, request) {
    const now = Date.now();
    if (
        !validKey(uid) ||
        !request ||
        !validKey(request.requestId) ||
        request.type !== "create_sos" ||
        request.status !== "pending" ||
        !Number.isSafeInteger(request.createdAt) ||
        !Number.isSafeInteger(request.authTime) ||
        request.authTime <= 0 ||
        request.authTime * 1000 > request.createdAt + 1000 ||
        request.createdAt > now ||
        now - request.createdAt > REQUEST_MAX_AGE_MS
    ) {
        throw new HttpsError(
            "failed-precondition",
            "Invalid or expired SOS request"
        );
    }
}
async function requireEnabledUser(uid, request) {
    validateRequest(uid, request);
    let user;
    try {
        user = await auth.getUser(uid);
    } catch (error) {
        if (error.code === "auth/user-not-found") {
            throw new HttpsError(
                "unauthenticated",
                "User account unavailable"
            );
        }
        throw error;
    }
    if (user.disabled) {
        throw new HttpsError(
            "permission-denied",
            "User account disabled"
        );
    }
    const validAfter = Date.parse(user.tokensValidAfterTime || "");
    if (
        Number.isFinite(validAfter) &&
        request.authTime < Math.floor(validAfter / 1000)
    ) {
        throw new HttpsError(
            "unauthenticated",
            "Authentication session expired"
        );
    }
}
function validateExistingRequest(events, uid, requestId) {
    if (!Object.prototype.hasOwnProperty.call(events, requestId)) {
        return;
    }
    const event = events[requestId];
    if (
        !validEvent(event, requestId, uid) ||
        event.status !== "active"
    ) {
        throw new HttpsError(
            "failed-precondition",
            "This emergency request has already ended"
        );
    }
}
async function getApprovedRecipients(uid) {
    const snapshot = await database
        .ref(`emergencyContacts/${uid}`)
        .get();
    return Object.fromEntries(
        Object.entries(snapshot.val() || {})
            .filter(([contactUid, contact]) =>
                validKey(contactUid) &&
                contactUid !== uid &&
                contact?.status === "accepted"
            )
            .map(([contactUid]) => [contactUid, true])
    );
}
async function createSos(uid, request) {
    if (process.env.GLIMPSE_STAGING_SOS_ENABLED !== "true") {
        throw new HttpsError(
            "failed-precondition",
            "Staging SOS creation is disabled"
        );
    }
    await requireEnabledUser(uid, request);
    const requestId = request.requestId;
    const eventsRef = database.ref(`sosEvents/${uid}`);
    const existingEvents = (await eventsRef.get()).val() || {};
    validateExistingRequest(existingEvents, uid, requestId);
    const existingActive = findActiveEvent(existingEvents, uid);
    if (existingActive) {
        return {
            success: true,
            reused: true,
            eventId: existingActive.id
        };
    }
    const locationSnapshot = await database
        .ref(`locations/${uid}`)
        .get()
        .catch(() => null);
    const recipients = await getApprovedRecipients(uid);
    await requireEnabledUser(uid, request);
    if (Object.keys(recipients).length === 0) {
        const latestEvents = (await eventsRef.get()).val() || {};
        validateExistingRequest(latestEvents, uid, requestId);
        const activeEvent = findActiveEvent(latestEvents, uid);
        if (activeEvent) {
            return {
                success: true,
                reused: true,
                eventId: activeEvent.id
            };
        }
        throw new HttpsError(
            "failed-precondition",
            "No accepted emergency contacts found"
        );
    }
    const result = await eventsRef.transaction(
        current => {
            const events = current || {};
            const now = Date.now();
            if (
                now - request.createdAt > REQUEST_MAX_AGE_MS ||
                Object.prototype.hasOwnProperty.call(events, requestId) ||
                findActiveEvent(events, uid) ||
                getCreationLimit(events, uid, now) > 0
            ) {
                return;
            }
            return {
                ...events,
                [requestId]: {
                    id: requestId,
                    userUid: uid,
                    createdAt: now,
                    updatedAt: now,
                    status: "active",
                    recipientUids: recipients,
                    ...sanitizeLocation(locationSnapshot?.val(), now)
                }
            };
        },
        undefined,
        false
    );
    const finalEvents = result.committed
        ? result.snapshot.val() || {}
        : (await eventsRef.get()).val() || {};
    validateExistingRequest(finalEvents, uid, requestId);
    const activeEvent = findActiveEvent(finalEvents, uid);
    if (activeEvent) {
        return {
            success: true,
            reused: !result.committed,
            eventId: activeEvent.id
        };
    }
    requireCreationLimit(finalEvents, uid, Date.now());
    throw new HttpsError(
        "aborted",
        "Unable to confirm SOS creation"
    );
}
module.exports = {
    createSos,
    validKey,
    validateRequest,
    requireEnabledUser
};