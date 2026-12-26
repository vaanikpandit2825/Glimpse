// Per-connection sharing: the owner controls what they share (authoritative), the partner
// may only mirror their own choice into the owner's informational partnerSharing copy.
const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const url = "https://demo-glimpse-default-rtdb.firebaseio.com";

async function run() {
  const env = await initializeTestEnvironment({ projectId: "demo-glimpse", database: { host: "127.0.0.1", port: 9000 } });
  const on = { location: true, profile: true, locationHistory: false };
  const seed = async () => {
    await env.withSecurityRulesDisabled(async c => {
      await c.database(url).ref().set(null);
      await c.database(url).ref().update({
        "connections/alice/bob": { status: "connected", connectedAt: Date.now(), sharing: on, partnerSharing: on },
        "connections/bob/alice": { status: "connected", connectedAt: Date.now(), sharing: on, partnerSharing: on },
        "locations/alice": { latitude: 10, longitude: 20, timestamp: Date.now() },
        "locations/bob": { latitude: 11, longitude: 21, timestamp: Date.now() }
      });
    });
  };
  const db = uid => env.authenticatedContext(uid).database(url);
  const off = { location: false, profile: true, locationHistory: false };
  let failed = 0;
  const check = async (name, p) => { try { await p; console.log("PASS:", name); } catch (e) { failed++; console.error("FAIL:", name, "-", e.message.split("\n")[0]); } };

  try {
    await seed();
    await check("owner can change what they share with one person", assertSucceeds(db("alice").ref("connections/alice/bob/sharing").set(off)));
    await check("...that person loses live location immediately", assertFails(db("bob").ref("locations/alice").get()));
    await check("...but the other direction is untouched", assertSucceeds(db("alice").ref("locations/bob").get()));
    await check("owner can turn sharing back on", assertSucceeds(db("alice").ref("connections/alice/bob/sharing").set(on)));
    await check("...access returns", assertSucceeds(db("bob").ref("locations/alice").get()));

    await seed();
    await check("partner cannot edit what the owner shares", assertFails(db("bob").ref("connections/alice/bob/sharing").set(on)));
    await check("stranger cannot edit sharing", assertFails(db("mallory").ref("connections/alice/bob/sharing").set(off)));
    await check("owner cannot flip the connection status", assertFails(db("alice").ref("connections/alice/bob/status").set("blocked")));
    await check("incomplete sharing object is rejected", assertFails(db("alice").ref("connections/alice/bob/sharing").set({ location: true })));
    await check("non-boolean sharing value is rejected", assertFails(db("alice").ref("connections/alice/bob/sharing").set({ location: "yes", profile: true, locationHistory: false })));

    await seed();
    await check("partner can mirror their own choice into the owner's copy", assertSucceeds(db("bob").ref("connections/alice/bob/partnerSharing").set(off)));
    await check("owner cannot forge what the partner shares", assertFails(db("alice").ref("connections/alice/bob/partnerSharing").set(off)));
    await check("stranger cannot touch the mirror", assertFails(db("mallory").ref("connections/alice/bob/partnerSharing").set(off)));
    await check("mirror does not grant location access", assertFails(db("mallory").ref("locations/alice").get()));
    await check("mirror write cannot create a connection that is not there", assertFails(db("bob").ref("connections/alice/carol/partnerSharing").set(on)));

    await seed();
    await check("either party can remove both sides in one update", assertSucceeds(db("bob").ref().update({ "connections/alice/bob": null, "connections/bob/alice": null })));
    await check("...the removed contact loses access", assertFails(db("bob").ref("locations/alice").get()));
    await check("...and the owner loses access too", assertFails(db("alice").ref("locations/bob").get()));

    await seed();
    await check("a stranger cannot remove a connection", assertFails(db("mallory").ref().update({ "connections/alice/bob": null, "connections/bob/alice": null })));
  } finally { await env.cleanup(); }
  if (failed) { console.error(failed + " check(s) failed"); process.exitCode = 1; }
}
run().catch(e => { console.error("TEST FAILED:", e); process.exitCode = 1; });
