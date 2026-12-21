const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const url = "https://demo-glimpse-default-rtdb.firebaseio.com";

async function run() {
  const env = await initializeTestEnvironment({ projectId: "demo-glimpse", database: { host: "127.0.0.1", port: 9000 } });
  const sharing = { location: true, profile: true, locationHistory: false };
  const seed = async () => {
    await env.withSecurityRulesDisabled(async c => {
      await c.database(url).ref().set(null);
      await c.database(url).ref().update({
        "connections/alice/bob": { status: "connected", connectedAt: Date.now(), sharing, partnerSharing: sharing },
        "connections/bob/alice": { status: "connected", connectedAt: Date.now(), sharing, partnerSharing: sharing },
        "locations/alice": { latitude: 10, longitude: 20, timestamp: Date.now() },
        "emergencyContacts/alice/bob": { requesterUid: "alice", contactUid: "bob", status: "accepted", createdAt: 1, updatedAt: 1 },
        "sosEvents/alice/e1": { id: "e1", userUid: "alice", createdAt: Date.now(), updatedAt: Date.now(), status: "active", recipientUids: { bob: true } },
        "sosLocations/alice/e1": { latitude: 10, longitude: 20, timestamp: Date.now() }
      });
    });
  };
  const db = uid => env.authenticatedContext(uid).database(url);
  let failed = 0;
  const check = async (name, p) => { try { await p; console.log("PASS:", name); } catch (e) { failed++; console.error("FAIL:", name, "-", e.message.split("\n")[0]); } };

  try {
    await seed();
    await check("connected reader can read location", assertSucceeds(db("bob").ref("locations/alice").get()));
    await check("stranger cannot read location", assertFails(db("mallory").ref("locations/alice").get()));

    await seed();
    await check("owner can turn off location sharing for one person", assertSucceeds(db("alice").ref("connections/alice/bob/sharing/location").set(false)));
    await check("...and that person then loses access", assertFails(db("bob").ref("locations/alice").get()));
    await check("partner cannot edit the owner's grant", assertFails(db("bob").ref("connections/alice/bob/sharing/location").set(true)));

    await seed();
    await check("either party can remove a connection", assertSucceeds(db("bob").ref("connections/alice/bob").remove()));
    await check("...removed contact loses access", assertFails(db("bob").ref("locations/alice").get()));
    await check("third party cannot remove a connection", assertFails(db("mallory").ref("connections/alice/bob").remove()));

    await seed();
    await check("owner can enable Invisible Mode", assertSucceeds(db("alice").ref("privacy/alice/invisible").set(true)));
    await check("...connected reader is denied while invisible", assertFails(db("bob").ref("locations/alice").get()));
    await check("...owner can still read own location", assertSucceeds(db("alice").ref("locations/alice").get()));
    await check("others cannot toggle my Invisible Mode", assertFails(db("bob").ref("privacy/alice/invisible").set(false)));

    await seed();
    await check("owner can set temporary sharing 1h", assertSucceeds(db("alice").ref("privacy/alice/shareUntil").set(Date.now() + 3600000)));
    await check("...reader allowed before expiry", assertSucceeds(db("bob").ref("locations/alice").get()));
    await check("shareUntil in the past is rejected", assertFails(db("alice").ref("privacy/alice/shareUntil").set(Date.now() - 1000)));
    await check("shareUntil beyond 7 days is rejected", assertFails(db("alice").ref("privacy/alice/shareUntil").set(Date.now() + 8 * 86400000)));

    await seed();
    await check("owner can block a user", assertSucceeds(db("alice").ref("blocks/alice/bob").set(true)));
    await check("...blocked user loses location access", assertFails(db("bob").ref("locations/alice").get()));
    await check("cannot block on someone else's behalf", assertFails(db("bob").ref("blocks/alice/mallory").set(true)));

    await seed();
    await check("owner can delete own location (account deletion)", assertSucceeds(db("alice").ref("locations/alice").remove()));
    await check("others cannot delete my location", assertFails(db("bob").ref("locations/alice").remove()));
    await check("account-deletion multi-path wipe succeeds", assertSucceeds(db("alice").ref().update({
      "connections/alice/bob": null, "connections/bob/alice": null, "locations/alice": null,
      "privacy/alice": null, "profiles/alice": null, "fcmTokens/alice": null })));

    await seed();
    await check("accepted SOS recipient can read live SOS location", assertSucceeds(db("bob").ref("sosLocations/alice/e1").get()));
    await check("non-recipient cannot read live SOS location", assertFails(db("mallory").ref("sosLocations/alice/e1").get()));
    await check("recipient cannot write SOS location", assertFails(db("bob").ref("sosLocations/alice/e1").set({ latitude: 1, longitude: 1, timestamp: Date.now() })));

    await seed();
    const trip = { startedAt: Date.now() - 600000, endedAt: Date.now(), distanceMeters: 5200, durationMs: 600000, averageSpeedMps: 8.6, topSpeedMps: 14 };
    await check("owner can save a trip", assertSucceeds(db("alice").ref("trips/alice/t1").set(trip)));
    await check("others cannot read my trips", assertFails(db("bob").ref("trips/alice/t1").get()));
    await check("others cannot write into my trips", assertFails(db("bob").ref("trips/alice/t2").set(trip)));
    await check("a saved trip cannot be edited", assertFails(db("alice").ref("trips/alice/t1/distanceMeters").set(1)));
    await check("impossible distance rejected", assertFails(db("alice").ref("trips/alice/t3").set({ ...trip, distanceMeters: 9e9 })));
    await check("end before start rejected", assertFails(db("alice").ref("trips/alice/t4").set({ ...trip, endedAt: trip.startedAt - 1 })));
    await check("extra fields rejected", assertFails(db("alice").ref("trips/alice/t5").set({ ...trip, evil: 1 })));
    await check("owner can delete a trip", assertSucceeds(db("alice").ref("trips/alice/t1").remove()));

    await seed();
    const pa = { placeId: "p1", placeName: "Home", event: "arrived", timestamp: Date.now() };
    await check("owner can log a place alert", assertSucceeds(db("alice").ref("placeAlerts/alice/a1").set(pa)));
    await check("others cannot read my place alerts", assertFails(db("bob").ref("placeAlerts/alice/a1").get()));
    await check("others cannot forge my place alerts", assertFails(db("bob").ref("placeAlerts/alice/a2").set(pa)));
    await check("place alert cannot be edited", assertFails(db("alice").ref("placeAlerts/alice/a1/event").set("left")));
    await check("invalid event rejected", assertFails(db("alice").ref("placeAlerts/alice/a3").set({ ...pa, event: "teleported" })));
    await check("back-dated alert rejected", assertFails(db("alice").ref("placeAlerts/alice/a4").set({ ...pa, timestamp: Date.now() - 86400000 })));

    await seed();
    const j = { destinationName: "Home", destLat: 12.9, destLng: 77.6, radius: 150, startedAt: Date.now(), expectedBy: Date.now() + 1800000, status: "active", updatedAt: Date.now(), contacts: { bob: true } };
    await check("owner can start a journey", assertSucceeds(db("alice").ref("journeys/alice/j1").set(j)));
    await check("others cannot read my journey", assertFails(db("bob").ref("journeys/alice/j1").get()));
    await check("cannot start a journey already marked arrived", assertFails(db("alice").ref("journeys/alice/j2").set({ ...j, status: "arrived" })));
    await check("active -> arrived allowed", assertSucceeds(db("alice").ref().update({ "journeys/alice/j1/status": "arrived", "journeys/alice/j1/updatedAt": Date.now() })));
    await check("arrived is final", assertFails(db("alice").ref().update({ "journeys/alice/j1/status": "active", "journeys/alice/j1/updatedAt": Date.now() })));
    await check("others cannot change my journey", assertFails(db("bob").ref().update({ "journeys/alice/j1/status": "cancelled", "journeys/alice/j1/updatedAt": Date.now() })));
    await check("destination cannot be edited after start", assertFails(db("alice").ref("journeys/alice/j1/destinationName").set("Elsewhere")));
    await check("deadline over 24h rejected", assertFails(db("alice").ref("journeys/alice/j4").set({ ...j, expectedBy: j.startedAt + 90000000 })));
    await seed();
    await db("alice").ref("journeys/alice/j5").set(j);
    await check("active -> overdue allowed", assertSucceeds(db("alice").ref().update({ "journeys/alice/j5/status": "overdue", "journeys/alice/j5/updatedAt": Date.now() })));
    await check("overdue -> arrived allowed", assertSucceeds(db("alice").ref().update({ "journeys/alice/j5/status": "arrived", "journeys/alice/j5/updatedAt": Date.now() })));

    await seed();
    const sa = { speedKmh: 95, limitKmh: 80, timestamp: Date.now() };
    await check("owner can log a speed alert", assertSucceeds(db("alice").ref("speedAlerts/alice/s1").set(sa)));
    await check("others cannot read my speed alerts", assertFails(db("bob").ref("speedAlerts/alice/s1").get()));
    await check("others cannot forge my speed alerts", assertFails(db("bob").ref("speedAlerts/alice/s2").set(sa)));
    await check("absurd speed rejected", assertFails(db("alice").ref("speedAlerts/alice/s3").set({ ...sa, speedKmh: 9999 })));
    await check("speed alert cannot be edited", assertFails(db("alice").ref("speedAlerts/alice/s1/speedKmh").set(1)));

    await seed();
    const mu = { createdBy: "alice", title: "Dinner", lat: 12.9, lng: 77.6, startsAt: Date.now() + 3600000, createdAt: Date.now(), status: "active", participants: { alice: "going", bob: "invited" } };
    await check("creator can create a meet-up with a connection", assertSucceeds(db("alice").ref("meetups/m1").set(mu)));
    await check("cannot invite someone who is not connected", assertFails(db("alice").ref("meetups/m2").set({ ...mu, participants: { alice: "going", mallory: "invited" } })));
    await check("cannot create a meet-up in someone else's name", assertFails(db("bob").ref("meetups/m3").set(mu)));
    await check("participant can read the meet-up", assertSucceeds(db("bob").ref("meetups/m1").get()));
    await check("outsider cannot read the meet-up", assertFails(db("mallory").ref("meetups/m1").get()));
    await check("participant can answer for themselves", assertSucceeds(db("bob").ref("meetups/m1/participants/bob").set("going")));
    await check("participant cannot answer for someone else", assertFails(db("bob").ref("meetups/m1/participants/alice").set("declined")));
    await check("invalid response rejected", assertFails(db("bob").ref("meetups/m1/participants/bob").set("maybe")));
    await check("participant cannot add a new invitee", assertFails(db("bob").ref("meetups/m1/participants/mallory").set("invited")));
    await check("participant cannot cancel", assertFails(db("bob").ref("meetups/m1/status").set("cancelled")));
    await check("creator can cancel", assertSucceeds(db("alice").ref("meetups/m1/status").set("cancelled")));
    await check("cancelled cannot be reopened", assertFails(db("alice").ref("meetups/m1/status").set("active")));
    await check("creator can index the meet-up for an invitee", assertSucceeds(db("alice").ref("userMeetups/bob/m1").set(true)));
    await check("stranger cannot index into my list", assertFails(db("mallory").ref("userMeetups/bob/m1").set(true)));
    await check("invitee can read their own list", assertSucceeds(db("bob").ref("userMeetups/bob").get()));
    await check("others cannot read my meet-up list", assertFails(db("alice").ref("userMeetups/bob").get()));
    await check("invitee can leave their list", assertSucceeds(db("bob").ref("userMeetups/bob/m1").remove()));
    await check("non-creator cannot delete a meet-up", assertFails(db("bob").ref("meetups/m1").remove()));
    await check("creator can delete a meet-up", assertSucceeds(db("alice").ref("meetups/m1").remove()));

    await seed();
    await env.withSecurityRulesDisabled(async c => {
      await c.database(url).ref().update({
        "sosEvents/alice/e2": { id: "e2", userUid: "alice", createdAt: Date.now(), updatedAt: Date.now(), status: "resolved", recipientUids: { bob: true } },
        "sosLocations/alice/e2": { latitude: 10, longitude: 20, timestamp: Date.now() },
        "meetups/mx": { createdBy: "alice", title: "T", lat: 1, lng: 1, startsAt: Date.now() + 1000, createdAt: Date.now(), status: "active", participants: { alice: "going", bob: "invited" } },
        "userMeetups/alice/mx": true, "userMeetups/bob/mx": true
      });
    });
    await check("owner can delete a resolved SOS event", assertSucceeds(db("alice").ref("sosEvents/alice/e2").remove()));
    await check("owner can delete that event's location trail", assertSucceeds(db("alice").ref("sosLocations/alice/e2").remove()));
    await check("owner cannot delete an ACTIVE SOS event", assertFails(db("alice").ref("sosEvents/alice/e1").remove()));
    await check("owner cannot delete an ACTIVE SOS trail", assertFails(db("alice").ref("sosLocations/alice/e1").remove()));
    await check("recipient cannot delete someone's SOS event", assertFails(db("bob").ref("sosEvents/alice/e2").remove()));
    await check("client still cannot forge an SOS event", assertFails(db("alice").ref("sosEvents/alice/e9").set({ id: "e9", userUid: "alice", createdAt: Date.now(), updatedAt: Date.now(), status: "active", recipientUids: { bob: true } })));
    await check("deleting a meet-up and its invitee indexes works in one update", assertSucceeds(db("alice").ref().update({ "meetups/mx": null, "userMeetups/alice/mx": null, "userMeetups/bob/mx": null })));

    await seed();
    const dl = Date.now() + 1800000;
    await check("owner can register a journey deadline", assertSucceeds(db("alice").ref("activeJourneys/alice_j1").set(dl)));
    await check("cannot register a deadline under someone else's id", assertFails(db("mallory").ref("activeJourneys/alice_j2").set(dl)));
    await check("cannot register a key without my own prefix", assertFails(db("alice").ref("activeJourneys/j3").set(dl)));
    await check("deadline over 25h away rejected", assertFails(db("alice").ref("activeJourneys/alice_j4").set(Date.now() + 100000000)));
    await check("deadline must be a number", assertFails(db("alice").ref("activeJourneys/alice_j5").set("soon")));
    await check("clients cannot read the deadline index", assertFails(db("alice").ref("activeJourneys/alice_j1").get()));
    await check("owner can clear their deadline", assertSucceeds(db("alice").ref("activeJourneys/alice_j1").remove()));
    await check("others cannot clear my deadline", assertFails((async () => { await env.withSecurityRulesDisabled(async c => c.database(url).ref("activeJourneys/alice_j6").set(dl)); await db("mallory").ref("activeJourneys/alice_j6").remove(); })()));

    await seed();
    const sv = { ".sv": "timestamp" };
    const reqBody = createdAt => ({ status: "pending", createdAt, senderSharing: { location: true, profile: true, locationHistory: false } });
    await check("connection request stamped by the SERVER clock is accepted", assertSucceeds(db("alice").ref("connectionRequests/carol/alice").set(reqBody(sv))));
    await check("request stamped by a phone clock 10 minutes slow is rejected (root cause of phone-only failures)", assertFails(db("alice").ref("connectionRequests/dave/alice").set(reqBody(Date.now() - 600000))));
    await check("request stamped by a phone clock 2 minutes fast is rejected (root cause of phone-only failures)", assertFails(db("alice").ref("connectionRequests/erin/alice").set(reqBody(Date.now() + 120000))));
    await check("location stamped by the SERVER clock is accepted", assertSucceeds(db("alice").ref("locations/alice").set({ latitude: 10, longitude: 20, timestamp: sv })));
    await check("location stamped by a phone clock 2 minutes fast is rejected", assertFails(db("alice").ref("locations/alice").set({ latitude: 10, longitude: 20, timestamp: Date.now() + 120000 })));
    await check("profile and GLIMPSE ID can be created for a repaired account", assertSucceeds((async () => {
      await db("frank").ref("glimpseIds/ABCD2345").set("frank");
      await db("frank").ref("profiles/frank").update({ name: "Frank", profilePhotoUrl: "" });
      await db("frank").ref("profiles/frank/glimpseId").set("ABCD2345");
    })()));
    await check("a second ID cannot replace an existing one", assertFails((async () => {
      await db("frank").ref("glimpseIds/WXYZ2345").set("frank");
      await db("frank").ref("profiles/frank/glimpseId").set("WXYZ2345");
    })()));
    await check("one user cannot claim an ID for someone else", assertFails(db("mallory").ref("glimpseIds/QRST2345").set("frank")));

    await seed();
    await check("user can file a report", assertSucceeds(db("bob").ref("reports/bob/r1").set({ reportedUid: "mallory", reason: "spam", createdAt: Date.now() })));
    await check("report cannot be read back by others", assertFails(db("mallory").ref("reports/bob/r1").get()));
    await check("report cannot be overwritten", assertFails(db("bob").ref("reports/bob/r1").set({ reportedUid: "x", reason: "y", createdAt: Date.now() })));
  } finally { await env.cleanup(); }
  if (failed) { console.error(failed + " check(s) failed"); process.exitCode = 1; }
}
run().catch(e => { console.error("TEST FAILED:", e); process.exitCode = 1; });
