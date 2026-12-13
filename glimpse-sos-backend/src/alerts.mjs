// Pure helpers for place alerts. No network access here so they can be unit tested.

const KEY = /^[A-Za-z0-9_-]{1,128}$/;
export const EVENTS = ["arrived", "left"];
export const MAX_RECIPIENTS = 50;
export const CLAIM_WINDOW_MS = 2 * 60 * 1000;

/** Removes control characters and cuts to a safe length for notification text. */
export function sanitizeText(value, max) {
  if (typeof value !== "string") return "";
  return value.replace(/[\u0000-\u001f\u007f]/g, " ").replace(/\s+/g, " ").trim().slice(0, max);
}

export function validateAlertRequest(body) {
  if (!body || typeof body !== "object") return { ok: false, error: "Invalid body" };
  const { placeId, placeName, event } = body;
  if (typeof placeId !== "string" || !KEY.test(placeId)) return { ok: false, error: "Invalid place ID" };
  if (!EVENTS.includes(event)) return { ok: false, error: "Invalid event" };
  const name = sanitizeText(placeName, 40);
  if (!name) return { ok: false, error: "Invalid place name" };
  return { ok: true, value: { placeId, placeName: name, event } };
}

/**
 * Decides who may receive the alert. A recipient needs an active connection in which the sender
 * shares location with them, must not be blocked by the sender, and the sender must not be
 * invisible or past a temporary-sharing deadline.
 */
export function planRecipients({ senderUid, connections, blocks, privacy, now }) {
  if (privacy?.invisible === true) return [];
  if (typeof privacy?.shareUntil === "number" && privacy.shareUntil <= now) return [];

  return Object.keys(connections || {})
    .filter((uid) => {
      const c = connections[uid];
      return (
        uid !== senderUid &&
        KEY.test(uid) &&
        c?.status === "connected" &&
        c?.sharing?.location === true &&
        !(blocks && blocks[uid])
      );
    })
    .slice(0, MAX_RECIPIENTS);
}

export function buildAlertText({ senderName, placeName, event }) {
  const name = sanitizeText(senderName, 40) || "A connection";
  return {
    title: "GLIMPSE",
    body: event === "arrived" ? `${name} arrived at ${placeName}` : `${name} left ${placeName}`,
  };
}

/** True when an identical alert was already sent inside the claim window. */
export function isDuplicate(lastClaimMs, now) {
  return typeof lastClaimMs === "number" && now - lastClaimMs < CLAIM_WINDOW_MS;
}
