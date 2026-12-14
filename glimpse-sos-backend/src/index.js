
import {
  validateAlertRequest,
  planRecipients,
  buildAlertText,
  isDuplicate,
  validateJourneyRequest,
  journeyMatchesKind,
  planJourneyRecipients,
  journeyText,
  validateSpeedRequest,
  speedText,
  isSpeedDuplicate, parseJourneyKey, sweepAction, validateMeetupRequest, meetupMatchesKind, planMeetupRecipients, meetupText } from "./alerts.mjs";
import { planCreate, isAuthorizedRecipient } from "./sos.mjs";
import { buildSignString, sha256Hex, photoUploadParams, signRateLimited } from "./photo.mjs";

const DATABASE_URL =
  "https://glimpse-e0aab-default-rtdb.asia-southeast1.firebasedatabase.app";

const PROJECT_ID = "glimpse-e0aab";

const base64url = (value) =>
  btoa(String.fromCharCode(...new Uint8Array(value)))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

const encodeText = (value) =>
  base64url(new TextEncoder().encode(value));

async function getGoogleAccessToken(serviceAccount) {
  const now = Math.floor(Date.now() / 1000);

  const unsignedToken = [
    encodeText(JSON.stringify({ alg: "RS256", typ: "JWT" })),
    encodeText({
      iss: serviceAccount.client_email,
      scope:
        "https://www.googleapis.com/auth/userinfo.email " +
        "https://www.googleapis.com/auth/firebase.database " +
        "https://www.googleapis.com/auth/firebase.messaging",
      aud: serviceAccount.token_uri,
      iat: now,
      exp: now + 3600,
    }),
  ].join(".");

  const pem = serviceAccount.private_key
    .replace(/-----BEGIN PRIVATE KEY-----/g, "")
    .replace(/-----END PRIVATE KEY-----/g, "")
    .replace(/\s/g, "");

  const binary = Uint8Array.from(atob(pem), (c) =>
    c.charCodeAt(0)
  );

  const key = await crypto.subtle.importKey(
    "pkcs8",
    binary,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"]
  );

  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    key,
    new TextEncoder().encode(unsignedToken)
  );

  const assertion = `${unsignedToken}.${base64url(signature)}`;

  const response = await fetch(serviceAccount.token_uri, {
    method: "POST",
    headers: {
      "Content-Type": "application/x-www-form-urlencoded",
    },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });

  if (!response.ok) {
    throw new Error("Google authentication failed");
  }

  const result = await response.json();

  if (!result.access_token) {
    throw new Error("Google access token missing");
  }

  return result.access_token;
}

async function verifyFirebaseIdToken(idToken, apiKey) {
  const response = await fetch(
    `https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=${encodeURIComponent(apiKey)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ idToken }),
    }
  );

  if (!response.ok) {
    throw new Error("Invalid or expired Firebase ID token");
  }

  const result = await response.json();
  const user = result.users?.[0];

  if (!user?.localId) {
    throw new Error("Firebase user could not be verified");
  }

  return user.localId;
}

async function getServiceAccount(env) {
  if (!env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    throw new Error("Firebase service account is not configured");
  }

  const account = JSON.parse(env.FIREBASE_SERVICE_ACCOUNT_JSON);

  if (
    account.project_id !== PROJECT_ID ||
    !account.client_email ||
    !account.private_key ||
    !account.token_uri
  ) {
    throw new Error("Invalid service-account configuration");
  }

  return account;
}

async function databaseRequest(path, accessToken, options = {}) {
  const response = await fetch(
    `${DATABASE_URL}/${path}.json`,
    {
      ...options,
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: "application/json",
        ...(options.headers || {}),
      },
    }
  );

  if (!response.ok) {
    await response.body?.cancel();
    throw new Error(`Realtime Database request failed (${response.status})`);
  }

  return response;
}

async function readDatabase(path, accessToken) {
  const response = await databaseRequest(path, accessToken);
  return response.json();
}

async function claimNotification(senderUid, eventId, accessToken) {
  // Claim at a separate path so the SOS event itself is not overwritten.
  // ETag + If-Match makes the initial claim conditional and atomic.
  const path =
    `sosNotificationClaims/${encodeURIComponent(senderUid)}/` +
    `${encodeURIComponent(eventId)}`;

  const current = await databaseRequest(path, accessToken, {
    headers: { "X-Firebase-ETag": "true" },
  });

  const existingClaim = await current.json();
  const etag = current.headers.get("ETag");

  if (existingClaim !== null || !etag) {
    return false;
  }

  const claimResponse = await fetch(`${DATABASE_URL}/${path}.json`, {
    method: "PUT",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
      "If-Match": etag,
    },
    body: JSON.stringify({
      status: "sending",
      createdAt: Date.now(),
    }),
  });

  if (claimResponse.status === 412) {
    await claimResponse.body?.cancel();
    return false;
  }

  if (!claimResponse.ok) {
    await claimResponse.body?.cancel();
    throw new Error("Could not claim SOS notification");
  }

  await claimResponse.body?.cancel();
  return true;
}

async function updateClaim(senderUid, eventId, accessToken, result) {
  const path =
    `sosNotificationClaims/${encodeURIComponent(senderUid)}/` +
    `${encodeURIComponent(eventId)}`;

  const response = await databaseRequest(path, accessToken, {
    method: "PUT",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      ...result,
      updatedAt: Date.now(),
    }),
  });

  await response.body?.cancel();
}

async function sendFcmMessage(token, senderUid, eventId, accessToken) {
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          notification: {
            title: "GLIMPSE SOS alert",
            body: "A connected contact has sent an SOS alert.",
          },
          data: {
            type: "sos",
            senderUid,
            eventId,
          },
          android: {
            priority: "high",
            notification: {
              channel_id: "glimpse_sos_alerts",
              sound: "default",
            },
          },
        },
      }),
    }
  );

  if (!response.ok) {
    // Do not log registration tokens or raw FCM response bodies.
    await response.body?.cancel();
    return false;
  }

  await response.body?.cancel();
  return true;
}

async function notifySos(senderUid, eventId, accessToken) {
  const eventPath =
    `sosEvents/${encodeURIComponent(senderUid)}/` +
    `${encodeURIComponent(eventId)}`;

  const event = await readDatabase(eventPath, accessToken);

  if (!event || event.userUid !== senderUid) {
    return {
      status: 404,
      body: { error: "SOS event not found for this sender" },
    };
  }

  if (event.status !== "active") {
    return {
      status: 409,
      body: { error: "SOS event is not active" },
    };
  }

  const recipients = event.recipientUids || {};

  const connections = await readDatabase(
    `connections/${encodeURIComponent(senderUid)}`,
    accessToken
  );

  const eligibleUids = Object.keys(recipients).filter(
    (uid) =>
      recipients[uid] === true &&
      connections?.[uid]?.status === "connected" &&
      uid !== senderUid
  );

  if (eligibleUids.length === 0) {
    return {
      status: 200,
      body: {
        notificationStatus: "no_eligible_recipients",
        attempted: 0,
        sent: 0,
        failed: 0,
      },
    };
  }

  const claimed = await claimNotification(
    senderUid,
    eventId,
    accessToken
  );

  if (!claimed) {
    return {
      status: 409,
      body: { error: "Notifications already claimed for this SOS event" },
    };
  }

  let attempted = 0;
  let sent = 0;
  let failed = 0;

  try {
    for (const uid of eligibleUids) {
      const tokens = await readDatabase(
        `fcmTokens/${encodeURIComponent(uid)}`,
        accessToken
      );

      // Current Android repository stores each token as a child key
      // with value true. Also accept string values for compatibility.
      const deviceTokens = tokens && typeof tokens === "object"
        ? Object.entries(tokens)
            .filter(([key, value]) =>
              typeof key === "string" &&
              key.length > 20 &&
              (value === true || typeof value === "string")
            )
            .map(([key, value]) =>
              typeof value === "string" ? value : key
            )
        : [];

      for (const token of new Set(deviceTokens)) {
        attempted++;

        try {
          const deliveredToFcm = await sendFcmMessage(
            token,
            senderUid,
            eventId,
            accessToken
          );

          if (deliveredToFcm) {
            sent++;
          } else {
            failed++;
          }
        } catch {
          failed++;
        }
      }
    }

    const notificationStatus =
      failed === 0 && sent > 0
        ? "sent"
        : sent > 0
          ? "partially_sent"
          : "failed";

    await updateClaim(senderUid, eventId, accessToken, {
      status: notificationStatus,
      attempted,
      sent,
      failed,
    });

    return {
      status: 200,
      body: {
        notificationStatus,
        attempted,
        sent,
        failed,
      },
    };
  } catch (error) {
    // Keep the claim to avoid accidental duplicate alerts.
    // A stuck claim requires deliberate recovery before retrying.
    try {
      await updateClaim(senderUid, eventId, accessToken, {
        status: "failed",
        attempted,
        sent,
        failed,
      });
    } catch {
      // Preserve the original failure.
    }

    throw error;
  }
}

async function sendAlertFcm(token, senderUid, alert, text, accessToken) {
  const response = await fetch(
    `https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${accessToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        message: {
          token,
          // Data-only: the app shows it, so the user's quiet hours apply even in the background.
          data: {
            type: "PLACE_ALERT",
            senderUid,
            placeId: alert.placeId,
            event: alert.event,
            title: text.title,
            body: text.body,
            urgent: text.title === "GLIMPSE safety check" ? "1" : "0",
          },
          android: { priority: "high" },
        },
      }),
    }
  );
  await response.body?.cancel();
  return response.ok;
}

async function notifyPlaceAlert(senderUid, alert, accessToken) {
  const now = Date.now();
  const [connections, blocks, privacy, profile] = await Promise.all([
    readDatabase(`connections/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`blocks/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`privacy/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`profiles/${encodeURIComponent(senderUid)}`, accessToken),
  ]);

  const recipients = planRecipients({ senderUid, connections, blocks, privacy, now });
  if (recipients.length === 0) {
    return { status: 200, body: { status: "no_eligible_recipients", sent: 0 } };
  }

  // Same place+event within two minutes is treated as a duplicate (GPS wobble, retries).
  const claimPath = `alertClaims/${encodeURIComponent(senderUid)}/${alert.placeId}_${alert.event}`;
  const last = await readDatabase(claimPath, accessToken);
  if (isDuplicate(last, now)) {
    return { status: 200, body: { status: "duplicate", sent: 0 } };
  }
  await databaseRequest(claimPath, accessToken, {
    method: "PUT",
    body: JSON.stringify(now),
  });

  const text = buildAlertText({
    senderName: profile?.name,
    placeName: alert.placeName,
    event: alert.event,
  });

  let sent = 0;
  let failed = 0;
  for (const uid of recipients) {
    const tokens = await readDatabase(`fcmTokens/${encodeURIComponent(uid)}`, accessToken);
    const list = tokens && typeof tokens === "object"
      ? Object.keys(tokens).filter((k) => k.length > 20 && tokens[k] === true)
      : [];
    for (const token of new Set(list)) {
      try {
        (await sendAlertFcm(token, senderUid, alert, text, accessToken)) ? sent++ : failed++;
      } catch {
        failed++;
      }
    }
  }
  return { status: 200, body: { status: failed === 0 ? "sent" : "partially_sent", sent, failed } };
}

async function notifyJourney(senderUid, req, accessToken) {
  const journey = await readDatabase(
    `journeys/${encodeURIComponent(senderUid)}/${req.journeyId}`,
    accessToken
  );
  if (!journeyMatchesKind(journey, senderUid, req.kind)) {
    return { status: 409, body: { error: "Journey state does not match" } };
  }

  // Each kind is sent once per journey.
  const claimPath = `journeyClaims/${encodeURIComponent(senderUid)}/${req.journeyId}_${req.kind}`;
  const existing = await readDatabase(claimPath, accessToken);
  if (existing) return { status: 200, body: { status: "duplicate", sent: 0 } };

  const [connections, blocks, profile] = await Promise.all([
    readDatabase(`connections/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`blocks/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`profiles/${encodeURIComponent(senderUid)}`, accessToken),
  ]);
  const recipients = planJourneyRecipients({
    senderUid, contacts: journey.contacts, connections, blocks,
  });
  if (recipients.length === 0) {
    return { status: 200, body: { status: "no_eligible_recipients", sent: 0 } };
  }

  await databaseRequest(claimPath, accessToken, { method: "PUT", body: JSON.stringify(Date.now()) });

  const text = journeyText({
    senderName: profile?.name,
    destinationName: journey.destinationName,
    kind: req.kind,
  });
  let sent = 0;
  let failed = 0;
  for (const uid of recipients) {
    const tokens = await readDatabase(`fcmTokens/${encodeURIComponent(uid)}`, accessToken);
    const list = tokens && typeof tokens === "object"
      ? Object.keys(tokens).filter((k) => k.length > 20 && tokens[k] === true)
      : [];
    for (const token of new Set(list)) {
      try {
        (await sendAlertFcm(token, senderUid,
          { placeId: req.journeyId, event: req.kind }, text, accessToken)) ? sent++ : failed++;
      } catch { failed++; }
    }
  }
  return { status: 200, body: { status: failed === 0 ? "sent" : "partially_sent", sent, failed } };
}

async function notifyMeetup(senderUid, req, accessToken) {
  const meetup = await readDatabase(
    `meetups/${encodeURIComponent(req.meetupId)}`,
    accessToken
  );
  if (!meetupMatchesKind(meetup, senderUid, req.kind)) {
    return { status: 409, body: { error: "Meet-up state does not match" } };
  }
  const claimPath = `meetupClaims/${encodeURIComponent(req.meetupId)}_${req.kind}`;
  const existing = await readDatabase(claimPath, accessToken);
  if (existing) return { status: 200, body: { status: "duplicate", sent: 0 } };

  const [connections, blocks, profile] = await Promise.all([
    readDatabase(`connections/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`blocks/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`profiles/${encodeURIComponent(senderUid)}`, accessToken),
  ]);
  const recipients = planMeetupRecipients({
    senderUid, participants: meetup.participants, connections, blocks,
  });
  if (recipients.length === 0) {
    return { status: 200, body: { status: "no_eligible_recipients", sent: 0 } };
  }
  await databaseRequest(claimPath, accessToken, { method: "PUT", body: JSON.stringify(Date.now()) });

  const text = meetupText({ senderName: profile?.name, title: meetup.title, kind: req.kind });
  let sent = 0;
  let failed = 0;
  for (const uid of recipients) {
    const tokens = await readDatabase(`fcmTokens/${encodeURIComponent(uid)}`, accessToken);
    const list = tokens && typeof tokens === "object"
      ? Object.keys(tokens).filter((k) => k.length > 20 && tokens[k] === true)
      : [];
    for (const token of new Set(list)) {
      try {
        (await sendAlertFcm(token, senderUid,
          { placeId: req.meetupId, event: req.kind }, text, accessToken)) ? sent++ : failed++;
      } catch { failed++; }
    }
  }
  return { status: 200, body: { status: failed === 0 ? "sent" : "partially_sent", sent, failed } };
}

async function notifySpeed(senderUid, req, accessToken) {
  const now = Date.now();
  const [connections, blocks, privacy, profile] = await Promise.all([
    readDatabase(`connections/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`blocks/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`privacy/${encodeURIComponent(senderUid)}`, accessToken),
    readDatabase(`profiles/${encodeURIComponent(senderUid)}`, accessToken),
  ]);
  const recipients = planRecipients({ senderUid, connections, blocks, privacy, now });
  if (recipients.length === 0) {
    return { status: 200, body: { status: "no_eligible_recipients", sent: 0 } };
  }
  const claimPath = `speedClaims/${encodeURIComponent(senderUid)}`;
  const last = await readDatabase(claimPath, accessToken);
  if (isSpeedDuplicate(last, now)) {
    return { status: 200, body: { status: "duplicate", sent: 0 } };
  }
  await databaseRequest(claimPath, accessToken, { method: "PUT", body: JSON.stringify(now) });

  const text = speedText({ senderName: profile?.name, ...req });
  let sent = 0;
  let failed = 0;
  for (const uid of recipients) {
    const tokens = await readDatabase(`fcmTokens/${encodeURIComponent(uid)}`, accessToken);
    const list = tokens && typeof tokens === "object"
      ? Object.keys(tokens).filter((k) => k.length > 20 && tokens[k] === true)
      : [];
    for (const token of new Set(list)) {
      try {
        (await sendAlertFcm(token, senderUid, { placeId: "speed", event: "speeding" }, text, accessToken)) ? sent++ : failed++;
      } catch { failed++; }
    }
  }
  return { status: 200, body: { status: failed === 0 ? "sent" : "partially_sent", sent, failed } };
}

/**
 * Runs every minute (free Cron Trigger). Finds journeys whose deadline has passed, marks them
 * overdue and tells the contacts the traveller chose, even if the traveller's phone is dead.
 */
async function sweepOverdueJourneys(env) {
  const serviceAccount = await getServiceAccount(env);
  const accessToken = await getGoogleAccessToken(serviceAccount);
  const now = Date.now();
  const response = await fetch(
    `${DATABASE_URL}/activeJourneys.json?orderBy=%22%24value%22&endAt=${now}&limitToFirst=50`,
    { headers: { Authorization: `Bearer ${accessToken}`, Accept: "application/json" } }
  );
  if (!response.ok) {
    await response.body?.cancel();
    throw new Error(`Sweep query failed (${response.status})`);
  }
  const due = (await response.json()) || {};
  for (const key of Object.keys(due)) {
    const parsed = parseJourneyKey(key);
    try {
      if (!parsed) {
        await databaseRequest(`activeJourneys/${encodeURIComponent(key)}`, accessToken, { method: "DELETE" });
        continue;
      }
      const path = `journeys/${encodeURIComponent(parsed.uid)}/${encodeURIComponent(parsed.journeyId)}`;
      const journey = await readDatabase(path, accessToken);
      const action = sweepAction(journey, now);
      if (action === "mark_overdue_and_notify") {
        await databaseRequest(path, accessToken, {
          method: "PATCH",
          body: JSON.stringify({ status: "overdue", updatedAt: now }),
        });
      }
      if (action === "mark_overdue_and_notify" || action === "notify") {
        await notifyJourney(parsed.uid, { journeyId: parsed.journeyId, kind: "overdue" }, accessToken);
      }
      if (action !== "keep") {
        await databaseRequest(`activeJourneys/${encodeURIComponent(key)}`, accessToken, { method: "DELETE" });
      }
    } catch (error) {
      console.error("Sweep item failed:", error instanceof Error ? error.message : "Unknown error");
    }
  }
}

/** Shared wrapper for the new authenticated JSON routes. */
async function handleAuthed(request, env, label, handler) {
  if (request.method !== "POST") {
    return Response.json({ error: "Method not allowed" }, { status: 405 });
  }
  const match = (request.headers.get("Authorization") || "").match(/^Bearer (.+)$/);
  if (!match || !env.FIREBASE_WEB_API_KEY) {
    return Response.json({ error: "Unauthorized" }, { status: 401 });
  }
  let body;
  try {
    body = await request.json();
  } catch {
    return Response.json({ error: "Invalid JSON body" }, { status: 400 });
  }
  try {
    const uid = await verifyFirebaseIdToken(match[1], env.FIREBASE_WEB_API_KEY);
    const serviceAccount = await getServiceAccount(env);
    const accessToken = await getGoogleAccessToken(serviceAccount);
    const result = await handler(uid, body || {}, accessToken);
    return Response.json(result.body, { status: result.status });
  } catch (error) {
    console.error(`${label} failed:`, error instanceof Error ? error.message : "Unknown error");
    return Response.json({ error: `${label} failed` }, { status: 502 });
  }
}

const isConflict = (error) => error instanceof Error && error.message.includes("(412)");

/**
 * Creates an SOS event. Off unless the Worker variable SOS_LIVE_DELIVERY_ENABLED is "true", so
 * live emergency delivery stays disabled until it has been tested on real devices.
 */
async function createSos(env, uid, body, accessToken) {
  if (env.SOS_LIVE_DELIVERY_ENABLED !== "true") {
    return { status: 503, body: { error: "Emergency delivery is not enabled." } };
  }
  for (let attempt = 0; attempt < 3; attempt++) {
    const eventsResponse = await databaseRequest(
      `sosEvents/${encodeURIComponent(uid)}`, accessToken, { headers: { "X-Firebase-ETag": "true" } }
    );
    const events = await eventsResponse.json();
    const etag = eventsResponse.headers.get("ETag");
    const [contacts, location] = await Promise.all([
      readDatabase(`emergencyContacts/${encodeURIComponent(uid)}`, accessToken),
      readDatabase(`locations/${encodeURIComponent(uid)}`, accessToken).catch(() => null),
    ]);
    const plan = planCreate({ events, requestId: body.requestId, uid, contacts, location, now: Date.now() });
    if (plan.kind === "error") {
      return { status: plan.status, body: { error: plan.error, retryAfterSeconds: plan.retryAfterSeconds } };
    }
    if (plan.kind === "reuse") {
      return { status: 200, body: { success: true, reused: true, eventId: plan.eventId } };
    }
    if (!etag) return { status: 502, body: { error: "Unable to confirm emergency creation." } };
    try {
      // Conditional write: fails if the user's events changed since we read them.
      await databaseRequest(`sosEvents/${encodeURIComponent(uid)}`, accessToken, {
        method: "PUT",
        headers: { "If-Match": etag, "Content-Type": "application/json" },
        body: JSON.stringify(plan.events),
      });
      return { status: 200, body: { success: true, reused: false, eventId: plan.eventId } };
    } catch (error) {
      if (!isConflict(error)) throw error;
    }
  }
  return { status: 409, body: { error: "Unable to confirm emergency creation. Please try again." } };
}

/** First accepted contact to acknowledge wins; later ones see who did. */
async function acknowledgeSos(uid, body, accessToken) {
  const { senderUid, eventId } = body;
  const [event, contact] = await Promise.all([
    readDatabase(`sosEvents/${encodeURIComponent(senderUid)}/${encodeURIComponent(eventId)}`, accessToken),
    readDatabase(`emergencyContacts/${encodeURIComponent(senderUid)}/${encodeURIComponent(uid)}`, accessToken),
  ]);
  if (!isAuthorizedRecipient({ event, contact, senderUid, eventId, recipientUid: uid })) {
    return { status: 403, body: { error: "This emergency is unavailable or you are not an approved recipient." } };
  }
  const path = `sosAcknowledgements/${encodeURIComponent(senderUid)}/${encodeURIComponent(eventId)}`;
  for (let attempt = 0; attempt < 3; attempt++) {
    const current = await databaseRequest(path, accessToken, { headers: { "X-Firebase-ETag": "true" } });
    const existing = await current.json();
    if (existing) {
      return { status: 200, body: { acknowledged: true, acknowledgedBy: existing.acknowledgedBy || null, firstResponder: false } };
    }
    const etag = current.headers.get("ETag");
    if (!etag) break;
    try {
      await databaseRequest(path, accessToken, {
        method: "PUT",
        headers: { "If-Match": etag, "Content-Type": "application/json" },
        body: JSON.stringify({ acknowledgedBy: uid, acknowledgedAt: Date.now(), method: "in_app" }),
      });
      return { status: 200, body: { acknowledged: true, acknowledgedBy: uid, firstResponder: true } };
    } catch (error) {
      if (!isConflict(error)) throw error;
    }
  }
  return { status: 409, body: { error: "Unable to confirm emergency acknowledgment." } };
}

/** Returns a signature for uploading the caller's profile photo to Cloudinary. */
async function signPhoto(env, uid, _body, accessToken) {
  if (!env.CLOUDINARY_API_KEY || !env.CLOUDINARY_API_SECRET) {
    return { status: 503, body: { error: "Photo upload is not configured." } };
  }
  const now = Date.now();
  const claimPath = `photoSignClaims/${encodeURIComponent(uid)}`;
  if (signRateLimited(Number(await readDatabase(claimPath, accessToken)), now)) {
    return { status: 429, body: { error: "Please wait a moment before uploading again." } };
  }
  await databaseRequest(claimPath, accessToken, { method: "PUT", body: JSON.stringify(now) });
  const params = photoUploadParams(uid, now);
  const signature = await sha256Hex(buildSignString(params, env.CLOUDINARY_API_SECRET));
  return {
    status: 200,
    body: { apiKey: env.CLOUDINARY_API_KEY, signature, signatureAlgorithm: "sha256", params },
  };
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(sweepOverdueJourneys(env));
  },

  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === "/health" && request.method === "GET") {
      return Response.json({
        status: "ok",
        service: "glimpse-sos-backend",
      });
    }

    if (url.pathname === "/sos/notify") {
      if (request.method !== "POST") {
        return Response.json(
          { error: "Method not allowed" },
          { status: 405 }
        );
      }

      const authorization = request.headers.get("Authorization") || "";
      const match = authorization.match(/^Bearer (.+)$/);

      if (!match || !env.FIREBASE_WEB_API_KEY) {
        return Response.json({ error: "Unauthorized" }, { status: 401 });
      }

      let body;

      try {
        body = await request.json();
      } catch {
        return Response.json({ error: "Invalid JSON body" }, { status: 400 });
      }

      const eventId = body?.eventId;

      if (
        typeof eventId !== "string" ||
        !/^[A-Za-z0-9_-]{1,128}$/.test(eventId)
      ) {
        return Response.json({ error: "Invalid event ID" }, { status: 400 });
      }

      try {
        const senderUid = await verifyFirebaseIdToken(
          match[1],
          env.FIREBASE_WEB_API_KEY
        );

        const serviceAccount = await getServiceAccount(env);
        const accessToken = await getGoogleAccessToken(serviceAccount);

        const result = await notifySos(
          senderUid,
          eventId,
          accessToken
        );

        return Response.json(result.body, { status: result.status });
      } catch (error) {
        console.error(
          "SOS notification request failed:",
          error instanceof Error ? error.message : "Unknown error"
        );

        return Response.json(
          { error: "SOS notification processing failed" },
          { status: 502 }
        );
      }
    }

    if (url.pathname === "/alerts/notify") {
      if (request.method !== "POST") {
        return Response.json({ error: "Method not allowed" }, { status: 405 });
      }
      const authorization = request.headers.get("Authorization") || "";
      const match = authorization.match(/^Bearer (.+)$/);
      if (!match || !env.FIREBASE_WEB_API_KEY) {
        return Response.json({ error: "Unauthorized" }, { status: 401 });
      }
      let body;
      try {
        body = await request.json();
      } catch {
        return Response.json({ error: "Invalid JSON body" }, { status: 400 });
      }
      const parsed = validateAlertRequest(body);
      if (!parsed.ok) {
        return Response.json({ error: parsed.error }, { status: 400 });
      }
      try {
        const senderUid = await verifyFirebaseIdToken(match[1], env.FIREBASE_WEB_API_KEY);
        const serviceAccount = await getServiceAccount(env);
        const accessToken = await getGoogleAccessToken(serviceAccount);
        const result = await notifyPlaceAlert(senderUid, parsed.value, accessToken);
        return Response.json(result.body, { status: result.status });
      } catch (error) {
        console.error(
          "Place alert request failed:",
          error instanceof Error ? error.message : "Unknown error"
        );
        return Response.json({ error: "Alert processing failed" }, { status: 502 });
      }
    }

    if (url.pathname === "/journey/notify") {
      if (request.method !== "POST") {
        return Response.json({ error: "Method not allowed" }, { status: 405 });
      }
      const authorization = request.headers.get("Authorization") || "";
      const match = authorization.match(/^Bearer (.+)$/);
      if (!match || !env.FIREBASE_WEB_API_KEY) {
        return Response.json({ error: "Unauthorized" }, { status: 401 });
      }
      let body;
      try {
        body = await request.json();
      } catch {
        return Response.json({ error: "Invalid JSON body" }, { status: 400 });
      }
      const parsed = validateJourneyRequest(body);
      if (!parsed.ok) {
        return Response.json({ error: parsed.error }, { status: 400 });
      }
      try {
        const senderUid = await verifyFirebaseIdToken(match[1], env.FIREBASE_WEB_API_KEY);
        const serviceAccount = await getServiceAccount(env);
        const accessToken = await getGoogleAccessToken(serviceAccount);
        const result = await notifyJourney(senderUid, parsed.value, accessToken);
        return Response.json(result.body, { status: result.status });
      } catch (error) {
        console.error(
          "Journey request failed:",
          error instanceof Error ? error.message : "Unknown error"
        );
        return Response.json({ error: "Journey processing failed" }, { status: 502 });
      }
    }

    if (url.pathname === "/alerts/speed") {
      if (request.method !== "POST") {
        return Response.json({ error: "Method not allowed" }, { status: 405 });
      }
      const authorization = request.headers.get("Authorization") || "";
      const match = authorization.match(/^Bearer (.+)$/);
      if (!match || !env.FIREBASE_WEB_API_KEY) {
        return Response.json({ error: "Unauthorized" }, { status: 401 });
      }
      let body;
      try {
        body = await request.json();
      } catch {
        return Response.json({ error: "Invalid JSON body" }, { status: 400 });
      }
      const parsed = validateSpeedRequest(body);
      if (!parsed.ok) {
        return Response.json({ error: parsed.error }, { status: 400 });
      }
      try {
        const senderUid = await verifyFirebaseIdToken(match[1], env.FIREBASE_WEB_API_KEY);
        const serviceAccount = await getServiceAccount(env);
        const accessToken = await getGoogleAccessToken(serviceAccount);
        const result = await notifySpeed(senderUid, parsed.value, accessToken);
        return Response.json(result.body, { status: result.status });
      } catch (error) {
        console.error(
          "Speed alert request failed:",
          error instanceof Error ? error.message : "Unknown error"
        );
        return Response.json({ error: "Speed alert processing failed" }, { status: 502 });
      }
    }

    if (url.pathname === "/meetup/notify") {
      if (request.method !== "POST") {
        return Response.json({ error: "Method not allowed" }, { status: 405 });
      }
      const authorization = request.headers.get("Authorization") || "";
      const match = authorization.match(/^Bearer (.+)$/);
      if (!match || !env.FIREBASE_WEB_API_KEY) {
        return Response.json({ error: "Unauthorized" }, { status: 401 });
      }
      let body;
      try {
        body = await request.json();
      } catch {
        return Response.json({ error: "Invalid JSON body" }, { status: 400 });
      }
      const parsed = validateMeetupRequest(body);
      if (!parsed.ok) {
        return Response.json({ error: parsed.error }, { status: 400 });
      }
      try {
        const senderUid = await verifyFirebaseIdToken(match[1], env.FIREBASE_WEB_API_KEY);
        const serviceAccount = await getServiceAccount(env);
        const accessToken = await getGoogleAccessToken(serviceAccount);
        const result = await notifyMeetup(senderUid, parsed.value, accessToken);
        return Response.json(result.body, { status: result.status });
      } catch (error) {
        console.error(
          "Meet-up request failed:",
          error instanceof Error ? error.message : "Unknown error"
        );
        return Response.json({ error: "Meet-up processing failed" }, { status: 502 });
      }
    }

    if (url.pathname === "/sos/create") {
      return handleAuthed(request, env, "SOS creation", (uid, body, token) => createSos(env, uid, body, token));
    }

    if (url.pathname === "/sos/acknowledge") {
      return handleAuthed(request, env, "SOS acknowledgment", acknowledgeSos);
    }

    if (url.pathname === "/photo/sign") {
      return handleAuthed(request, env, "Photo signing", (uid, body, token) => signPhoto(env, uid, body, token));
    }

    // The public Firebase Admin diagnostic endpoint has been removed.
    return Response.json({ error: "Not found" }, { status: 404 });
  },
};
