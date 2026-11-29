
"use strict";
const { onValueWritten } = require("firebase-functions/v2/database");
const { getDatabase } = require("firebase-admin/database");
const validKey = value =>
  typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
function environmentAllowed() {
  const project = process.env.GCLOUD_PROJECT;
  if (process.env.FUNCTIONS_EMULATOR === "true") {
    return project === "demo-glimpse" &&
      Boolean(process.env.FIREBASE_DATABASE_EMULATOR_HOST);
  }
  return Boolean(process.env.SOS_STAGING_PROJECT_ID) &&
    project === process.env.SOS_STAGING_PROJECT_ID &&
    project !== "demo-glimpse" &&
    project !== "glimpse-e0aab";
}
async function recordPushResult({
  senderUid,
  eventId,
  stage,
  accepted,
  failed,
  simulated = false
}) {
  if (!environmentAllowed()) return;
  if (!validKey(senderUid) || !validKey(eventId)) return;
  if (![1, 2].includes(stage)) return;
  if (
    !Number.isSafeInteger(accepted) ||
    !Number.isSafeInteger(failed) ||
    accepted < 0 ||
    failed < 0
  ) {
    return;
  }
  const db = getDatabase();
  const event = (await db
    .ref(`sosEvents/${senderUid}/${eventId}`)
    .get()).val();
  if (
    !event ||
    event.id !== eventId ||
    event.userUid !== senderUid
  ) {
    return;
  }
  await db
    .ref(`sosPublicStatus/${senderUid}/${eventId}/notifications/${stage}`)
    .transaction(current => ({
      acceptedByFcm: Math.max(
        current?.acceptedByFcm || 0,
        accepted
      ),
      failedByFcm: failed,
      simulated: simulated === true,
      updatedAt: Date.now()
    }));
}
async function publishCallRound(senderUid, eventId, round) {
  if (!environmentAllowed()) return;
  if (!validKey(senderUid) || !validKey(eventId)) return;
  if (!Number.isInteger(round) || round < 1 || round > 5) return;
  const db = getDatabase();
  const [eventSnapshot, roundSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosCallRounds/${senderUid}/${eventId}/${round}`).get()
  ]);
  const event = eventSnapshot.val();
  const state = roundSnapshot.val();
  if (
    !event ||
    event.id !== eventId ||
    event.userUid !== senderUid ||
    !state
  ) {
    return;
  }
  const started = ["processing", "finished"].includes(state.status);
  const finished = state.status === "finished";
  const exhausted = state.nextRoundStatus === "retry_limit_reached";
  await db
    .ref(`sosPublicStatus/${senderUid}/${eventId}/calls/${round}`)
    .transaction(current => ({
      started: current?.started === true || started,
      finished: current?.finished === true || finished,
      retryLimitReached:
        current?.retryLimitReached === true || exhausted,
      updatedAt: Date.now()
    }));
}
function createSosPublicStatusTriggers({ instance, region }) {
  const onSosCallRoundChanged = onValueWritten(
    {
      ref: "/sosCallRounds/{senderUid}/{eventId}/{round}",
      instance,
      region,
      retry: true
    },
    async event => {
      if (!event.data.after.exists()) return;
      const { senderUid, eventId, round } = event.params;
      await publishCallRound(
        senderUid,
        eventId,
        Number(round)
      );
    }
  );
  return {
    onSosCallRoundChanged
  };
}
module.exports = {
  recordPushResult,
  createSosPublicStatusTriggers
};
