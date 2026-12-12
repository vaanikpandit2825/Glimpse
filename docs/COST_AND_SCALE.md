# Cost and scale (verify current provider quotas before relying on any number)

Spark (free) Realtime Database limits are the binding constraint: ~100 simultaneous connections, ~1 GB stored, ~10 GB/month download. These are from memory of Firebase's published limits; confirm on the pricing page.

| Users | Peak concurrent | Free stack holds? | What breaks first |
|---|---|---|---|
| 1,000 | 50-150 | Mostly | Connection cap (100) at peak |
| 10,000 | 500-1,500 | No | Concurrent connections, then 10 GB download |
| 100,000 | 5k-15k | No | Needs Blaze (pay-as-you-go, card) or self-hosted DB |
| 1,000,000 | 50k-150k | No | Realistic cost is hundreds to thousands USD/month; real-time location at this scale needs a purpose-built backend |

Free-tier components: FCM (free), Auth email/password (free), Crashlytics/App Check Play Integrity (free). Cloud Functions require Blaze (card): avoid. Workers free tier has daily request caps and cron granularity of 1 minute: SOS 30 s windows need Durable Object alarms or an always-on process. TURN: STUN only today, so calls fail behind symmetric NAT (common on mobile data); free TURN does not exist at reliable quality, so SOS voice is best-effort and must be advertised that way.

Reducing load: write location only on meaningful movement (existing filters), attach listeners only to visible connections, store history client-side batched, cap history retention.
Hard truth: "1M downloads, ₹0" is not compatible with real-time location. Plan for a ceiling of roughly 1-3k active users on Spark, then a funded move.
