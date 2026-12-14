import test from "node:test";
import assert from "node:assert/strict";
import { parseJourneyKey, sweepAction, validateMeetupRequest, meetupMatchesKind, planMeetupRecipients, meetupText, validateSpeedRequest, speedText, isSpeedDuplicate, validateJourneyRequest, journeyMatchesKind, planJourneyRecipients, journeyText, validateAlertRequest, planRecipients, buildAlertText, isDuplicate, sanitizeText } from "../src/alerts.mjs";

const now = 1_000_000;
const connections = {
  bob: { status: "connected", sharing: { location: true } },
  carol: { status: "connected", sharing: { location: false } },
  dave: { status: "pending", sharing: { location: true } },
  erin: { status: "connected", sharing: { location: true } },
  alice: { status: "connected", sharing: { location: true } },
  "bad/uid": { status: "connected", sharing: { location: true } },
};

test("recipients: connected, sharing location, not blocked, not self", () => {
  const r = planRecipients({ senderUid: "alice", connections, blocks: { erin: true }, privacy: null, now });
  assert.deepEqual(r, ["bob"]);
});

test("invisible sender notifies nobody", () => {
  assert.deepEqual(planRecipients({ senderUid: "alice", connections, blocks: null, privacy: { invisible: true }, now }), []);
});

test("expired temporary sharing notifies nobody, active one does", () => {
  assert.deepEqual(planRecipients({ senderUid: "alice", connections, blocks: null, privacy: { shareUntil: now - 1 }, now }), []);
  assert.deepEqual(planRecipients({ senderUid: "alice", connections, blocks: null, privacy: { shareUntil: now + 1 }, now }), ["bob", "erin"]);
});

test("recipient list is capped", () => {
  const many = {};
  for (let i = 0; i < 80; i++) many[`u${i}`] = { status: "connected", sharing: { location: true } };
  assert.equal(planRecipients({ senderUid: "alice", connections: many, blocks: null, privacy: null, now }).length, 50);
});

test("request validation", () => {
  assert.equal(validateAlertRequest({ placeId: "p1", placeName: "Home", event: "arrived" }).ok, true);
  assert.equal(validateAlertRequest({ placeId: "p/1", placeName: "Home", event: "arrived" }).ok, false);
  assert.equal(validateAlertRequest({ placeId: "p1", placeName: "Home", event: "exploded" }).ok, false);
  assert.equal(validateAlertRequest({ placeId: "p1", placeName: "   ", event: "left" }).ok, false);
  assert.equal(validateAlertRequest(null).ok, false);
});

test("text is sanitized and truncated", () => {
  assert.equal(sanitizeText("Ho\nme\u0007", 40), "Ho me");
  assert.equal(sanitizeText("x".repeat(100), 40).length, 40);
  assert.equal(buildAlertText({ senderName: "Asha", placeName: "Home", event: "arrived" }).body, "Asha arrived at Home");
  assert.equal(buildAlertText({ senderName: "", placeName: "Work", event: "left" }).body, "A connection left Work");
});

test("duplicate window", () => {
  assert.equal(isDuplicate(now - 1000, now), true);
  assert.equal(isDuplicate(now - 200_000, now), false);
  assert.equal(isDuplicate(undefined, now), false);
});

test("journey request validation", () => {
  assert.equal(validateJourneyRequest({ journeyId: "-Nabc_1", kind: "arrived" }).ok, true);
  assert.equal(validateJourneyRequest({ journeyId: "a/b", kind: "arrived" }).ok, false);
  assert.equal(validateJourneyRequest({ journeyId: "j1", kind: "hacked" }).ok, false);
});

test("stored journey status must match the claimed kind", () => {
  const j = { status: "arrived", destinationName: "Home" };
  assert.equal(journeyMatchesKind(j, "alice", "arrived"), true);
  assert.equal(journeyMatchesKind(j, "alice", "overdue"), false);
  assert.equal(journeyMatchesKind(null, "alice", "arrived"), false);
});

test("journey recipients: chosen, connected, not blocked, capped", () => {
  const conns = { bob: { status: "connected" }, carol: { status: "pending" }, erin: { status: "connected" } };
  const contacts = { bob: true, carol: true, erin: true, mallory: true, alice: true };
  assert.deepEqual(planJourneyRecipients({ senderUid: "alice", contacts, connections: conns, blocks: { erin: true } }), ["bob"]);
  const many = {}; const mc = {};
  for (let i = 0; i < 30; i++) { many[`u${i}`] = true; mc[`u${i}`] = { status: "connected" }; }
  assert.equal(planJourneyRecipients({ senderUid: "alice", contacts: many, connections: mc, blocks: null }).length, 10);
});

test("journey wording", () => {
  assert.equal(journeyText({ senderName: "Asha", destinationName: "Home", kind: "arrived" }).body, "Asha arrived safely at Home");
  assert.equal(journeyText({ senderName: "Asha", destinationName: "Home", kind: "overdue" }).title, "GLIMPSE safety check");
});

test("speed request validation", () => {
  assert.deepEqual(validateSpeedRequest({ speedKmh: 91.4, limitKmh: 80 }), { ok: true, value: { speedKmh: 91, limitKmh: 80 } });
  assert.equal(validateSpeedRequest({ speedKmh: 70, limitKmh: 80 }).ok, false);
  assert.equal(validateSpeedRequest({ speedKmh: 900, limitKmh: 80 }).ok, false);
  assert.equal(validateSpeedRequest({ speedKmh: 100, limitKmh: 5 }).ok, false);
  assert.equal(validateSpeedRequest({ speedKmh: "abc", limitKmh: 80 }).ok, false);
});

test("speed text and cooldown", () => {
  assert.equal(speedText({ senderName: "Asha", speedKmh: 95, limitKmh: 80 }).body, "Asha is travelling at 95 km/h (limit set: 80 km/h)");
  assert.equal(isSpeedDuplicate(1000, 1000 + 200_000), true);
  assert.equal(isSpeedDuplicate(1000, 1000 + 400_000), false);
});

test("meet-up request validation and state match", () => {
  assert.equal(validateMeetupRequest({ meetupId: "-Nm1_a", kind: "created" }).ok, true);
  assert.equal(validateMeetupRequest({ meetupId: "a/b", kind: "created" }).ok, false);
  assert.equal(validateMeetupRequest({ meetupId: "m1", kind: "arrived" }).ok, false);
  const m = { createdBy: "me", status: "active", title: "Dinner" };
  assert.equal(meetupMatchesKind(m, "me", "created"), true);
  assert.equal(meetupMatchesKind(m, "other", "created"), false);
  assert.equal(meetupMatchesKind(m, "me", "cancelled"), false);
  assert.equal(meetupMatchesKind({ ...m, status: "cancelled" }, "me", "cancelled"), true);
  assert.equal(meetupMatchesKind(null, "me", "created"), false);
});

test("meet-up recipients: connected, unblocked, capped, never the sender", () => {
  const participants = { me: "going", a: "invited", b: "invited", c: "invited", d: "invited" };
  const connections = { a: { status: "connected" }, b: { status: "connected" }, c: { status: "pending" } };
  const blocks = { b: true };
  assert.deepEqual(planMeetupRecipients({ senderUid: "me", participants, connections, blocks }), ["a"]);
  const many = {};
  const conns = {};
  for (let i = 0; i < 15; i++) { many["u" + i] = "invited"; conns["u" + i] = { status: "connected" }; }
  assert.equal(planMeetupRecipients({ senderUid: "me", participants: many, connections: conns, blocks: {} }).length, 10);
  assert.equal(meetupText({ senderName: "Asha", title: "Dinner", kind: "cancelled" }).body.includes("cancelled"), true);
});

test("journey sweep: key parsing and actions", () => {
  assert.deepEqual(parseJourneyKey("uid123_-Nabc9"), { uid: "uid123", journeyId: "-Nabc9" });
  assert.equal(parseJourneyKey("nounderscore"), null);
  assert.equal(parseJourneyKey("_x"), null);
  assert.equal(parseJourneyKey("a/b_c"), null);
  assert.equal(parseJourneyKey(42), null);
  const now = 1000;
  assert.equal(sweepAction({ status: "active", expectedBy: 900 }, now), "mark_overdue_and_notify");
  assert.equal(sweepAction({ status: "active", expectedBy: 1000 }, now), "mark_overdue_and_notify");
  assert.equal(sweepAction({ status: "active", expectedBy: 1100 }, now), "keep");
  assert.equal(sweepAction({ status: "overdue", expectedBy: 1 }, now), "notify");
  assert.equal(sweepAction({ status: "arrived", expectedBy: 1 }, now), "drop");
  assert.equal(sweepAction({ status: "cancelled", expectedBy: 1 }, now), "drop");
  assert.equal(sweepAction(null, now), "drop");
});
