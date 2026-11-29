
"use strict";
const twilio = require("twilio");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { defineSecret } = require("firebase-functions/params");
const { getDatabase } = require("firebase-admin/database");
const logger = require("firebase-functions/logger");
const {
  requestAttemptCancellation,
  TERMINAL_STATUSES
} = require("./sosVoice");
const { recoverCallRounds } = require("./sosCallScheduler");
const { getVerifiedEmergencyPhone } = require("./sosPhoneSettings");
const { validKey, isStagingEnvironment } = require("./sosSecurity");
const TWILIO_ACCOUNT_SID = defineSecret("TWILIO_ACCOUNT_SID");
const TWILIO_AUTH_TOKEN = defineSecret("TWILIO_AUTH_TOKEN");
const STALE_ATTEMPT_MS = 120000;
const ACKNOWLEDGMENT_GRACE_MS = 15000;
const MAX_SOS_AGE_MS = 15 * 60 * 1000;
function voiceEnabled() {
  return process.env.SOS_LIVE_DELIVERY_ENABLED === "true" &&
    process.env.SOS_VOICE_ENABLED === "true";
}
function validCallSid(value) {
  return typeof value === "string" &&
    /^CA[a-fA-F0-9]{32}$/.test(value);
}
async function recoverAttempt({
  db,
  client,
  accountSid,
  attemptRef,
  senderUid,
  eventId,
  recipientUid,
  round
}) {
  const attempt = (await attemptRef.get()).val();
  if (
    !attempt ||
    TERMINAL_STATUSES.includes(attempt.status) ||
    attempt.accountSid !== accountSid ||
    attempt.senderUid !== senderUid ||
    attempt.eventId !== eventId ||
    attempt.recipientUid !== recipientUid ||
    attempt.round !== round
  ) {
    return;
  }
  const [eventSnapshot, ackSnapshot, contactSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get(),
    db.ref(`emergencyContacts/${senderUid}/${recipientUid}`).get()
  ]);
  const sos = eventSnapshot.val();
  const ack = ackSnapshot.val();
  const contact = contactSnapshot.val();
  const now = Date.now();
  const age = now - attempt.createdAt;
  const stale = !Number.isFinite(age) || age < 0 || age >= STALE_ATTEMPT_MS;
  const eventAge = now - sos?.createdAt;
  const active =
    sos?.status === "active" &&
    sos?.id === eventId &&
    sos?.userUid === senderUid &&
    Number.isFinite(eventAge) &&
    eventAge >= 0 &&
    eventAge <= MAX_SOS_AGE_MS;
  const authorized =
    active &&
    contact?.status === "accepted" &&
    sos?.recipientUids?.[recipientUid] === true &&
    recipientUid !== senderUid;
  const ackAge = now - (ack?.acknowledgedAt || 0);
  const acknowledgingCall =
    authorized &&
    voiceEnabled() &&
    attempt.cancellationRequested !== true &&
    ack?.method === "voice_call" &&
    Boolean(attempt.callSid) &&
    ack.callSid === attempt.callSid &&
    ackAge >= 0 &&
    ackAge < ACKNOWLEDGMENT_GRACE_MS;
  if (acknowledgingCall) return;
  let shouldStop =
    !authorized ||
    Boolean(ack) ||
    attempt.cancellationRequested === true ||
    attempt.status === "stop_pending" ||
    stale ||
    !voiceEnabled();
  if (!shouldStop) {
    const verifiedPhone = await getVerifiedEmergencyPhone(recipientUid);
    if (!verifiedPhone) shouldStop = true;
  }
  if (!attempt.callSid) {
    if (!shouldStop) return;
    await attemptRef.transaction(current => {
      if (
        !current ||
        current.attemptId !== attempt.attemptId ||
        current.callSid ||
        TERMINAL_STATUSES.includes(current.status)
      ) {
        return;
      }
      if (!current.submissionStartedAt && current.status === "creating") {
        return {
          ...current,
          status: "skipped",
          reason: "submission_interrupted",
          cancellationRequested: true,
          recoveryRequired: false,
          finishedAt: Date.now(),
          updatedAt: Date.now()
        };
      }
      return {
        ...current,
        status: "creation_unknown",
        cancellationRequested: true,
        recoveryRequired: true,
        recoveryCheckedAt: Date.now(),
        updatedAt: Date.now()
      };
    }, undefined, false);
    return;
  }
  if (!validCallSid(attempt.callSid)) return;
  let providerCall;
  try {
    providerCall = await client.calls(attempt.callSid).fetch();
  } catch (error) {
    logger.warn("Unable to retrieve SOS provider call status");
    return;
  }
  if (providerCall.accountSid !== accountSid) {
    logger.warn("SOS provider account mismatch");
    return;
  }
  if (TERMINAL_STATUSES.includes(providerCall.status)) {
    await attemptRef.transaction(current => {
      if (
        !current ||
        current.attemptId !== attempt.attemptId ||
        current.callSid !== attempt.callSid ||
        TERMINAL_STATUSES.includes(current.status)
      ) {
        return;
      }
      return {
        ...current,
        status: providerCall.status,
        providerStatus: providerCall.status,
        recoveryRequired: false,
        finishedAt: Date.now(),
        updatedAt: Date.now()
      };
    }, undefined, false);
    return;
  }
  if (!shouldStop) {
    const verifiedPhone = await getVerifiedEmergencyPhone(recipientUid);
    if (!verifiedPhone || verifiedPhone !== providerCall.to) {
      shouldStop = true;
    }
  }
  if (shouldStop) {
    await requestAttemptCancellation({
      attemptRef,
      attemptId: attempt.attemptId,
      client
    });
  }
}
async function markRecoveryChecked(item) {
  await item.attemptRef.transaction(current => {
    if (
      !current ||
      current.attemptId !== item.attemptId ||
      TERMINAL_STATUSES.includes(current.status)
    ) {
      return;
    }
    return {
      ...current,
      recoveryCheckedAt: Date.now()
    };
  }, undefined, false);
}
exports.recoverSosCalls = onSchedule(
  {
    schedule: "every 1 minutes",
    region: "us-central1",
    timeoutSeconds: 120,
    maxInstances: 1,
    secrets: [
      TWILIO_ACCOUNT_SID,
      TWILIO_AUTH_TOKEN
    ]
  },
  async () => {
    if (!isStagingEnvironment()) return;
    const db = getDatabase();
    const accountSid = TWILIO_ACCOUNT_SID.value();
    const client = twilio(accountSid, TWILIO_AUTH_TOKEN.value(), {
      autoRetry: false,
      timeout: 15000
    });
    const attemptsRoot = db.ref("sosCallAttempts");
    const snapshot = await attemptsRoot.get();
    const pending = [];
    for (const [senderUid, events] of Object.entries(snapshot.val() || {})) {
      if (!validKey(senderUid)) continue;
      for (const [eventId, rounds] of Object.entries(events || {})) {
        if (!validKey(eventId)) continue;
        for (const [roundKey, recipients] of Object.entries(rounds || {})) {
          const round = Number(roundKey);
          if (
            !Number.isInteger(round) ||
            round < 1 ||
            round > 5 ||
            String(round) !== roundKey
          ) {
            continue;
          }
          for (const [recipientUid, attempt] of Object.entries(recipients || {})) {
            if (
              !validKey(recipientUid) ||
              !attempt ||
              !validKey(attempt.attemptId) ||
              TERMINAL_STATUSES.includes(attempt.status) ||
              attempt.accountSid !== accountSid
            ) {
              continue;
            }
            const hasSid = validCallSid(attempt.callSid);
            if (
              !hasSid &&
              attempt.status === "creation_unknown" &&
              attempt.cancellationRequested === true &&
              attempt.recoveryRequired === true
            ) {
              continue;
            }
            pending.push({
              senderUid,
              eventId,
              round,
              recipientUid,
              attemptId: attempt.attemptId,
              priority: hasSid
                ? attempt.cancellationRequested === true ||
                  attempt.status === "stop_pending" ? 0 : 1
                : 2,
              checkedAt: attempt.recoveryCheckedAt || 0,
              updatedAt: attempt.updatedAt || attempt.createdAt || 0,
              attemptRef: attemptsRoot
                .child(senderUid)
                .child(eventId)
                .child(roundKey)
                .child(recipientUid)
            });
          }
        }
      }
    }
    pending.sort((a, b) =>
      a.priority - b.priority ||
      a.checkedAt - b.checkedAt ||
      a.updatedAt - b.updatedAt
    );
    const deadline = Date.now() + 60000;
    for (const item of pending.slice(0, 50)) {
      if (Date.now() >= deadline) break;
      try {
        await recoverAttempt({
          db,
          client,
          accountSid,
          ...item
        });
      } catch (error) {
        logger.warn("SOS call recovery attempt failed");
      } finally {
        try {
          await markRecoveryChecked(item);
        } catch (error) {
          logger.warn("Unable to update SOS recovery status");
        }
      }
    }
    try {
      await recoverCallRounds();
    } catch (error) {
      logger.warn("SOS call round recovery failed");
    }
  }
);
