# Data safety answers (draft, verify against the shipped build)

All data is encrypted in transit (HTTPS / Firebase). Users can request deletion (in-app, and a web URL is still needed).
Data is not sold. Not used for ads.

| Data | Collected | Shared with other users | Why | Optional |
|---|---|---|---|---|
| Email address | Yes | No | Account, password reset | No |
| Name, GLIMPSE ID | Yes | Yes (approved connections) | Find and show people | No |
| Profile photo | Yes (Cloudinary) | Yes (approved connections) | Profile | Yes |
| Precise location | Yes | Yes (approved connections, per-person toggle; SOS recipients during an active SOS) | Core feature | Sharing can be turned off or hidden |
| Saved places | Yes | No | Alerts, journeys, meet-ups | Yes |
| Trips, place/speed alerts, journeys, meet-ups | Yes | Journeys/meet-ups/alerts shared with people the user picks | Features | Yes |
| On-device timeline | No (stays on phone) | No | Personal timeline | Yes |
| Device push token | Yes | No | Notifications | No |
| Emergency contacts, SOS events | Yes | Yes (chosen contacts) | SOS | Yes |
| Voice audio | Not stored | Live to the contact during an SOS call (peer-to-peer) | SOS call | Yes |
| Crash logs / diagnostics | Yes (Crashlytics) | No | Stability | No |
| Reports about other users | Yes | No | Safety | Yes |

Processors: Google Firebase (Auth, Realtime Database, Cloud Messaging, Crashlytics, App Check), Cloudinary (photos), Cloudflare (alert relay), MapTiler (map tiles), Google Places.

Known gaps to fix before submitting: web deletion URL, groups joined (not created), emergency-contact records and the reserved GLIMPSE ID survive account deletion; retention periods for trips, alert history and SOS records need a written policy.
