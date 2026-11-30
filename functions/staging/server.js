"use strict";
if (
    process.env.GLIMPSE_STAGING_SOS_ENABLED !== "true" ||
    process.env.GLIMPSE_STAGING_PUSH_ENABLED !== "true" ||
    process.env.GLIMPSE_STAGING_CALLS_ENABLED !== "true"
) {
    console.error("Staging SOS backend is disabled");
    process.exit(1);
}
const { deleteApp } = require("firebase-admin/app");
const { app, PROJECT_ID } = require("./firebase");
const {
    startRequestProcessor,
    stopRequestProcessor
} = require("./requestProcessor");
const {
    startSosScheduler,
    stopSosScheduler
} = require("./sosScheduler");
const {
    startCallNotifications,
    stopCallNotifications
} = require("./sosCallNotifications");
let shuttingDown = false;
async function shutdown(exitCode = 0) {
    if (shuttingDown) {
        return;
    }
    shuttingDown = true;
    const timeout = setTimeout(() => {
        process.exit(1);
    }, 15000);
    try {
        await Promise.all([
            stopRequestProcessor(),
            stopSosScheduler(),
            stopCallNotifications()
        ]);
        await deleteApp(app);
        clearTimeout(timeout);
        process.exit(exitCode);
    } catch (error) {
        clearTimeout(timeout);
        console.error("Backend shutdown failed");
        process.exit(1);
    }
}
process.once("SIGINT", () => {
    void shutdown();
});
process.once("SIGTERM", () => {
    void shutdown();
});
process.on("unhandledRejection", () => {
    console.error("Unhandled backend rejection");
    void shutdown(1);
});
process.on("uncaughtException", () => {
    console.error("Unexpected backend failure");
    void shutdown(1);
});
console.log(`GLIMPSE staging backend: ${PROJECT_ID}`);
startRequestProcessor();
startSosScheduler();
startCallNotifications();