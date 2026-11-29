
"use strict";
const { randomUUID } = require("node:crypto");
const { getDatabase } = require("firebase-admin/database");
const LEASE_DURATION_MS = 300000;
const validKey = value =>
  typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
function getStateRef(senderUid, eventId) {
  return getDatabase().ref(`sosEscalationState/${senderUid}/${eventId}`);
}
async function initializeEscalation(senderUid, eventId) {
  if (!validKey(senderUid) || !validKey(eventId)) return;
  const ref = getStateRef(senderUid, eventId);
  await ref.transaction(current => {
    if (current) return;
    return {
      status: "pending",
      nextStage: 1,
      nextRunAt: Date.now(),
      createdAt: Date.now(),
      updatedAt: Date.now()
    };
  });
}
async function claimStage(senderUid, eventId, stage) {
  if (
    !validKey(senderUid) ||
    !validKey(eventId) ||
    ![1, 2, 3].includes(stage)
  ) {
    return null;
  }
  const ref = getStateRef(senderUid, eventId);
  const leaseId = randomUUID();
  const result = await ref.transaction(current => {
    const now = Date.now();
    if (
      !current ||
      current.nextStage !== stage ||
      !["pending", "processing"].includes(current.status) ||
      current.nextRunAt > now ||
      (current.status === "processing" && current.leaseUntil > now)
    ) {
      return;
    }
    return {
      ...current,
      status: "processing",
      leaseId,
      leaseUntil: now + LEASE_DURATION_MS,
      updatedAt: now
    };
  });
  return result.committed ? leaseId : null;
}
async function completeStage(
  senderUid,
  eventId,
  stage,
  leaseId,
  shouldContinue,
  delaySeconds
) {
  const ref = getStateRef(senderUid, eventId);
  const result = await ref.transaction(current => {
    if (
      !current ||
      current.leaseId !== leaseId ||
      current.nextStage !== stage ||
      current.status !== "processing"
    ) {
      return;
    }
    const now = Date.now();
    const hasNextStage = shouldContinue && stage < 3;
    return {
      ...current,
      status: hasNextStage
        ? "pending"
        : shouldContinue
          ? "completed"
          : "stopped",
      nextStage: hasNextStage ? stage + 1 : stage,
      lastCompletedStage: stage,
      nextRunAt: hasNextStage ? now + delaySeconds * 1000 : 0,
      leaseId: null,
      leaseUntil: null,
      updatedAt: now
    };
  });
  return result.committed ? result.snapshot.val() : null;
}
async function releaseStage(senderUid, eventId, leaseId) {
  const ref = getStateRef(senderUid, eventId);
  await ref.transaction(current => {
    if (
      !current ||
      current.leaseId !== leaseId ||
      current.status !== "processing"
    ) {
      return;
    }
    return {
      ...current,
      status: "pending",
      leaseId: null,
      leaseUntil: null,
      updatedAt: Date.now()
    };
  });
}
async function stopEscalation(senderUid, eventId) {
  if (!validKey(senderUid) || !validKey(eventId)) return;
  const ref = getStateRef(senderUid, eventId);
  await ref.transaction(current => {
    if (!current) return;
    return {
      ...current,
      status: "stopped",
      nextRunAt: 0,
      leaseId: null,
      leaseUntil: null,
      updatedAt: Date.now()
    };
  });
}
async function getRecoverableStages() {
  const snapshot = await getDatabase()
    .ref("sosEscalationState")
    .get();
  const now = Date.now();
  const recoverable = [];
  for (const [senderUid, events] of Object.entries(snapshot.val() || {})) {
    if (!validKey(senderUid)) continue;
    for (const [eventId, state] of Object.entries(events || {})) {
      if (
        !validKey(eventId) ||
        !state ||
        ![1, 2, 3].includes(state.nextStage)
      ) {
        continue;
      }
      const pending =
        state.status === "pending" &&
        state.nextRunAt <= now;
      const expired =
        state.status === "processing" &&
        state.leaseUntil <= now;
      if (pending || expired) {
        recoverable.push({
          senderUid,
          eventId,
          stage: state.nextStage,
          nextRunAt: state.nextRunAt
        });
      }
    }
  }
  return recoverable.sort((a, b) => a.nextRunAt - b.nextRunAt);
}
module.exports = {
  initializeEscalation,
  claimStage,
  completeStage,
  releaseStage,
  stopEscalation,
  getRecoverableStages
};
