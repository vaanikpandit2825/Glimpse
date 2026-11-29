
"use strict";
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { getDatabase } = require("firebase-admin/database");
const {
  validKey,
  requireUser,
  getAuthorizedActiveEvent
} = require("./sosSecurity");
exports.acknowledgeSos = onCall(
  { region: "us-central1" },
  async request => {
    const user = await requireUser(request);
    const recipientUid = user.uid;
    const { senderUid, eventId } = request.data || {};
    if (!validKey(senderUid) || !validKey(eventId)) {
      throw new HttpsError(
        "invalid-argument",
        "Valid senderUid and eventId are required."
      );
    }
    if (senderUid === recipientUid) {
      throw new HttpsError(
        "permission-denied",
        "You cannot acknowledge your own SOS."
      );
    }
    const event = await getAuthorizedActiveEvent(
      senderUid,
      eventId,
      recipientUid
    );
    if (!event) {
      throw new HttpsError(
        "permission-denied",
        "This emergency is unavailable or you are not an approved recipient."
      );
    }
    const db = getDatabase();
    const ackRef = db.ref(
      `sosAcknowledgements/${senderUid}/${eventId}`
    );
    const existing = (await ackRef.get()).val();
    if (existing) {
      return {
        acknowledged: true,
        acknowledgedBy: existing.acknowledgedBy || null,
        firstResponder: false
      };
    }
    await requireUser(request);
    const latestEvent = await getAuthorizedActiveEvent(
      senderUid,
      eventId,
      recipientUid
    );
    if (!latestEvent) {
      throw new HttpsError(
        "permission-denied",
        "Emergency acknowledgment is no longer available."
      );
    }
    const result = await ackRef.transaction(
      current => {
        if (current !== null) return;
        return {
          acknowledgedBy: recipientUid,
          acknowledgedAt: Date.now(),
          method: "in_app"
        };
      },
      undefined,
      false
    );
    const acknowledgment = result.committed
      ? result.snapshot.val()
      : (await ackRef.get()).val();
    if (!acknowledgment) {
      throw new HttpsError(
        "aborted",
        "Unable to confirm emergency acknowledgment."
      );
    }
    return {
      acknowledged: true,
      acknowledgedBy: acknowledgment.acknowledgedBy || null,
      firstResponder: result.committed
    };
  }
);
