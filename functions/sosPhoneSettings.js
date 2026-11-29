
"use strict";
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getDatabase, ServerValue } = require("firebase-admin/database");
const {
  validKey,
  validPhone,
  requireUser,
  getEnabledUser,
  getAuthorizedActiveEvent
} = require("./sosSecurity");
async function readSettings(uid) {
  return (
    await getDatabase()
      .ref(`sosPhoneSettings/${uid}`)
      .get()
  ).val() || {};
}
exports.getSosPhoneSettings = onCall(
  { region: "us-central1" },
  async request => {
    const user = await requireUser(request);
    const settings = await readSettings(user.uid);
    const phoneNumber = user.phoneNumber || "";
    const verified = validPhone(phoneNumber);
    return {
      verified,
      maskedPhoneNumber: verified
        ? `******${phoneNumber.slice(-4)}`
        : "",
      voiceCallConsent:
        verified &&
        settings.voiceCallConsent === true &&
        settings.consentedPhoneNumber === phoneNumber,
      callbackConsent:
        verified &&
        settings.callbackConsent === true &&
        settings.callbackPhoneNumber === phoneNumber
    };
  }
);
async function updateConsent(request, consentField, phoneField) {
  const user = await requireUser(request);
  const enabled = request.data?.enabled;
  if (typeof enabled !== "boolean") {
    throw new HttpsError(
      "invalid-argument",
      "Consent must be true or false."
    );
  }
  if (enabled && !validPhone(user.phoneNumber)) {
    throw new HttpsError(
      "failed-precondition",
      "Verify your phone number first."
    );
  }
  const latestUser = await requireUser(request);
  if (
    enabled &&
    (
      !validPhone(latestUser.phoneNumber) ||
      latestUser.phoneNumber !== user.phoneNumber
    )
  ) {
    throw new HttpsError(
      "failed-precondition",
      "Your verified phone number has changed."
    );
  }
  await getDatabase()
    .ref(`sosPhoneSettings/${user.uid}`)
    .update({
      [consentField]: enabled,
      [phoneField]: enabled ? latestUser.phoneNumber : null,
      updatedAt: ServerValue.TIMESTAMP
    });
  return {
    success: true,
    [consentField]: enabled
  };
}
exports.setSosVoiceConsent = onCall(
  { region: "us-central1" },
  async request => {
    return updateConsent(
      request,
      "voiceCallConsent",
      "consentedPhoneNumber"
    );
  }
);
exports.setSosCallbackConsent = onCall(
  { region: "us-central1" },
  async request => {
    return updateConsent(
      request,
      "callbackConsent",
      "callbackPhoneNumber"
    );
  }
);
async function getVerifiedEmergencyPhone(uid) {
  if (!validKey(uid)) return null;
  const user = await getEnabledUser(uid);
  if (!user || !validPhone(user.phoneNumber)) {
    return null;
  }
  const settings = await readSettings(uid);
  if (
    settings.voiceCallConsent !== true ||
    settings.consentedPhoneNumber !== user.phoneNumber
  ) {
    return null;
  }
  const latestUser = await getEnabledUser(uid);
  if (
    !latestUser ||
    latestUser.phoneNumber !== user.phoneNumber
  ) {
    return null;
  }
  const latestSettings = await readSettings(uid);
  if (
    latestSettings.voiceCallConsent !== true ||
    latestSettings.consentedPhoneNumber !== latestUser.phoneNumber
  ) {
    return null;
  }
  return latestUser.phoneNumber;
}
async function getConsentedCallbackPhone(uid) {
  const user = await getEnabledUser(uid);
  if (!user || !validPhone(user.phoneNumber)) {
    return null;
  }
  const settings = await readSettings(uid);
  if (
    settings.callbackConsent !== true ||
    settings.callbackPhoneNumber !== user.phoneNumber
  ) {
    return null;
  }
  return user.phoneNumber;
}
exports.getSosCallbackNumber = onCall(
  { region: "us-central1" },
  async request => {
    const recipient = await requireUser(request);
    const senderUid = request.data?.senderUid;
    const eventId = request.data?.eventId;
    if (
      !validKey(senderUid) ||
      !validKey(eventId) ||
      senderUid === recipient.uid
    ) {
      throw new HttpsError(
        "invalid-argument",
        "Invalid emergency request."
      );
    }
    const event = await getAuthorizedActiveEvent(
      senderUid,
      eventId,
      recipient.uid
    );
    if (!event) {
      throw new HttpsError(
        "permission-denied",
        "Emergency callback unavailable."
      );
    }
    const phoneNumber = await getConsentedCallbackPhone(senderUid);
    if (!phoneNumber) {
      return { available: false };
    }
    await requireUser(request);
    const latestPhone = await getConsentedCallbackPhone(senderUid);
    if (!latestPhone || latestPhone !== phoneNumber) {
      return { available: false };
    }
    const latestEvent = await getAuthorizedActiveEvent(
      senderUid,
      eventId,
      recipient.uid
    );
    if (!latestEvent) {
      throw new HttpsError(
        "permission-denied",
        "Emergency callback unavailable."
      );
    }
    return {
      available: true,
      phoneNumber: latestPhone
    };
  }
);
exports.getVerifiedEmergencyPhone = getVerifiedEmergencyPhone;
