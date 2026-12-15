# GLIMPSE feature matrix (honest status)

Labels: Missing (no code found) / Partial (code exists, gaps) / Unverified (code exists, never run by me) / Rules-only (backend rule exists, no client).
Verified in CI (GitHub Actions): debug+release compile, unit tests (template only), lint run, and 9 RTDB rules test files in the emulator. Nothing is Device-tested or Production-verified.

| # | Feature | Status | Evidence / gap |
|---|---|---|---|
| 1 | Signup + email verification | Compiles (CI) | Verification email sent at signup; status/resend in Profile. Not enforced as a login gate; not device-tested. SMS OTP intentionally not used (paid) |
| 2 | Login / forgot password / logout / delete account | Compiles (CI) | Forgot password was a dead button; now sends reset email. Logout (removes FCM token) and password-confirmed account deletion added. Deletion now also removes groups and meet-ups you created and your finished SOS history (best effort; an ACTIVE SOS event is kept). Still left behind: groups you only joined, emergency-contact records, your reserved glimpseId (needs a server-side job). glimpseId is kept reserved. Not device-tested |
| 3 | Profile + photo | Unverified | EditProfileScreen, Cloudinary unsigned upload |
| 4 | Unique GLIMPSE ID | Unverified | `glimpseIds` rule enforces uniqueness |
| 5 | Add/find people | Unverified | AddPersonScreen, ID search |
| 6 | Connection requests | Unverified | Rules + 8 rules tests; cancel/remove had no rule (fixed in database.rules.json, emulator-tested) |
| 7 | Per-person sharing permissions | Partial | Set at request time only; no edit path in client or (previously) rules |
| 8 | Groups | Unverified | Rules tests exist; roles limited to creator/member |
| 9 | Live location map | Partial | `getSharedLocation()` is an empty stub |
| 10 | Profile-photo markers | Unverified | GlimpseUserMarker |
| 11 | Distance | Unverified | |
| 12 | ETA | Missing | No routing code found |
| 13 | Location history | Partial | Permission flag exists; no timeline implementation found |
| 14 | Saved places | Unverified | SavedPlace*, rules for `SavedPlaces` |
| 15-18 | Radius / reached / arrived-left alerts | Compiles (CI) + unit tested + Worker unit tested + rules tested | Opt-in toggle in Privacy controls. Saved-place geofences -> history (Profile > Place alert history) and push to connections via free Worker route /alerts/notify (recipients: connected + sharing location + not blocked + sender not invisible; 2-min duplicate window). Worker NOT redeployed and push NOT tested end to end. Custom-alert type (non-place) not built. Needs the foreground service running (app must have been opened) |
| 19-20 | Safe Journey / Safe Arrival | Compiles (CI) + unit tested (ArrivalDetector) + Worker unit tested + rules emulator-tested | Pick saved place, 15-90 min deadline, up to 10 contacts; arrival auto-detected (2 accurate fixes in radius) or manual; overdue reported once; cancel; history; survives process death. Contacts notified via free Worker /journey/notify (server re-checks stored status; once per kind). Overdue is now also checked on the server every minute (free Cloudflare Cron Trigger, needs Worker redeploy), so a dead phone still triggers the overdue notice; arrival is still only detected from location fixes. destination must be a saved place (no free-text search); no route line; Worker not redeployed, push not tested end to end |
| 21 | Speed alerts | Compiles (CI) + unit tested + rules emulator-tested | Settings (off by default, 60/80/100/120 km/h), local notification, paginated history, opt-in push to connections via Worker (respects Invisible Mode and blocks, 5-min dedupe). Detection ignores inaccurate/implausible GPS. Not device-tested; only evaluated while the app or the opt-in foreground service runs |
| 22-23 | Today's Trip / trip stats | Compiles (CI) + unit tested + rules emulator-tested | Start/stop, live distance/duration/avg/top speed, saved history (My trips in Profile), delete, survives process death. GPS-jump/accuracy/jitter filtering unit tested (9 tests). Not device-tested; trip route/map not drawn |
| 24 | SOS | Create/acknowledge ported to the free Worker (logic unit tested), off until SOS_LIVE_DELIVERY_ENABLED=true; not device-tested | See docs/SOS_FREE_PLAN.md. Release builds: push notify + live location + acknowledge only. Phone-call and WebRTC voice SOS are gated to staging builds and hidden in release. No escalation reminders |
| 25 | Battery-aware sharing | Partial | AdaptiveLocationEngine; opt-in background sharing service (foreground, no background-location permission) compiles; not device-tested |
| 26 | Temporary sharing | Compiles (CI) + rules emulator-tested | Auto-stop 1/4/8/24h in Privacy controls; client stops writing and server denies reads after expiry. Not device-tested |
| 27 | Invisible Mode | Compiles (CI) + rules emulator-tested | Toggle in Privacy controls; all location writes pass SharingGate (default deny until settings load); last position deleted; server blocks reads. Not device-tested. Sharing only happens while Home screen is open (no background sharing service yet) |
| 28 | Notification/alarm system | Partial | FCM service; channels/quiet hours unverified |
| 29-32 | Activity, place, speed, safe-arrival history | Missing/Partial | |
| 33 | Meet-up points | Implemented, awaiting CI | Create from a saved place with up to 10 connections, going/can't-go replies, creator cancel, push via Worker, straight-line distance from last known position. Not device-tested; no live map pin, no ETA, no custom point yet |
| 34 | Privacy + Firebase security | Partial | See SECURITY_REPORT.md |
| 35 | Cloudinary images | Partial | Unsigned preset; limits depend on dashboard config |
| 36 | Offline/error/recovery | Partial | SosTrackingRecovery exists; rest unverified |
| 37 | UI/UX | Unverified | 35 screens; not visually reviewed |
| 38 | Play readiness | Missing | No signing, minify off, example applicationId, no policy |

Block users: Compiles (CI) + rules emulator-tested; block/unblock list in Privacy controls. Report user: Report button next to Block in Privacy controls writes a private report (rules emulator-tested: write-only for the reporter). Nothing reads reports yet, so there is no moderation workflow.
Dead buttons removed/wired: Forgot password, Profile Privacy row, Manage sharing, Profile menu (removed).

Crashlytics (collection off in debug) and App Check (Play Integrity, enforcement NOT enabled) added; release signing reads keystore.properties (never committed). Minify stays OFF until a device-tested release build exists.

## Backend cost finding (important)
SOS in the app calls Firebase Cloud Functions (us-central1) via GlimpseFunctions (SOSRepository, SosAcknowledgmentRepository, SosCallbackRepository, EmergencyCallConsent). Cloud Functions need the Blaze plan (billing account). The free Cloudflare Worker currently exposes only /sos/notify, /alerts/notify and /health. If SOS acknowledge/callback/call escalation depend on the Cloud Functions, they cannot run on the free plan. Either confirm which functions are actually deployed, or port those operations to the Worker (+ Durable Object alarms for the 30 s escalation windows).

## Deploy steps that are yours
1. Worker: cd glimpse-sos-backend && npx wrangler deploy (adds /alerts/notify).
2. Rules: deploy database.rules.json (firebase deploy --only database) to staging first.

On-device timeline: Compiles (CI) + unit tested (TimelineBuilder: stays, saved-place naming, short stops and bad fixes ignored). Opt-in, off by default, 7 days, stored only on the phone (never uploaded, excluded from backup), erased on turn-off/logout/account deletion. Records only while the app is open or a location feature is running. Not device-tested. This replaces a server-side location history: nothing is stored on Firebase.
Quiet hours: Compiles (CI) + unit tested (QuietHours incl. past-midnight windows). Connection alerts arrive silently inside the window; SOS and the Safe Journey overdue check still make sound. Worker alert pushes are now data-only so the rule applies in the background too; this needs the Worker redeployed. Not device-tested.

Offline banner: Compiles (CI). Follows the real database connection (.info/connected), shows after 4 s offline: "No connection. Location sharing and alerts are paused." I deliberately did NOT enable Realtime Database disk persistence: queued location writes could replay hours late (after Invisible Mode or a journey ended) and it would cache other people's locations on the phone. Failed writes are not retried automatically; the individual screens show an error toast. Not device-tested.

Activity feed: Compiles (CI) + unit tested (merge/ordering/text). Profile > Activity shows your own latest 20 place alerts, speed alerts, journeys and meet-ups in one newest-first list, and says when a source could not load. It does not include alerts about OTHER people (those only arrive as push notifications and are not stored). Not device-tested.
