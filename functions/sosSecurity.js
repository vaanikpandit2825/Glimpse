
"use strict";
const { HttpsError } = require("firebase-functions/v2/https");
const { getAuth } = require("firebase-admin/auth");
const { getDatabase } = require("firebase-admin/database");
function validKey(value) {
  return typeof value === "string" &&
    /^[A-Za-z0-9_-]{1,128}$/.test(value) &&
    !["__proto__", "constructor", "prototype"].includes(value);
}
function validPhone(value) {
  return typeof value === "string" &&
    /^\+[1-9]\d{7,14}$/.test(value);
}
function isLocalEnvironment() {
  return process.env.FUNCTIONS_EMULATOR === "true" &&
    process.env.GCLOUD_PROJECT === "demo-glimpse" &&
    Boolean(process.env.FIREBASE_DATABASE_EMULATOR_HOST);
}
function isStagingEnvironment() {
  const project = process.env.SOS_STAGING_PROJECT_ID;
  return Boolean(project) &&
    process.env.GCLOUD_PROJECT === project &&
    project !== "demo-glimpse" &&
    project !== "glimpse-e0aab" &&
    process.env.FUNCTIONS_EMULATOR !== "true" &&
    !process.env.FIREBASE_DATABASE_EMULATOR_HOST;
}
function requireAllowedEnvironment() {
  if (!isLocalEnvironment() && !isStagingEnvironment()) {
    throw new HttpsError(
      "failed-precondition",
      "Emergency services are not enabled in this environment."
    );
  }
}
function requireCreationEnabled() {
  requireAllowedEnvironment();
  if (
    isStagingEnvironment() &&
    process.env.SOS_LIVE_DELIVERY_ENABLED !== "true"
  ) {
    throw new HttpsError(
      "failed-precondition",
      "Emergency delivery is not enabled."
    );
  }
}
async function getEnabledUser(uid) {
  if (!validKey(uid)) return null;
  try {
    const user = await getAuth().getUser(uid);
    return user.disabled ? null : user;
  } catch (error) {
    if (error.code === "auth/user-not-found") return null;
    throw error;
  }
}
async function requireUser(request) {
  requireAllowedEnvironment();
  const uid = request.auth?.uid;
  if (!validKey(uid)) {
    throw new HttpsError("unauthenticated", "Please log in.");
  }
  const user = await getEnabledUser(uid);
  if (!user) {
    throw new HttpsError("permission-denied", "Account unavailable.");
  }
  if (!isLocalEnvironment()) {
    const validAfter = Date.parse(user.tokensValidAfterTime || "");
    const authTime = Number(request.auth?.token?.auth_time);
    if (
      Number.isFinite(validAfter) &&
      (!Number.isFinite(authTime) ||
        authTime < Math.floor(validAfter / 1000))
    ) {
      throw new HttpsError(
        "unauthenticated",
        "Please log in again."
      );
    }
  }
  return user;
}
async function getAuthorizedActiveEvent(senderUid, eventId, recipientUid) {
  if (
    !validKey(senderUid) ||
    !validKey(eventId) ||
    !validKey(recipientUid) ||
    senderUid === recipientUid
  ) {
    return null;
  }
  const db = getDatabase();
  const [eventSnapshot, contactSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`emergencyContacts/${senderUid}/${recipientUid}`).get()
  ]);
  const event = eventSnapshot.val();
  const contact = contactSnapshot.val();
  if (
    !event ||
    event.id !== eventId ||
    event.userUid !== senderUid ||
    event.status !== "active" ||
    event.recipientUids?.[recipientUid] !== true ||
    contact?.status !== "accepted"
  ) {
    return null;
  }
  return event;
}
module.exports = {
  validKey,
  validPhone,
  isLocalEnvironment,
  isStagingEnvironment,
  requireAllowedEnvironment,
  requireCreationEnabled,
  getEnabledUser,
  requireUser,
  getAuthorizedActiveEvent
};
