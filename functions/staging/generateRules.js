"use strict";
const fs = require("node:fs");
const path = require("node:path");
const projectRoot = path.resolve(__dirname, "../..");
const sourcePath = path.join(projectRoot, "database.rules.draft.json");
const outputPath = path.join(projectRoot, "database.rules.staging.json");
const config = JSON.parse(fs.readFileSync(sourcePath, "utf8"));
if (
    !config.rules ||
    config.rules[".read"] !== false ||
    config.rules[".write"] !== false
) {
    throw new Error("Invalid base database rules");
}
config.rules.sosRequests = {
    "$uid": {
        ".read": "auth != null && auth.uid === $uid",
        ".write": "auth != null && auth.uid === $uid && newData.exists() && (!data.exists() || ((data.child('status').val() === 'completed' || data.child('status').val() === 'failed') && newData.child('requestId').val() !== data.child('requestId').val() && data.child('createdAt').val() <= now - 5000)) && newData.child('status').val() === 'pending'",
        ".validate": "newData.hasChildren(['requestId','type','status','createdAt','authTime'])",
        "requestId": {
            ".validate": "newData.isString() && newData.val().matches(/^[A-Za-z0-9_-]{1,128}$/) && newData.val() !== '__proto__' && newData.val() !== 'constructor' && newData.val() !== 'prototype'"
        },
        "type": {
            ".validate": "newData.val() === 'create_sos'"
        },
        "status": {
            ".validate": "newData.val() === 'pending'"
        },
        "createdAt": {
            ".validate": "newData.isNumber() && newData.val() === now"
        },
        "authTime": {
            ".validate": "newData.isNumber() && newData.val() === auth.token.auth_time"
        },
        "$other": {
            ".validate": false
        }
    }
};
fs.writeFileSync(
    outputPath,
    JSON.stringify(config, null, 2) + "\n",
    "utf8"
);
console.log("Staging database rules generated successfully");