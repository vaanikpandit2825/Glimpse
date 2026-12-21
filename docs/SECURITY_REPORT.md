# Security findings (static review; nothing exploited or run)

| ID | Sev | Finding | Status |
|---|---|---|---|
| S1 | High | `connections` write rule required `!data.exists()`: removal and permission edits impossible, so revocation could not be enforced or even performed | Fixed in `database.rules.json`; emulator-tested in CI (PrivacyControls.test.cjs) |
| S2 | High | `sosLocations` readable only by sender: recipients cannot see live SOS location via RTDB | Fixed in rules; emulator-tested in CI |
| S3 | High | Invisible Mode / temporary sharing / block not enforceable server-side | Rules added and emulator-tested in CI (client toggle still missing) |
| S4 | High | 7,500 `node_modules` files and `.wrangler` SQLite state committed; may contain local tokens/data | Untracked on branch; **inspect and rotate if any token was inside; purge history with git-filter-repo** |
| S5 | Medium | Firebase App Check absent: any client holding the API key can call RTDB/auth endpoints | Open. Add Play Integrity provider (free) |
| S6 | Medium | Cloudinary unsigned preset `glimpse_profile`: type/size/transformation limits live only in dashboard | Open. Verify preset: allowed formats jpg/png/webp, max 5MB, folder fixed, eager resize |
| S7 | Medium | MapTiler key in BuildConfig (extractable from APK) | Open. Restrict by package + SHA-1 / referrer in provider console |
| S8 | Medium | `allowBackup=true` with template rules could back up auth/session data | Fixed (`allowBackup=false`) |
| S9 | Medium | No rate limit on connection requests / report spam beyond rule shape | Open. Add per-sender caps in rules or Worker |
| S10 | Low | `glimpseIds/$id` readable by any signed-in user (enumeration by guessing 8-char IDs) | Accepted; add App Check + monitor |
| S11 | Low | Debug manifest cleartext allowed (debug only) | Accepted |
| S12 | Info | Worker verifies ID token via identitytoolkit and holds service account as env secret | Confirm it was set with `wrangler secret put`, not in `wrangler.toml` (it is not) |

Not yet audited: git history for committed secrets (clone was shallow), Worker request validation line by line, WebRTC signaling rules, FCM token cleanup on logout.
Required verification before any claim of "secure": run rules tests plus new tests for S1-S3 in the Firebase emulator.

## Cloudinary uploads
The old flow used an unsigned upload preset (`glimpse_profile`): anyone who knows the preset name can upload unlimited files to your Cloudinary account. A signed flow now exists: the app asks the Worker (`/photo/sign`, login required, one request per 30 s) for a signature valid for one fixed slot (`glimpse/profiles/<uid>`, overwrite, jpg/png/webp only), and the app rejects files over 5 MB. The API secret stays in the Worker.
To switch it on: `npx wrangler secret put CLOUDINARY_API_KEY` and `npx wrangler secret put CLOUDINARY_API_SECRET`, deploy, upload a photo from a phone, then DISABLE the unsigned preset in the Cloudinary console. Until the secrets exist the app falls back to the unsigned preset (the Worker answers 503), so the hole stays open until you do this. Not device-tested.
