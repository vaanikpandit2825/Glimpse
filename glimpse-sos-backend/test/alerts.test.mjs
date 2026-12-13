import test from "node:test";
import assert from "node:assert/strict";
import { validateAlertRequest, planRecipients, buildAlertText, isDuplicate, sanitizeText } from "../src/alerts.mjs";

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
