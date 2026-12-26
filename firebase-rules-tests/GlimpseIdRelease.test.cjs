// Releasing a GLIMPSE ID on account deletion. Only the owner may free it; nobody may overwrite or steal one.
const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const url = "https://demo-glimpse-default-rtdb.firebaseio.com";

async function run() {
  const env = await initializeTestEnvironment({ projectId: "demo-glimpse", database: { host: "127.0.0.1", port: 9000 } });
  const seed = async () => env.withSecurityRulesDisabled(async c => {
    await c.database(url).ref().set(null);
    await c.database(url).ref("glimpseIds/ABCD2345").set("grace");
  });
  const db = uid => env.authenticatedContext(uid).database(url);
  let failed = 0;
  const check = async (name, p) => { try { await p; console.log("PASS:", name); } catch (e) { failed++; console.error("FAIL:", name, "-", e.message.split("\n")[0]); } };
  try {
    await seed();
    await check("owner can release their own ID", assertSucceeds(db("grace").ref("glimpseIds/ABCD2345").remove()));
    await seed();
    await check("another user cannot release someone else's ID", assertFails(db("mallory").ref("glimpseIds/ABCD2345").remove()));
    await check("another user cannot overwrite an ID", assertFails(db("mallory").ref("glimpseIds/ABCD2345").set("mallory")));
    await check("the owner cannot hand the ID to someone else", assertFails(db("grace").ref("glimpseIds/ABCD2345").set("mallory")));
    await db("grace").ref("glimpseIds/ABCD2345").remove();
    await check("a released ID can be claimed again", assertSucceeds(db("heidi").ref("glimpseIds/ABCD2345").set("heidi")));
    await check("claiming a brand-new ID still works", assertSucceeds(db("heidi").ref("glimpseIds/WXYZ2345").set("heidi")));
    await check("IDs must still be 8 characters", assertFails(db("heidi").ref("glimpseIds/SHORT").set("heidi")));
  } finally { await env.cleanup(); }
  if (failed) { console.error(failed + " failed"); process.exit(1); }
  console.log("All GLIMPSE ID release checks passed");
}
run().catch(e => { console.error(e); process.exit(1); });
