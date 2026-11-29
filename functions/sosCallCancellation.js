
"use strict";
const twilio = require("twilio");
const { getDatabase } = require("firebase-admin/database");
const logger = require("firebase-functions/logger");
const {
  requestAttemptCancellation,
  TERMINAL_STATUSES
} = require("./sosVoice");
const validKey = value =>
  typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
async function cancelOutstandingCalls({
  senderUid,
  eventId,
  accountSid,
  authToken,
  exceptCallSid = null
}) {
  const project = process.env.SOS_STAGING_PROJECT_ID;
  if (
    !project ||
    process.env.GCLOUD_PROJECT !== project ||
    project === "demo-glimpse" ||
    project === "glimpse-e0aab" ||
    process.env.FUNCTIONS_EMULATOR === "true"
  ) {
    return { stopped: 0, pending: 0 };
  }
  if (!validKey(senderUid) || !validKey(eventId)) {
    throw new Error("Invalid SOS details");
  }
  const db = getDatabase();
  const [eventSnapshot, ackSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get()
  ]);
  const event = eventSnapshot.val();
  const ack = ackSnapshot.val();
  const active =
    event?.status === "active" &&
    event?.id === eventId &&
    event?.userUid === senderUid;
  if (active && !ack) {
    return { stopped: 0, pending: 0 };
  }
  const protectedCallSid =
    active &&
    ack?.method === "voice_call" &&
    ack.callSid === exceptCallSid
      ? exceptCallSid
      : null;
  const attemptsRef = db.ref(`sosCallAttempts/${senderUid}/${eventId}`);
  const snapshot = await attemptsRef.get();
  const rounds = snapshot.val() || {};
  const client = twilio(accountSid, authToken, {
    autoRetry: false,
    timeout: 15000
  });
  let stopped = 0;
  let pending = 0;
  const attempts = [];
  for (const [round, recipients] of Object.entries(rounds)) {
    for (const [recipientUid, attempt] of Object.entries(recipients || {})) {
      if (
        !attempt ||
        !validKey(recipientUid) ||
        attempt.senderUid !== senderUid ||
        attempt.eventId !== eventId ||
        attempt.recipientUid !== recipientUid ||
        attempt.accountSid !== accountSid ||
        TERMINAL_STATUSES.includes(attempt.status)
      ) {
        continue;
      }
      if (protectedCallSid && attempt.callSid === protectedCallSid) {
        continue;
      }
      attempts.push({
        attemptRef: attemptsRef.child(round).child(recipientUid),
        attemptId: attempt.attemptId
      });
    }
  }
  for (let i = 0; i < attempts.length; i += 5) {
    const batch = attempts.slice(i, i + 5);
    const results = await Promise.allSettled(
      batch.map(item =>
        requestAttemptCancellation({
          ...item,
          client,
          exceptCallSid: protectedCallSid
        })
      )
    );
    for (const result of results) {
      if (result.status === "fulfilled" && result.value === true) {
        stopped++;
      } else {
        pending++;
      }
    }
  }
  logger.info("SOS call cancellation processed", {
    stopped,
    pending
  });
  return { stopped, pending };
}
module.exports = {
  cancelOutstandingCalls
};
