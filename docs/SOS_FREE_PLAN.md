# SOS on the free plan

## What was wrong
The app created SOS events through the Cloud Function `createEmergencySos` and acknowledged them with `acknowledgeSos`. Both need the paid Blaze plan, and both refuse to run unless the project is the local emulator or the staging project (`requireAllowedEnvironment`). In the production project they return "Emergency services are not enabled in this environment". Clients cannot write `sosEvents` (rules), so a release build had no working way to create an SOS.

## What changed
- `glimpse-sos-backend/src/sos.mjs`: the same creation rules as the Cloud Function (one active event per user, 5 per 5 minutes, only accepted emergency contacts, sanitized location), unit tested.
- Worker routes `POST /sos/create` and `POST /sos/acknowledge`. Writes use conditional ETag requests so two devices cannot both win a race.
- Release builds call the Worker. Debug and staging builds still call the Cloud Functions, as before.
- Release builds hide the phone-call callback card, the emergency phone settings card and the outgoing voice call card. They depend on paid Twilio-based functions, and the WebRTC call code is itself gated to staging (`BuildConfig.IS_STAGING`), so none of it works in release.

## The safety switch
`/sos/create` answers 503 "Emergency delivery is not enabled" unless the Worker variable `SOS_LIVE_DELIVERY_ENABLED` is exactly `true`. This mirrors the original staging gate. Turn it on only after testing on two real phones:
1. `npx wrangler deploy`
2. Cloudflare dashboard > Workers > glimpse-sos-backend > Settings > Variables, add `SOS_LIVE_DELIVERY_ENABLED = true` (or `npx wrangler secret put SOS_LIVE_DELIVERY_ENABLED`).
3. Phone A adds phone B as an emergency contact, B accepts. A sends SOS. B must get a push and see A's live location, then acknowledge, then A cancels and B sees it end.

## Still true
- SOS is a best-effort push to your contacts. It is not a call to emergency services.
- No escalation by phone call and no voice call in release builds.
- Escalation reminders (the 30 second windows) are not ported. Only the first notification is sent.
- Not tested on a device. The pure logic has 5 unit tests; the HTTP and database parts have not run.
