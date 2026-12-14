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

export const JOURNEY_KINDS = ["started", "arrived", "overdue", "cancelled"];
const JOURNEY_STATUS_FOR_KIND = { started: "active", arrived: "arrived", overdue: "overdue", cancelled: "cancelled" };

export function validateJourneyRequest(body) {
  if (!body || typeof body !== "object") return { ok: false, error: "Invalid body" };
  const { journeyId, kind } = body;
  if (typeof journeyId !== "string" || !KEY.test(journeyId)) return { ok: false, error: "Invalid journey ID" };
  if (!JOURNEY_KINDS.includes(kind)) return { ok: false, error: "Invalid kind" };
  return { ok: true, value: { journeyId, kind } };
}

/** The stored status must match what the client says happened, so nobody can fake a report. */
export function journeyMatchesKind(journey, senderUid, kind) {
  return !!journey && journey.status === JOURNEY_STATUS_FOR_KIND[kind] &&
    typeof journey.destinationName === "string";
}

/**
 * Recipients are the contacts the traveller explicitly chose for this journey. They must still be
 * connected and not blocked. Invisible Mode does not cancel them: choosing them is the consent.
 */
export function planJourneyRecipients({ senderUid, contacts, connections, blocks }) {
  return Object.keys(contacts || {})
    .filter((uid) =>
      contacts[uid] === true &&
      uid !== senderUid &&
      KEY.test(uid) &&
      connections?.[uid]?.status === "connected" &&
      !(blocks && blocks[uid]))
    .slice(0, 10);
}

export function journeyText({ senderName, destinationName, kind }) {
  const name = sanitizeText(senderName, 40) || "Your contact";
  const dest = sanitizeText(destinationName, 40) || "their destination";
  const body = {
    started: `${name} started a journey to ${dest}`,
    arrived: `${name} arrived safely at ${dest}`,
    overdue: `${name} has not arrived at ${dest} yet. You may want to check in`,
    cancelled: `${name} cancelled their journey to ${dest}`,
  }[kind];
  return { title: kind === "overdue" ? "GLIMPSE safety check" : "GLIMPSE", body };
}

export const SPEED_CLAIM_WINDOW_MS = 5 * 60 * 1000;

export function validateSpeedRequest(body) {
  if (!body || typeof body !== "object") return { ok: false, error: "Invalid body" };
  const speed = Number(body.speedKmh);
  const limit = Number(body.limitKmh);
  if (!Number.isFinite(speed) || speed < 0 || speed > 300) return { ok: false, error: "Invalid speed" };
  if (!Number.isFinite(limit) || limit < 20 || limit > 250) return { ok: false, error: "Invalid limit" };
  if (speed <= limit) return { ok: false, error: "Speed is not over the limit" };
  return { ok: true, value: { speedKmh: Math.round(speed), limitKmh: Math.round(limit) } };
}

export function speedText({ senderName, speedKmh, limitKmh }) {
  const name = sanitizeText(senderName, 40) || "A connection";
  return { title: "GLIMPSE speed alert", body: `${name} is travelling at ${speedKmh} km/h (limit set: ${limitKmh} km/h)` };
}

export function isSpeedDuplicate(lastClaimMs, now) {
  return typeof lastClaimMs === "number" && now - lastClaimMs < SPEED_CLAIM_WINDOW_MS;
}

export const MEETUP_KINDS = ["created", "cancelled"];
const MEETUP_STATUS_FOR_KIND = { created: "active", cancelled: "cancelled" };

export function validateMeetupRequest(body) {
  if (!body || typeof body !== "object") return { ok: false, error: "Invalid body" };
  const { meetupId, kind } = body;
  if (typeof meetupId !== "string" || !KEY.test(meetupId)) return { ok: false, error: "Invalid meet-up ID" };
  if (!MEETUP_KINDS.includes(kind)) return { ok: false, error: "Invalid kind" };
  return { ok: true, value: { meetupId, kind } };
}

/** Only the creator can announce, and only for the state the stored record is really in. */
export function meetupMatchesKind(meetup, senderUid, kind) {
  return !!meetup && meetup.createdBy === senderUid && meetup.status === MEETUP_STATUS_FOR_KIND[kind] &&
    typeof meetup.title === "string";
}

/** Invitees must still be connected to the creator and not blocked. Capped at 10. */
export function planMeetupRecipients({ senderUid, participants, connections, blocks }) {
  return Object.keys(participants || {})
    .filter((uid) =>
      uid !== senderUid &&
      KEY.test(uid) &&
      connections?.[uid]?.status === "connected" &&
      !(blocks && blocks[uid]))
    .slice(0, 10);
}

export function meetupText({ senderName, title, kind }) {
  const name = sanitizeText(senderName, 40) || "Your contact";
  const what = sanitizeText(title, 50) || "a meet-up";
  const body = kind === "cancelled"
    ? `${name} cancelled the meet-up: ${what}`
    : `${name} invited you to a meet-up: ${what}`;
  return { title: "GLIMPSE", body };
}

/** activeJourneys keys look like "<uid>_<journeyId>". Both parts must be plain database keys. */
export function parseJourneyKey(key) {
  if (typeof key !== "string") return null;
  const i = key.indexOf("_");
  if (i <= 0) return null;
  const uid = key.slice(0, i);
  const journeyId = key.slice(i + 1);
  if (!KEY.test(uid) || !KEY.test(journeyId)) return null;
  return { uid, journeyId };
}

/** What the scheduled sweep should do with one journey record. */
export function sweepAction(journey, now) {
  if (!journey || typeof journey !== "object") return "drop";
  if (journey.status === "active") return Number(journey.expectedBy) <= now ? "mark_overdue_and_notify" : "keep";
  if (journey.status === "overdue") return "notify";
  return "drop"; // arrived or cancelled
}
