
"use strict";
const { randomUUID } = require("node:crypto");
const { getDatabase } = require("firebase-admin/database");
const { getFunctions } = require("firebase-admin/functions");
const logger = require("firebase-functions/logger");
const { getVerifiedEmergencyPhone } = require("./sosPhoneSettings");
const { validKey, validPhone, isStagingEnvironment } = require("./sosSecurity");
const MAX_CALL_ROUNDS = 5;
const CALL_RETRY_SECONDS = 90;
const MAX_RECIPIENTS = 5;
const MAX_SOS_AGE_MS = 15 * 60 * 1000;
const ROUND_LEASE_MS = 240000;
function canRunCallRounds() {
  return isStagingEnvironment() &&
    process.env.SOS_LIVE_DELIVERY_ENABLED === "true" &&
    process.env.SOS_VOICE_ENABLED === "true";
}
async function getEligibleCallRecipients(senderUid, eventId) {
  if (!validKey(senderUid) || !validKey(eventId)) return [];
  const db = getDatabase();
  const [eventSnapshot, ackSnapshot, contactsSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get(),
    db.ref(`emergencyContacts/${senderUid}`).get()
  ]);
  const sos = eventSnapshot.val();
  const contacts = contactsSnapshot.val() || {};
  if (
    !sos ||
    sos.status !== "active" ||
    sos.userUid !== senderUid ||
    sos.id !== eventId ||
    ackSnapshot.exists()
  ) {
    return [];
  }
  const age = Date.now() - sos.createdAt;
  if (!Number.isFinite(age) || age < 0 || age > MAX_SOS_AGE_MS) {
    return [];
  }
  const requested = sos.recipientUids || {};
  const recipientUids = Object.keys(requested).filter(uid =>
    validKey(uid) &&
    uid !== senderUid &&
    requested[uid] === true &&
    contacts[uid]?.status === "accepted"
  );
  const recipients = [];
  const usedPhones = new Set();
  for (const recipientUid of recipientUids) {
    if (recipients.length >= MAX_RECIPIENTS) break;
    const phoneNumber = await getVerifiedEmergencyPhone(recipientUid);
    if (validPhone(phoneNumber) && !usedPhones.has(phoneNumber)) {
      usedPhones.add(phoneNumber);
      recipients.push({ recipientUid, phoneNumber });
    }
  }
  return recipients;
}
async function enqueueRound(senderUid, eventId, round, runAt) {
  if (!canRunCallRounds()) return false;
  if (
    !validKey(senderUid) ||
    !validKey(eventId) ||
    !Number.isInteger(round) ||
    round < 1 ||
    round > MAX_CALL_ROUNDS ||
    !Number.isFinite(runAt)
  ) {
    return false;
  }
  await getFunctions().taskQueue("advanceSos").enqueue(
    { senderUid, eventId, stage: 3, round },
    {
      scheduleDelaySeconds: Math.max(
        0,
        Math.ceil((runAt - Date.now()) / 1000)
      )
    }
  );
  return true;
}
function nextRoundTime(state) {
  if (Number.isFinite(state.nextRoundAt) && state.nextRoundAt > 0) {
    return state.nextRoundAt;
  }
  return (state.finishedAt || Date.now()) + CALL_RETRY_SECONDS * 1000;
}
async function scheduleFollowingRound(senderUid, eventId, round) {
  if (!canRunCallRounds()) return;
  const db = getDatabase();
  const ref = db.ref(`sosCallRounds/${senderUid}/${eventId}/${round}`);
  const state = (await ref.get()).val();
  if (
    !state ||
    state.status !== "finished" ||
    !["pending", "scheduling_failed", "scheduled"].includes(state.nextRoundStatus)
  ) {
    return;
  }
  const nextRound = round + 1;
  if (nextRound > MAX_CALL_ROUNDS) return;
  const nextRef = db.ref(`sosCallRounds/${senderUid}/${eventId}/${nextRound}`);
  if ((await nextRef.get()).exists()) return;
  const eligible = await getEligibleCallRecipients(senderUid, eventId);
  if (eligible.length === 0) {
    await ref.transaction(current => {
      if (
        !current ||
        current.status !== "finished" ||
        !["pending", "scheduling_failed", "scheduled"].includes(current.nextRoundStatus)
      ) {
        return;
      }
      return {
        ...current,
        nextRoundStatus: "not_required",
        updatedAt: Date.now()
      };
    });
    return;
  }
  const runAt = nextRoundTime(state);
  try {
    const queued = await enqueueRound(senderUid, eventId, nextRound, runAt);
    if (!queued) return;
    await ref.transaction(current => {
      if (
        !current ||
        current.status !== "finished" ||
        !["pending", "scheduling_failed", "scheduled"].includes(current.nextRoundStatus)
      ) {
        return;
      }
      return {
        ...current,
        nextRoundAt: runAt,
        nextRoundStatus: "scheduled",
        nextRoundScheduledAt: Date.now(),
        updatedAt: Date.now()
      };
    });
  } catch (error) {
    await ref.transaction(current => {
      if (
        !current ||
        current.status !== "finished" ||
        !["pending", "scheduling_failed"].includes(current.nextRoundStatus)
      ) {
        return;
      }
      return {
        ...current,
        nextRoundAt: runAt,
        nextRoundStatus: "scheduling_failed",
        updatedAt: Date.now()
      };
    });
    throw error;
  }
}
async function runCallRound({ senderUid, eventId, round, placeCall }) {
  if (
    !canRunCallRounds() ||
    !validKey(senderUid) ||
    !validKey(eventId) ||
    !Number.isInteger(round) ||
    round < 1 ||
    round > MAX_CALL_ROUNDS ||
    typeof placeCall !== "function"
  ) {
    return;
  }
  const db = getDatabase();
  const roundRef = db.ref(`sosCallRounds/${senderUid}/${eventId}/${round}`);
  if (round > 1) {
    const previous = (
      await db.ref(`sosCallRounds/${senderUid}/${eventId}/${round - 1}`).get()
    ).val();
    if (
      !previous ||
      previous.status !== "finished" ||
      !["pending", "scheduled", "scheduling_failed"].includes(previous.nextRoundStatus) ||
      nextRoundTime(previous) > Date.now()
    ) {
      return;
    }
  }
  const existing = (await roundRef.get()).val();
  if (existing?.status === "finished") {
    if (existing.nextRoundStatus !== "scheduled") {
      await scheduleFollowingRound(senderUid, eventId, round);
    }
    return;
  }
  const recipients = await getEligibleCallRecipients(senderUid, eventId);
  const leaseId = randomUUID();
  const claim = await roundRef.transaction(current => {
    const now = Date.now();
    if (
      current?.status === "finished" ||
      (current?.status === "processing" && current.leaseUntil > now)
    ) {
      return;
    }
    return {
      ...(current || {}),
      status: "processing",
      startedAt: current?.startedAt || now,
      leaseId,
      leaseUntil: now + ROUND_LEASE_MS,
      recipientUids: current?.selectionComplete === true
        ? current.recipientUids || []
        : current?.recipientUids || recipients.map(item => item.recipientUid),
      selectionComplete: true,
      updatedAt: now
    };
  }, undefined, false);
  if (!claim.committed) return;
  const claimed = claim.snapshot.val();
  const selected = Array.isArray(claimed.recipientUids)
    ? claimed.recipientUids.filter(validKey).slice(0, MAX_RECIPIENTS)
    : [];
  let attempted = 0;
  let failed = 0;
  let skipped = 0;
  for (const recipientUid of selected) {
    if (!canRunCallRounds()) break;
    const lease = (await roundRef.get()).val();
    if (
      lease?.leaseId !== leaseId ||
      lease.status !== "processing" ||
      lease.leaseUntil <= Date.now()
    ) {
      return;
    }
    const eligible = await getEligibleCallRecipients(senderUid, eventId);
    const recipient = eligible.find(item => item.recipientUid === recipientUid);
    if (!recipient) {
      skipped++;
      continue;
    }
    try {
      const result = await placeCall({
        senderUid,
        eventId,
        recipientUid,
        phoneNumber: recipient.phoneNumber,
        round
      });
      if (result?.skipped) {
        skipped++;
      } else {
        attempted++;
      }
    } catch (error) {
      failed++;
      logger.warn("SOS call attempt failed");
    }
  }
  const remaining = await getEligibleCallRecipients(senderUid, eventId);
  const hasNextRound =
    canRunCallRounds() &&
    remaining.length > 0 &&
    round < MAX_CALL_ROUNDS;
  const finished = await roundRef.transaction(current => {
    if (
      !current ||
      current.leaseId !== leaseId ||
      current.status !== "processing" ||
      current.leaseUntil <= Date.now()
    ) {
      return;
    }
    const now = Date.now();
    return {
      ...current,
      status: "finished",
      attempted,
      failed,
      skipped,
      finishedAt: now,
      updatedAt: now,
      leaseId: null,
      leaseUntil: null,
      recoveryRequired: false,
      nextRoundStatus: hasNextRound
        ? "pending"
        : remaining.length === 0
          ? "not_required"
          : round >= MAX_CALL_ROUNDS
            ? "retry_limit_reached"
            : "disabled",
      nextRoundAt: hasNextRound
        ? now + CALL_RETRY_SECONDS * 1000
        : 0
    };
  }, undefined, false);
  if (finished.committed && hasNextRound) {
    await scheduleFollowingRound(senderUid, eventId, round);
  }
}
async function recoverCallRounds() {
  if (!canRunCallRounds()) return;
  const db = getDatabase();
  const snapshot = await db.ref("sosCallRounds").get();
  const now = Date.now();
  let recovered = 0;
  for (const [senderUid, events] of Object.entries(snapshot.val() || {})) {
    if (!validKey(senderUid)) continue;
    for (const [eventId, rounds] of Object.entries(events || {})) {
      if (!validKey(eventId)) continue;
      for (const [roundKey, state] of Object.entries(rounds || {})) {
        if (recovered >= 50) return;
        const round = Number(roundKey);
        if (
          !state ||
          !Number.isInteger(round) ||
          round < 1 ||
          round > MAX_CALL_ROUNDS ||
          String(round) !== roundKey
        ) {
          continue;
        }
        try {
          const leaseUntil = state.leaseUntil ||
            ((state.startedAt || 0) + ROUND_LEASE_MS);
          const interrupted =
            state.status === "processing" &&
            leaseUntil <= now;
          const schedulingFailed =
            state.status === "finished" &&
            ["pending", "scheduling_failed"].includes(state.nextRoundStatus);
          const missingNextRound =
            state.status === "finished" &&
            state.nextRoundStatus === "scheduled" &&
            nextRoundTime(state) + 60000 <= now &&
            !rounds[String(round + 1)];
          if (!interrupted && !schedulingFailed && !missingNextRound) continue;
          const eligible = await getEligibleCallRecipients(senderUid, eventId);
          if (eligible.length === 0) {
            const ref = db.ref(`sosCallRounds/${senderUid}/${eventId}/${round}`);
            await ref.transaction(current => {
              if (!current) return;
              if (current.status === "processing") {
                const expiry = current.leaseUntil ||
                  ((current.startedAt || 0) + ROUND_LEASE_MS);
                if (expiry > Date.now()) return;
              } else if (
                current.status !== "finished" ||
                !["pending", "scheduling_failed", "scheduled"].includes(current.nextRoundStatus)
              ) {
                return;
              }
              return {
                ...current,
                status: "finished",
                finishedAt: current.finishedAt || Date.now(),
                leaseId: null,
                leaseUntil: null,
                recoveryRequired: false,
                nextRoundStatus: "not_required",
                nextRoundAt: 0,
                updatedAt: Date.now()
              };
            }, undefined, false);
            recovered++;
            continue;
          }
          if (interrupted) {
            await enqueueRound(senderUid, eventId, round, now);
          } else {
            await scheduleFollowingRound(senderUid, eventId, round);
          }
          recovered++;
        } catch (error) {
          logger.warn("SOS call round recovery failed");
        }
      }
    }
  }
}
module.exports = {
  runCallRound,
  getEligibleCallRecipients,
  recoverCallRounds
};
