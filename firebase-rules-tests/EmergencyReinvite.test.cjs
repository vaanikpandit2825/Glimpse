// Re-inviting after a cancelled emergency contact. Declined and accepted records stay final.
const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const url = "https://demo-glimpse-default-rtdb.firebaseio.com";
const ts = { ".sv": "timestamp" };

async function run() {
  const env = await initializeTestEnvironment({ projectId: "demo-glimpse", database: { host: "127.0.0.1", port: 9000 } });
  const rec = status => ({ requesterUid: "erin", contactUid: "frank", status, createdAt: 1000, updatedAt: 1000 });
  const seed = async status => {
    await env.withSecurityRulesDisabled(async c => {
      await c.database(url).ref().set(null);
      await c.database(url).ref().update({
        "connections/erin/frank": { status: "connected" },
        "connections/frank/erin": { status: "connected" },
        "emergencyContacts/erin/frank": rec(status)
      });
    });
  };
  const db = uid => env.authenticatedContext(uid).database(url);
  const invite = { requesterUid: "erin", contactUid: "frank", status: "pending", createdAt: ts, updatedAt: ts };
  let failed = 0;
  const check = async (name, p) => { try { await p; console.log("PASS:", name); } catch (e) { failed++; console.error("FAIL:", name, "-", e.message.split("\n")[0]); } };

  try {
    await seed("cancelled");
    await check("requester can re-invite after a cancelled contact", assertSucceeds(db("erin").ref("emergencyContacts/erin/frank").set(invite)));

    await seed("cancelled");
    await check("the contact cannot re-invite on the requester's behalf", assertFails(db("frank").ref("emergencyContacts/erin/frank").set(invite)));
    await check("a stranger cannot re-invite", assertFails(db("mallory").ref("emergencyContacts/erin/frank").set(invite)));
    await check("re-invite must carry a server timestamp", assertFails(db("erin").ref("emergencyContacts/erin/frank").set({ ...invite, createdAt: 5, updatedAt: 5 })));
    await check("re-invite cannot jump straight to accepted", assertFails(db("erin").ref("emergencyContacts/erin/frank").set({ ...invite, status: "accepted" })));

    await seed("declined");
    await check("a declined invitation cannot be re-sent", assertFails(db("erin").ref("emergencyContacts/erin/frank").set(invite)));

    await seed("accepted");
    await check("an accepted contact cannot be overwritten by a new invite", assertFails(db("erin").ref("emergencyContacts/erin/frank").set(invite)));

    await seed("pending");
    await check("a pending invite cannot be overwritten", assertFails(db("erin").ref("emergencyContacts/erin/frank").set(invite)));

    await seed("cancelled");
    await env.withSecurityRulesDisabled(async c => { await c.database(url).ref("connections/frank/erin").remove(); });
    await check("re-invite needs the connection to still exist", assertFails(db("erin").ref("emergencyContacts/erin/frank").set(invite)));

    // Normal lifecycle still works end to end.
    await seed("pending");
    await check("contact can accept", assertSucceeds(db("frank").ref("emergencyContacts/erin/frank").update({ status: "accepted", updatedAt: ts })));
    await check("either side can remove an accepted contact (cancel)", assertSucceeds(db("frank").ref("emergencyContacts/erin/frank").update({ status: "cancelled", updatedAt: ts })));
  } finally { await env.cleanup(); }
  if (failed) { console.error(failed + " check(s) failed"); process.exitCode = 1; }
}
run().catch(e => { console.error("TEST FAILED:", e); process.exitCode = 1; });
