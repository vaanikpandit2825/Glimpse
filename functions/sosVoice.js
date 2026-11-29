
"use strict";
const twilio = require("twilio");
const { randomUUID } = require("node:crypto");
const { getDatabase } = require("firebase-admin/database");
const { getVerifiedEmergencyPhone } = require("./sosPhoneSettings");
const { reserveEmergencyCall } = require("./sosCallRateLimit");
const MAX_CALL_DURATION_SECONDS = 45;
const MAX_SOS_AGE_MS = 15 * 60 * 1000;
const TERMINAL_STATUSES = [
  "completed",
  "canceled",
  "failed",
  "busy",
  "no-answer",
  "stopped",
  "skipped"
];
const validKey = value =>
  typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
const validCallSid = value =>
  typeof value === "string" && /^CA[a-fA-F0-9]{32}$/.test(value);
function canPlaceCalls() {
  const project = process.env.SOS_STAGING_PROJECT_ID;
  return Boolean(project) &&
    process.env.GCLOUD_PROJECT === project &&
    project !== "demo-glimpse" &&
    project !== "glimpse-e0aab" &&
    process.env.FUNCTIONS_EMULATOR !== "true" &&
    process.env.SOS_LIVE_DELIVERY_ENABLED === "true" &&
    process.env.SOS_VOICE_ENABLED === "true";
}
async function isCallEligible({ senderUid, eventId, recipientUid, phoneNumber }) {
  if (!canPlaceCalls()) return false;
  const db = getDatabase();
  const [eventSnapshot, ackSnapshot, contactSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get(),
    db.ref(`emergencyContacts/${senderUid}/${recipientUid}`).get()
  ]);
  const event = eventSnapshot.val();
  const contact = contactSnapshot.val();
  if (
    !event ||
    event.status !== "active" ||
    event.userUid !== senderUid ||
    event.id !== eventId ||
    ackSnapshot.exists() ||
    senderUid === recipientUid ||
    event.recipientUids?.[recipientUid] !== true ||
    contact?.status !== "accepted"
  ) {
    return false;
  }
  const age = Date.now() - event.createdAt;
  if (!Number.isFinite(age) || age < 0 || age > MAX_SOS_AGE_MS) {
    return false;
  }
  const verifiedPhone = await getVerifiedEmergencyPhone(recipientUid);
  return Boolean(verifiedPhone) && verifiedPhone === phoneNumber;
}
function validateWebhook(value) {
  const url = new URL(value);
  if (
    url.protocol !== "https:" ||
    url.search ||
    url.hash ||
    url.username ||
    url.password
  ) {
    throw new Error("Invalid SOS webhook URL");
  }
  return url;
}
async function markSkipped(attemptRef, attemptId, reason) {
  await attemptRef.transaction(current => {
    if (
      !current ||
      current.attemptId !== attemptId ||
      current.callSid ||
      TERMINAL_STATUSES.includes(current.status)
    ) {
      return;
    }
    return {
      ...current,
      status: "skipped",
      reason,
      finishedAt: Date.now(),
      updatedAt: Date.now()
    };
  });
  return { skipped: true, reason };
}
async function startEmergencyCall({
  senderUid,
  eventId,
  recipientUid,
  phoneNumber,
  round,
  accountSid,
  authToken,
  fromNumber,
  webhookBaseUrl
}) {
  if (!canPlaceCalls()) {
    return { skipped: true, reason: "voice_disabled" };
  }
  if (
    !validKey(senderUid) ||
    !validKey(eventId) ||
    !validKey(recipientUid) ||
    !Number.isInteger(round) ||
    round < 1 ||
    round > 5
  ) {
    return { skipped: true, reason: "invalid_call_details" };
  }
  if (
    typeof phoneNumber !== "string" ||
    !/^\+[1-9]\d{7,14}$/.test(phoneNumber) ||
    typeof fromNumber !== "string" ||
    !/^\+[1-9]\d{7,14}$/.test(fromNumber) ||
    typeof accountSid !== "string" ||
    !/^AC[a-fA-F0-9]{32}$/.test(accountSid) ||
    !authToken
  ) {
    throw new Error("Invalid SOS telephone configuration");
  }
  const url = validateWebhook(webhookBaseUrl);
  const statusCallbackUrl = validateWebhook(process.env.SOS_CALL_STATUS_URL);
  const callDetails = { senderUid, eventId, recipientUid, phoneNumber };
  if (!(await isCallEligible(callDetails))) {
    return { skipped: true, reason: "not_eligible" };
  }
  const db = getDatabase();
  const attemptId = randomUUID();
  const attemptRef = db.ref(
    `sosCallAttempts/${senderUid}/${eventId}/${round}/${recipientUid}`
  );
  const claim = await attemptRef.transaction(current => {
    if (current !== null) return;
    return {
      attemptId,
      senderUid,
      eventId,
      recipientUid,
      round,
      accountSid,
      status: "creating",
      createdAt: Date.now(),
      updatedAt: Date.now()
    };
  }, undefined, false);
  if (!claim.committed) {
    return { skipped: true, reason: "duplicate_attempt" };
  }
  url.searchParams.set("senderUid", senderUid);
  url.searchParams.set("eventId", eventId);
  url.searchParams.set("recipientUid", recipientUid);
  url.searchParams.set("round", String(round));
  url.searchParams.set("attemptId", attemptId);
  statusCallbackUrl.search = url.search;
  if (!(await isCallEligible(callDetails))) {
    return markSkipped(attemptRef, attemptId, "no_longer_eligible");
  }
  let reservation;
  try {
    reservation = await reserveEmergencyCall({ phoneNumber, attemptId });
  } catch (error) {
    await markSkipped(attemptRef, attemptId, "reservation_failed");
    throw error;
  }
  if (!reservation.allowed) {
    return markSkipped(attemptRef, attemptId, reservation.reason);
  }
  if (!(await isCallEligible(callDetails))) {
    return markSkipped(attemptRef, attemptId, "no_longer_eligible");
  }
  const authorized = await attemptRef.transaction(current => {
    if (
      !current ||
      current.attemptId !== attemptId ||
      current.status !== "creating" ||
      current.cancellationRequested === true ||
      current.submissionStartedAt
    ) {
      return;
    }
    return {
      ...current,
      submissionStartedAt: Date.now(),
      updatedAt: Date.now()
    };
  });
  if (!authorized.committed) {
    return markSkipped(attemptRef, attemptId, "submission_cancelled");
  }
  if (!(await isCallEligible(callDetails))) {
    return markSkipped(attemptRef, attemptId, "no_longer_eligible");
  }
  const client = twilio(accountSid, authToken, {
    autoRetry: false,
    timeout: 15000
  });
  let call;
  try {
    call = await client.calls.create({
      to: phoneNumber,
      from: fromNumber,
      url: url.toString(),
      method: "POST",
      timeout: 20,
      timeLimit: MAX_CALL_DURATION_SECONDS,
      statusCallback: statusCallbackUrl.toString(),
      statusCallbackMethod: "POST",
      statusCallbackEvent: [
        "initiated",
        "ringing",
        "answered",
        "completed"
      ]
    });
  } catch (error) {
    await attemptRef.transaction(current => {
      if (
        !current ||
        current.attemptId !== attemptId ||
        current.callSid ||
        TERMINAL_STATUSES.includes(current.status)
      ) {
        return;
      }
      return {
        ...current,
        status: "creation_unknown",
        recoveryRequired: true,
        updatedAt: Date.now()
      };
    });
    throw error;
  }
  if (!validCallSid(call.sid)) {
    await attemptRef.transaction(current => {
      if (
        !current ||
        current.attemptId !== attemptId ||
        current.callSid ||
        TERMINAL_STATUSES.includes(current.status)
      ) {
        return;
      }
      return {
        ...current,
        status: "creation_unknown",
        recoveryRequired: true,
        updatedAt: Date.now()
      };
    });
    throw new Error("Provider call identifier unavailable");
  }
  const binding = await attemptRef.transaction(current => {
    if (
      !current ||
      current.attemptId !== attemptId ||
      current.accountSid !== accountSid ||
      (current.callSid && current.callSid !== call.sid)
    ) {
      return;
    }
    return {
      ...current,
      callSid: call.sid,
      providerStatus: current.providerStatus || call.status,
      status: ["creating", "creation_unknown"].includes(current.status)
        ? "submitted"
        : current.status,
      updatedAt: Date.now()
    };
  });
  if (!binding.committed) {
    await stopTrackedCall({ client, callSid: call.sid });
    throw new Error("Unable to bind provider call to SOS attempt");
  }
  const state = binding.snapshot.val();
  const ack = (
    await db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get()
  ).val();
  const acknowledgingCall =
    ack?.method === "voice_call" &&
    ack.callSid === call.sid;
  if (
    !acknowledgingCall &&
    (
      state.cancellationRequested === true ||
      !(await isCallEligible(callDetails))
    )
  ) {
    const stopped = await requestAttemptCancellation({
      attemptRef,
      attemptId,
      client
    });
    return {
      skipped: false,
      callSid: call.sid,
      attemptId,
      status: stopped ? "stopped" : "stop_pending"
    };
  }
  return {
    skipped: false,
    callSid: call.sid,
    attemptId,
    status: state.status
  };
}
async function stopTrackedCall({ client, callSid }) {
  if (!validCallSid(callSid)) return false;
  try {
    const call = await client.calls(callSid).fetch();
    if (TERMINAL_STATUSES.includes(call.status)) return true;
    const updated = await client.calls(callSid).update({
      status: call.status === "in-progress"
        ? "completed"
        : "canceled"
    });
    return TERMINAL_STATUSES.includes(updated.status);
  } catch (error) {
    return false;
  }
}
async function requestAttemptCancellation({
  attemptRef,
  attemptId,
  client,
  exceptCallSid = null
}) {
  const claim = await attemptRef.transaction(current => {
    if (
      !current ||
      current.attemptId !== attemptId ||
      TERMINAL_STATUSES.includes(current.status) ||
      (exceptCallSid && current.callSid === exceptCallSid)
    ) {
      return;
    }
    return {
      ...current,
      cancellationRequested: true,
      updatedAt: Date.now()
    };
  });
  const current = claim.snapshot.val();
  if (!claim.committed) {
    return Boolean(
      current &&
      (
        TERMINAL_STATUSES.includes(current.status) ||
        (exceptCallSid && current.callSid === exceptCallSid)
      )
    );
  }
  if (!validCallSid(current.callSid)) {
    return false;
  }
  const stopped = await stopTrackedCall({
    client,
    callSid: current.callSid
  });
  await attemptRef.transaction(latest => {
    if (
      !latest ||
      latest.attemptId !== attemptId ||
      latest.callSid !== current.callSid ||
      TERMINAL_STATUSES.includes(latest.status)
    ) {
      return;
    }
    return {
      ...latest,
      cancellationRequested: true,
      status: stopped ? "stopped" : "stop_pending",
      recoveryRequired: !stopped,
      finishedAt: stopped ? Date.now() : null,
      updatedAt: Date.now()
    };
  });
  return stopped;
}
module.exports = {
  startEmergencyCall,
  stopTrackedCall,
  requestAttemptCancellation,
  TERMINAL_STATUSES
};
