# GLIMPSE - Play Store listing draft

Status: DRAFT text only. No screenshots, feature graphic or video exist; they must be captured from a real device build.

## Blocking issue found: application ID
`applicationId = "com.example.glimpse"`. Google Play does not accept the `com.example` prefix. The ID must be changed before the first upload and cannot be changed afterwards. Changing it also means registering the new ID as a new Android app in Firebase and replacing `google-services.json` (plus new SHA fingerprints for App Check / Play Integrity). Choose the final ID first, then do the Firebase registration.

## Store text
- App name (30): GLIMPSE - Safety & Location
- Short description (80): Share your location with people you trust, get arrival alerts and send SOS.
- Category: Tools or Lifestyle (not Maps & Navigation: no routing).
- Full description (draft, deliberately avoids guarantees):
  GLIMPSE lets you share where you are with the people you choose, and only for as long as you want.
  - Approve each connection and choose what each person can see.
  - Invisible Mode and auto-stop timers: hide your location instantly or share for 1, 4, 8 or 24 hours.
  - Safe Journey: pick a destination and the people to tell. They are notified when you arrive, or if you have not arrived by your deadline.
  - Place alerts and speed alerts you turn on yourself.
  - Meet-ups: invite connections to a saved place.
  - Trips and an on-device timeline that never leaves your phone.
  - SOS: alert your chosen emergency contacts with your live location. SOS notifies your contacts. It does not contact police or emergency services, and delivery depends on network and device conditions. Always call your local emergency number first in a real emergency.
  Quiet hours, blocking and reporting are built in.

## Declarations you must complete in Play Console
- Foreground service type "location": needs a declaration and a short video showing the user-visible feature (background sharing / trip / alerts with the persistent notification).
- Background location is NOT requested by the app (only while-in-use plus a foreground service). Do not declare it.
- RECORD_AUDIO: used only for peer-to-peer SOS voice calls. State this in the permission declaration.
- Account deletion: Play requires an in-app path (exists: Profile > Delete account) AND a public web URL where a user can request deletion. That URL does not exist yet.
- Content rating questionnaire: user-to-user location sharing counts as user-generated/location interaction. Answer honestly.
- Target audience: choose 18+ unless a lawyer advises otherwise; the app shares precise location between users.
- Data safety form: see docs/DATA_SAFETY.md.

## Release checklist
1. Final applicationId chosen, Firebase app registered, `google-services.json` replaced.
2. Release keystore created (kept offline, backed up), `keystore.properties` filled locally.
3. App Check: register the release app and Play Integrity, then enforce in Firebase console.
4. Test a release build on real devices before turning on R8 minification.
5. Privacy policy published at a public URL with a real contact email.
6. Internal testing track with at least 2 phones for SOS, location sharing and Safe Journey.
7. Screenshots (phone), feature graphic 1024x500, 512x512 icon.
