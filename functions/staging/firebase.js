const fs = require("node:fs");
const path = require("node:path");
const { initializeApp, cert } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getDatabase } = require("firebase-admin/database");
const { getMessaging } = require("firebase-admin/messaging");
const PROJECT_ID = "glimpse-staging-28022505";
const DATABASE_URL = "https://glimpse-staging-28022505-default-rtdb.asia-southeast1.firebasedatabase.app";
if (
    process.env.FIREBASE_DATABASE_EMULATOR_HOST ||
    process.env.FIREBASE_AUTH_EMULATOR_HOST ||
    process.env.FUNCTIONS_EMULATOR === "true"
) {
    throw new Error("Staging backend cannot run in emulator mode");
}
const credentialPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
if (!credentialPath) {
    throw new Error("Staging credentials are not configured");
}
const resolvedPath = fs.realpathSync(credentialPath);
const projectRoot = fs.realpathSync(path.resolve(__dirname, "../.."));
const relativePath = path.relative(projectRoot, resolvedPath);
if (
    relativePath === "" ||
    (!relativePath.startsWith(`..${path.sep}`) &&
        relativePath !== ".." &&
        !path.isAbsolute(relativePath))
) {
    throw new Error("Credentials must remain outside the project");
}
const serviceAccount = JSON.parse(
    fs.readFileSync(resolvedPath, "utf8")
);
if (
    serviceAccount.type !== "service_account" ||
    serviceAccount.project_id !== PROJECT_ID ||
    !serviceAccount.private_key ||
    !serviceAccount.client_email
) {
    throw new Error("Invalid staging service account");
}
const app = initializeApp({
    credential: cert(serviceAccount),
    projectId: PROJECT_ID,
    databaseURL: DATABASE_URL
}, "glimpse-staging-backend");
const auth = getAuth(app);
const database = getDatabase(app);
const messaging = getMessaging(app);
module.exports = {
    app,
    auth,
    database,
    messaging,
    PROJECT_ID,
    DATABASE_URL
};