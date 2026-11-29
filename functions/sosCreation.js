
"use strict";
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getDatabase } = require("firebase-admin/database");
const {
  validKey,
  requireUser,
  requireCreationEnabled
} = require("./sosSecurity");
const CREATION_WINDOW_MS = 5 * 60 * 1000;
const MAX_CREATIONS_PER_WINDOW = 5;
function validEvent(event, id, uid) {
  return Boolean(
    validKey(id) &&
    event &&
    event.id === id &&
    event.userUid === uid
  );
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
function getRecentCreations(events, uid, now) {
  return Object.entries(events || {})
    .filter(([id, event]) =>
      validEvent(event, id, uid) &&
      Number.isSafeInteger(event.createdAt) &&
      event.createdAt > now - CREATION_WINDOW_MS &&
      event.createdAt <= now
    )
    .map(([, event]) => event.createdAt)
    .sort((a, b) => a - b);
}
function getCreationLimit(events, uid, now) {
  const recent = getRecentCreations(events, uid, now);
  if (recent.length < MAX_CREATIONS_PER_WINDOW) {
    return {
      allowed: true,
      retryAfterSeconds: 0
    };
  }
  const index = recent.length - MAX_CREATIONS_PER_WINDOW;
  const retryAt = recent[index] + CREATION_WINDOW_MS;
  return {
    allowed: false,
    retryAfterSeconds: Math.max(
      1,
      Math.ceil((retryAt - now) / 1000)
    )
  };
}
function requireCreationLimit(events, uid, now) {
  const limit = getCreationLimit(events, uid, now);
  if (!limit.allowed) {
    throw new HttpsError(
      "resource-exhausted",
      `Too many new SOS requests. Please try again in ${limit.retryAfterSeconds} seconds. If you need immediate help, contact emergency services directly.`,
      {
        retryAfterSeconds: limit.retryAfterSeconds
      }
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
function getExistingRequest(events, requestId) {
  return Object.prototype.hasOwnProperty.call(events, requestId)
    ? events[requestId]
    : null;
}
function validateExistingRequest(event, uid, requestId) {
  if (!event) return;
  if (
    !validEvent(event, requestId, uid) ||
    event.status !== "active"
  ) {
    throw new HttpsError(
      "failed-precondition",
      "This emergency request is unavailable or has already ended."
    );
  }
}
function existingResponse(event) {
  return {
    success: true,
    reused: true,
    eventId: event.id
  };
}
async function getApprovedRecipients(db, uid) {
  const snapshot = await db
    .ref(`emergencyContacts/${uid}`)
    .get();
  const contacts = snapshot.val() || {};
  return Object.fromEntries(
    Object.entries(contacts)
      .filter(([contactUid, contact]) =>
        validKey(contactUid) &&
        contactUid !== uid &&
        contact?.status === "accepted"
      )
      .map(([contactUid]) => [contactUid, true])
  );
}
exports.createEmergencySos = onCall(
  { region: "us-central1" },
  async request => {
    const user = await requireUser(request);
    const uid = user.uid;
    const requestId = request.data?.requestId;
    if (!validKey(requestId)) {
      throw new HttpsError(
        "invalid-argument",
        "Invalid SOS request ID."
      );
    }
    const db = getDatabase();
    const eventsRef = db.ref(`sosEvents/${uid}`);
    const existingEvents = (await eventsRef.get()).val() || {};
    validateExistingRequest(
      getExistingRequest(existingEvents, requestId),
      uid,
      requestId
    );
    const existingActive = findActiveEvent(existingEvents, uid);
    if (existingActive) {
      return existingResponse(existingActive);
    }
    requireCreationEnabled();
    requireCreationLimit(existingEvents, uid, Date.now());
    const locationSnapshot = await db
      .ref(`locations/${uid}`)
      .get()
      .catch(() => null);
    await requireUser(request);
    requireCreationEnabled();
    const recipients = await getApprovedRecipients(db, uid);
    if (Object.keys(recipients).length === 0) {
      const latestEvents = (await eventsRef.get()).val() || {};
      validateExistingRequest(
        getExistingRequest(latestEvents, requestId),
        uid,
        requestId
      );
      const activeEvent = findActiveEvent(latestEvents, uid);
      if (activeEvent) {
        return existingResponse(activeEvent);
      }
      throw new HttpsError(
        "failed-precondition",
        "No accepted emergency contacts found."
      );
    }
    const result = await eventsRef.transaction(
      current => {
        const events = current || {};
        const now = Date.now();
        if (
          Object.prototype.hasOwnProperty.call(events, requestId) ||
          findActiveEvent(events, uid) ||
          !getCreationLimit(events, uid, now).allowed
        ) {
          return;
        }
        const location = sanitizeLocation(
          locationSnapshot?.val(),
          now
        );
        const event = {
          id: requestId,
          userUid: uid,
          createdAt: now,
          updatedAt: now,
          status: "active",
          recipientUids: recipients,
          ...location
        };
        return {
          ...events,
          [requestId]: event
        };
      },
      undefined,
      false
    );
    const finalEvents = result.committed
      ? result.snapshot.val() || {}
      : (await eventsRef.get()).val() || {};
    validateExistingRequest(
      getExistingRequest(finalEvents, requestId),
      uid,
      requestId
    );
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
      "Unable to confirm emergency creation. Please try again."
    );
  }
);
