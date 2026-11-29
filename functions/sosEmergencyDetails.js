"use strict";
const { getDatabase } = require("firebase-admin/database");
const { onValueWritten } = require("firebase-functions/v2/database");
const {
  validKey,
  isLocalEnvironment,
  isStagingEnvironment
} = require("./sosSecurity");
const MAX_LOCATION_AGE_MS = 120000;
function environmentAllowed() {
  return isLocalEnvironment() || isStagingEnvironment();
}
function validLocation(location) {
  return Boolean(
    location &&
    Number.isFinite(location.latitude) &&
    Number.isFinite(location.longitude) &&
    Number.isSafeInteger(location.timestamp) &&
    location.latitude >= -90 &&
    location.latitude <= 90 &&
    location.longitude >= -180 &&
    location.longitude <= 180 &&
    location.timestamp > 0 &&
    location.timestamp <= Date.now() + 30000
  );
}
function isActiveEvent(sos, senderUid, eventId) {
  return Boolean(
    sos &&
    sos.id === eventId &&
    sos.userUid === senderUid &&
    sos.status === "active"
  );
}
function sanitizeLocation(location) {
  if (!validLocation(location)) return null;
  return {
    latitude: location.latitude,
    longitude: location.longitude,
    timestamp: location.timestamp
  };
}
function newestLocation(...locations) {
  return locations
    .filter(validLocation)
    .reduce((latest, location) => {
      if (!latest || location.timestamp > latest.timestamp) {
        return sanitizeLocation(location);
      }
      return latest;
    }, null);
}
function sanitizePhotoUrl(value) {
  if (
    typeof value !== "string" ||
    value.length > 2048
  ) {
    return "";
  }
  try {
    const url = new URL(value);
    if (
      url.protocol !== "https:" ||
      url.username ||
      url.password
    ) {
      return "";
    }
    return value;
  } catch {
    return "";
  }
}
async function clearEmergencyDetails(db, senderUid, eventId) {
  await db.ref().update({
    [`sosEmergencyDetails/${senderUid}/${eventId}`]: null,
    [`sosLocations/${senderUid}/${eventId}`]: null
  });
}
async function publishEmergencyDetails(senderUid, eventId) {
  if (
    !environmentAllowed() ||
    !validKey(senderUid) ||
    !validKey(eventId)
  ) {
    return;
  }
  const db = getDatabase();
  const eventRef = db.ref(`sosEvents/${senderUid}/${eventId}`);
  const detailsRef = db.ref(`sosEmergencyDetails/${senderUid}/${eventId}`);
  const locationRef = db.ref(`sosLocations/${senderUid}/${eventId}`);
  const profileRef = db.ref(`profiles/${senderUid}`);
  const [
    eventSnapshot,
    profileSnapshot,
    locationSnapshot
  ] = await Promise.all([
    eventRef.get(),
    profileRef.get(),
    locationRef.get()
  ]);
  const sos = eventSnapshot.val();
  if (!isActiveEvent(sos, senderUid, eventId)) {
    await clearEmergencyDetails(db, senderUid, eventId);
    return;
  }
  const profile = profileSnapshot.val() || {};
  const emergencyLocation = sanitizeLocation(locationSnapshot.val());
  const initialLocation = sanitizeLocation({
    latitude: sos.latitude,
    longitude: sos.longitude,
    timestamp: sos.locationTimestamp
  });
  const name = typeof profile.name === "string"
    ? profile.name.slice(0, 80)
    : "";
  const glimpseId = typeof profile.glimpseId === "string"
    ? profile.glimpseId.slice(0, 8)
    : "";
  const profilePhotoUrl = sanitizePhotoUrl(profile.profilePhotoUrl);
  const latestEvent = (await eventRef.get()).val();
  if (!isActiveEvent(latestEvent, senderUid, eventId)) {
    await clearEmergencyDetails(db, senderUid, eventId);
    return;
  }
  await detailsRef.transaction(current => {
    const location = newestLocation(
      current?.latestLocation,
      emergencyLocation,
      initialLocation
    );
    const now = Date.now();
    const details = {
      senderUid,
      eventId,
      name,
      glimpseId,
      profilePhotoUrl,
      updatedAt: now,
      locationFreshAtPublish: false
    };
    if (location) {
      const age = now - location.timestamp;
      details.latestLocation = location;
      details.locationFreshAtPublish =
        age >= 0 && age <= MAX_LOCATION_AGE_MS;
    }
    return details;
  }, undefined, false);
  const finalEvent = (await eventRef.get()).val();
  if (!isActiveEvent(finalEvent, senderUid, eventId)) {
    await clearEmergencyDetails(db, senderUid, eventId);
  }
}
function createEmergencyDetailsTriggers({ instance, region }) {
  const onSosDetailsChanged = onValueWritten(
    {
      ref: "/sosEvents/{senderUid}/{eventId}",
      instance,
      region,
      retry: true
    },
    async event => {
      if (!environmentAllowed()) return;
      const { senderUid, eventId } = event.params;
      await publishEmergencyDetails(senderUid, eventId);
    }
  );
  const onSosLocationChanged = onValueWritten(
    {
      ref: "/sosLocations/{senderUid}/{eventId}",
      instance,
      region,
      retry: true
    },
    async event => {
      if (!environmentAllowed()) return;
      if (!event.data.after.exists()) return;
      const { senderUid, eventId } = event.params;
      await publishEmergencyDetails(senderUid, eventId);
    }
  );
  return {
    onSosDetailsChanged,
    onSosLocationChanged
  };
}
module.exports = {
  createEmergencyDetailsTriggers
};
