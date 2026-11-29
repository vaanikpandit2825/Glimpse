
"use strict";
const { onValueCreated, onValueUpdated } = require("firebase-functions/v2/database");
const { getDatabase } = require("firebase-admin/database");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");
const validKey = value =>
  typeof value === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(value);
function canSendCleanup() {
  const project = process.env.SOS_STAGING_PROJECT_ID;
  return Boolean(project) &&
    process.env.GCLOUD_PROJECT === project &&
    project !== "demo-glimpse" &&
    project !== "glimpse-e0aab" &&
    process.env.FUNCTIONS_EMULATOR !== "true" &&
    process.env.SOS_LIVE_DELIVERY_ENABLED === "true";
}
async function sendSosCleanup(senderUid, eventId) {
  if (!canSendCleanup()) return;
  if (!validKey(senderUid) || !validKey(eventId)) return;
  const db = getDatabase();
  const [eventSnapshot, ackSnapshot, contactsSnapshot] = await Promise.all([
    db.ref(`sosEvents/${senderUid}/${eventId}`).get(),
    db.ref(`sosAcknowledgements/${senderUid}/${eventId}`).get(),
    db.ref(`emergencyContacts/${senderUid}`).get()
  ]);
  const event = eventSnapshot.val();
  const contacts = contactsSnapshot.val() || {};
  if (
    !event ||
    event.id !== eventId ||
    event.userUid !== senderUid
  ) {
    return;
  }
  let type;
  if (event.status === "cancelled" || event.status === "canceled") {
    type = "SOS_CANCELLED";
  } else if (event.status === "resolved") {
    type = "SOS_RESOLVED";
  } else if (event.status === "active" && ackSnapshot.exists()) {
    type = "SOS_ACKNOWLEDGED";
  } else {
    return;
  }
  const recipients = Object.keys(event.recipientUids || {}).filter(uid =>
    validKey(uid) &&
    uid !== senderUid &&
    event.recipientUids[uid] === true &&
    contacts[uid]?.status === "accepted"
  );
  let accepted = 0;
  let failed = 0;
  let retryRequired = false;
  for (const recipientUid of recipients) {
    if (!canSendCleanup()) return;
    const contactSnapshot = await db
      .ref(`emergencyContacts/${senderUid}/${recipientUid}`)
      .get();
    if (contactSnapshot.child("status").val() !== "accepted") {
      continue;
    }
    const tokenSnapshot = await db
      .ref(`fcmTokens/${recipientUid}`)
      .get();
    const tokens = Object.entries(tokenSnapshot.val() || {})
      .filter(([token, enabled]) =>
        typeof token === "string" &&
        token.length > 0 &&
        enabled === true
      )
      .map(([token]) => token);
    for (let i = 0; i < tokens.length; i += 500) {
      const result = await getMessaging().sendEachForMulticast({
        tokens: tokens.slice(i, i + 500),
        data: {
          type,
          senderUid,
          eventId,
          recipientUid
        },
        android: {
          priority: "high",
          ttl: 300000
        }
      });
      accepted += result.successCount;
      failed += result.failureCount;
      for (const response of result.responses) {
        if (response.success) continue;
        const code = response.error?.code;
        if (
          code === "messaging/server-unavailable" ||
          code === "messaging/internal-error" ||
          code === "messaging/unknown-error" ||
          code === "messaging/message-rate-exceeded" ||
          code === "messaging/device-message-rate-exceeded"
        ) {
          retryRequired = true;
        }
      }
    }
  }
  logger.info("SOS notification cleanup attempted", {
    type,
    accepted,
    failed
  });
  if (retryRequired) {
    throw new Error("Temporary SOS cleanup delivery failure");
  }
}
function createSosNotificationCleanupTriggers({ instance, region }) {
  const onSosAcknowledgmentCleanup = onValueCreated(
    {
      ref: "/sosAcknowledgements/{senderUid}/{eventId}",
      instance,
      region,
      retry: true
    },
    async event => {
      const { senderUid, eventId } = event.params;
      await sendSosCleanup(senderUid, eventId);
    }
  );
  const onSosTerminalCleanup = onValueUpdated(
    {
      ref: "/sosEvents/{senderUid}/{eventId}/status",
      instance,
      region,
      retry: true
    },
    async event => {
      const previous = event.data.before.val();
      const current = event.data.after.val();
      if (
        previous !== "active" ||
        !["cancelled", "canceled", "resolved"].includes(current)
      ) {
        return;
      }
      const { senderUid, eventId } = event.params;
      await sendSosCleanup(senderUid, eventId);
    }
  );
  return {
    onSosAcknowledgmentCleanup,
    onSosTerminalCleanup
  };
}
module.exports = {
  createSosNotificationCleanupTriggers
};
