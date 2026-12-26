// Pure SOS creation / acknowledgment logic, ported from the Cloud Functions so it can run on the
// free Worker. Kept free of I/O so it can be unit tested.

export const CREATION_WINDOW_MS = 5 * 60 * 1000;
export const MAX_CREATIONS_PER_WINDOW = 5;
const KEY = /^[A-Za-z0-9_-]{1,128}$/;

export function validKey(value) {
  return typeof value === "string" && KEY.test(value) &&
    !["__proto__", "constructor", "prototype"].includes(value);
}

function validEvent(event, id, uid) {
  return Boolean(validKey(id) && event && event.id === id && event.userUid === uid);
}

export function findActiveEvent(events, uid) {
  return Object.entries(events || {})
    .filter(([id, e]) => validEvent(e, id, uid) && e.status === "active")
    .map(([, e]) => e)
    .sort((a, b) => b.createdAt - a.createdAt)[0] || null;
}

export function creationLimit(events, uid, now) {
  const recent = Object.entries(events || {})
    .filter(([id, e]) =>
      validEvent(e, id, uid) && Number.isSafeInteger(e.createdAt) &&
      e.createdAt > now - CREATION_WINDOW_MS && e.createdAt <= now)
    .map(([, e]) => e.createdAt)
    .sort((a, b) => a - b);
  if (recent.length < MAX_CREATIONS_PER_WINDOW) return { allowed: true, retryAfterSeconds: 0 };
  const retryAt = recent[recent.length - MAX_CREATIONS_PER_WINDOW] + CREATION_WINDOW_MS;
  return { allowed: false, retryAfterSeconds: Math.max(1, Math.ceil((retryAt - now) / 1000)) };
}

export function sanitizeLocation(location, now) {
  if (
    !location ||
    !Number.isFinite(location.latitude) || !Number.isFinite(location.longitude) ||
    !Number.isSafeInteger(location.timestamp) ||
    location.latitude < -90 || location.latitude > 90 ||
    location.longitude < -180 || location.longitude > 180 ||
    location.timestamp <= 0 || location.timestamp > now
  ) return {};
  return { latitude: location.latitude, longitude: location.longitude, locationTimestamp: location.timestamp };
}

export function approvedRecipients(contacts, uid) {
  return Object.fromEntries(
    Object.entries(contacts || {})
      .filter(([contactUid, c]) => validKey(contactUid) && contactUid !== uid && c?.status === "accepted")
      .map(([contactUid]) => [contactUid, true])
  );
}

/**
 * Decides what to do for a create request.
 * Returns { kind: "reuse", eventId } | { kind: "create", eventId, events } | { kind: "error", status, error, retryAfterSeconds? }
 */
export function planCreate({ events, requestId, uid, contacts, location, now }) {
  if (!validKey(requestId)) return { kind: "error", status: 400, error: "Invalid SOS request ID." };
  const all = events || {};
  if (Object.prototype.hasOwnProperty.call(all, requestId)) {
    const existing = all[requestId];
    if (validEvent(existing, requestId, uid) && existing.status === "active") {
      return { kind: "reuse", eventId: existing.id };
    }
    return { kind: "error", status: 409, error: "This emergency request is unavailable or has already ended." };
  }
  const active = findActiveEvent(all, uid);
  if (active) return { kind: "reuse", eventId: active.id };
  const limit = creationLimit(all, uid, now);
  if (!limit.allowed) {
    return {
      kind: "error", status: 429, retryAfterSeconds: limit.retryAfterSeconds,
      error: `Too many new SOS requests. Please try again in ${limit.retryAfterSeconds} seconds. If you need immediate help, contact emergency services directly.`,
    };
  }
  const recipients = approvedRecipients(contacts, uid);
  if (Object.keys(recipients).length === 0) {
    return { kind: "error", status: 409, error: "No accepted emergency contacts found." };
  }
  const event = {
    id: requestId, userUid: uid, createdAt: now, updatedAt: now, status: "active",
    recipientUids: recipients, ...sanitizeLocation(location, now),
  };
  return { kind: "create", eventId: requestId, events: { ...all, [requestId]: event } };
}

/** The recipient must be an accepted contact on a still-active event that lists them. */
export function isAuthorizedRecipient({ event, contact, senderUid, eventId, recipientUid }) {
  return Boolean(
    validKey(senderUid) && validKey(eventId) && validKey(recipientUid) &&
    senderUid !== recipientUid &&
    event && event.id === eventId && event.userUid === senderUid &&
    event.status === "active" &&
    event.recipientUids?.[recipientUid] === true &&
    contact?.status === "accepted"
  );
}
