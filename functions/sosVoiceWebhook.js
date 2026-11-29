
"use strict";
const twilio = require("twilio");
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { getDatabase } = require("firebase-admin/database");
const { getVerifiedEmergencyPhone } = require("./sosPhoneSettings");
const {
  validKey,
  isStagingEnvironment,
  getAuthorizedActiveEvent
} = require("./sosSecurity");
const TWILIO_AUTH_TOKEN = defineSecret("TWILIO_AUTH_TOKEN");
const TWILIO_ACCOUNT_SID = defineSecret("TWILIO_ACCOUNT_SID");
const allowedStatuses = new Set([
  "creating",
  "submitted",
  "creation_unknown"
]);
function validCallSid(value) {
  return typeof value === "string" &&
    /^CA[a-fA-F0-9]{32}$/.test(value);
}
function validWebhookUrl(value) {
  if (typeof value !== "string") return false;
  try {
    const url = new URL(value);
    return url.protocol === "https:" &&
      !url.username &&
      !url.password &&
      !url.search &&
      !url.hash;
  } catch {
    return false;
  }
}
function voiceEnabled() {
  return isStagingEnvironment() &&
    process.env.SOS_LIVE_DELIVERY_ENABLED === "true" &&
    process.env.SOS_VOICE_ENABLED === "true";
}
function matchesAttempt(attempt, details) {
  return Boolean(
    attempt &&
    attempt.attemptId === details.attemptId &&
    attempt.senderUid === details.senderUid &&
    attempt.eventId === details.eventId &&
    attempt.recipientUid === details.recipientUid &&
    attempt.round === details.round &&
    attempt.accountSid === details.accountSid &&
    (!attempt.callSid || attempt.callSid === details.callSid)
  );
}
function activeAttempt(attempt, details) {
  return matchesAttempt(attempt, details) &&
    attempt.cancellationRequested !== true &&
    allowedStatuses.has(attempt.status);
}
async function getCallAuthorization(details, attemptRef, ackRef) {
  if (!voiceEnabled()) return false;
  const [
    event,
    attemptSnapshot,
    acknowledgmentSnapshot,
    phoneNumber
  ] = await Promise.all([
    getAuthorizedActiveEvent(
      details.senderUid,
      details.eventId,
      details.recipientUid
    ),
    attemptRef.get(),
    ackRef.get(),
    getVerifiedEmergencyPhone(details.recipientUid)
  ]);
  if (
    !event ||
    !Number.isFinite(event.createdAt) ||
    event.createdAt > Date.now() ||
    Date.now() - event.createdAt > 15 * 60 * 1000 ||
    acknowledgmentSnapshot.exists() ||
    !activeAttempt(attemptSnapshot.val(), details) ||
    !phoneNumber ||
    phoneNumber !== details.to
  ) {
    return false;
  }
  return true;
}
exports.sosVoiceWebhook = onRequest(
  {
    region: "us-central1",
    secrets: [
      TWILIO_AUTH_TOKEN,
      TWILIO_ACCOUNT_SID
    ]
  },
  async (req, res) => {
    if (!isStagingEnvironment()) {
      return res.status(403).send("Voice service disabled");
    }
    if (req.method !== "POST") {
      return res.status(405).send("Method not allowed");
    }
    const webhookUrl = process.env.SOS_VOICE_WEBHOOK_URL;
    if (!validWebhookUrl(webhookUrl)) {
      return res.status(503).send("Voice service unavailable");
    }
    if (!req.is("application/x-www-form-urlencoded")) {
      return res.status(415).send("Unsupported content type");
    }
    const signature = req.get("X-Twilio-Signature") || "";
    const queryIndex = req.originalUrl.indexOf("?");
    const rawQuery = queryIndex >= 0
      ? req.originalUrl.substring(queryIndex)
      : "";
    const signedUrl = webhookUrl + rawQuery;
    if (
      !signature ||
      !twilio.validateRequest(
        TWILIO_AUTH_TOKEN.value(),
        signature,
        signedUrl,
        req.body || {}
      )
    ) {
      return res.status(403).send("Invalid signature");
    }
    const {
      senderUid,
      eventId,
      recipientUid,
      round,
      attemptId,
      action
    } = req.query;
    const roundNumber = Number(round);
    const callSid = req.body?.CallSid;
    const accountSid = req.body?.AccountSid;
    const to = req.body?.To;
    if (
      !validKey(senderUid) ||
      !validKey(eventId) ||
      !validKey(recipientUid) ||
      !validKey(attemptId) ||
      senderUid === recipientUid ||
      typeof round !== "string" ||
      !Number.isInteger(roundNumber) ||
      roundNumber < 1 ||
      roundNumber > 5 ||
      String(roundNumber) !== round ||
      !validCallSid(callSid) ||
      accountSid !== TWILIO_ACCOUNT_SID.value() ||
      typeof to !== "string" ||
      (
        action !== undefined &&
        action !== "acknowledge"
      )
    ) {
      return res.status(400).send("Invalid call details");
    }
    const response = new twilio.twiml.VoiceResponse();
    function finish() {
      return res.type("text/xml").send(response.toString());
    }
    function endCall(message) {
      response.say(message);
      response.hangup();
      return finish();
    }
    if (!voiceEnabled()) {
      return endCall(
        "This emergency call is no longer available."
      );
    }
    const details = {
      senderUid,
      eventId,
      recipientUid,
      round: roundNumber,
      attemptId,
      callSid,
      accountSid,
      to
    };
    const db = getDatabase();
    const attemptRef = db.ref(
      `sosCallAttempts/${senderUid}/${eventId}/${roundNumber}/${recipientUid}`
    );
    const ackRef = db.ref(
      `sosAcknowledgements/${senderUid}/${eventId}`
    );
    if (!await getCallAuthorization(details, attemptRef, ackRef)) {
      return endCall(
        "This emergency alert is no longer awaiting your response."
      );
    }
    const binding = await attemptRef.transaction(
      current => {
        if (!activeAttempt(current, details)) return;
        return {
          ...current,
          callSid,
          updatedAt: Date.now()
        };
      },
      undefined,
      false
    );
    if (!binding.committed) {
      return endCall(
        "This emergency call could not be verified."
      );
    }
    if (!await getCallAuthorization(details, attemptRef, ackRef)) {
      return endCall(
        "This emergency call is no longer authorized."
      );
    }
    if (action === "acknowledge") {
      if (req.body?.Digits !== "1") {
        return endCall(
          "No acknowledgment was received."
        );
      }
      if (!await getCallAuthorization(details, attemptRef, ackRef)) {
        return endCall(
          "This emergency alert is no longer awaiting your response."
        );
      }
      const result = await ackRef.transaction(
        current => {
          if (current !== null) return;
          return {
            acknowledgedBy: recipientUid,
            acknowledgedAt: Date.now(),
            method: "voice_call",
            callSid,
            attemptId
          };
        },
        undefined,
        false
      );
      const acknowledgment = result.committed
        ? result.snapshot.val()
        : (await ackRef.get()).val();
      if (
        acknowledgment?.acknowledgedBy === recipientUid &&
        acknowledgment?.method === "voice_call" &&
        acknowledgment?.callSid === callSid &&
        acknowledgment?.attemptId === attemptId
      ) {
        return endCall(
          "Your emergency acknowledgment has been recorded. " +
          "Please open GLIMPSE to view the emergency details."
        );
      }
      if (acknowledgment) {
        return endCall(
          "This emergency has already been acknowledged."
        );
      }
      return endCall(
        "Your acknowledgment could not be confirmed. " +
        "Please open GLIMPSE to respond."
      );
    }
    const acknowledgmentUrl = new URL(webhookUrl);
    acknowledgmentUrl.searchParams.set("senderUid", senderUid);
    acknowledgmentUrl.searchParams.set("eventId", eventId);
    acknowledgmentUrl.searchParams.set("recipientUid", recipientUid);
    acknowledgmentUrl.searchParams.set("round", String(roundNumber));
    acknowledgmentUrl.searchParams.set("attemptId", attemptId);
    acknowledgmentUrl.searchParams.set("action", "acknowledge");
    const gather = response.gather({
      input: "dtmf",
      numDigits: 1,
      timeout: 10,
      action: acknowledgmentUrl.toString(),
      method: "POST"
    });
    gather.say(
      "This is an emergency alert from GLIMPSE. " +
      "One of your trusted contacts has activated an SOS. " +
      "Please open GLIMPSE to view their location " +
      "and emergency details. " +
      "Press 1 to acknowledge this emergency."
    );
    response.say("No acknowledgment was received.");
    response.hangup();
    return finish();
  }
);
