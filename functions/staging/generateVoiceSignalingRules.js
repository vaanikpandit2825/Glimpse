"use strict";
const fs = require("node:fs");
const path = require("node:path");
const rulesPath = path.resolve(
    __dirname,
    "../../database.rules.staging.json"
);
const config = JSON.parse(
    fs.readFileSync(rulesPath, "utf8")
);
if (
    !config.rules?.sosInternetCalls ||
    !config.rules?.sosCallSignals ||
    config.rules[".read"] !== false ||
    config.rules[".write"] !== false
) {
    throw new Error("Required staging call rules are missing");
}
const event =
    "root.child('sosEvents').child($senderUid).child($eventId)";
const contact =
    "root.child('emergencyContacts').child($senderUid).child($recipientUid)";
const call =
    "root.child('sosInternetCalls').child($senderUid).child($eventId)";
const session =
    `${call}.child('sessions').child($recipientUid)`;
const access = [
    "auth != null",
    "(auth.uid === $senderUid || auth.uid === $recipientUid)",
    "$senderUid !== $recipientUid",
    `${event}.child('id').val() === $eventId`,
    `${event}.child('userUid').val() === $senderUid`,
    `${event}.child('status').val() === 'active'`,
    `${event}.child('recipientUids').child($recipientUid).val() === true`,
    `${contact}.child('status').val() === 'accepted'`,
    `${call}.child('selectedRecipientUid').val() === $recipientUid`,
    `${call}.child('selectedCallId').val() === $callId`,
    `(${call}.child('status').val() === 'connecting' || ${call}.child('status').val() === 'connected')`,
    `${session}.child('callId').val() === $callId`,
    `${session}.child('senderUid').val() === $senderUid`,
    `${session}.child('recipientUid').val() === $recipientUid`,
    `${session}.child('eventId').val() === $eventId`,
    `${session}.child('expiresAt').val() > now`,
    `(${session}.child('status').val() === 'answered' || ${session}.child('status').val() === 'connecting' || ${session}.child('status').val() === 'connected')`
].join(" && ");
function writeRule(uid) {
    return [
        access,
        `auth.uid === ${uid}`,
        "!data.exists()",
        "newData.exists()"
    ].join(" && ");
}
function descriptionRule(uid) {
    return {
        ".write": writeRule(uid),
        ".validate":
            "newData.isString() && " +
            "newData.val().length > 0 && " +
            "newData.val().length <= 65536"
    };
}
function candidateRules(uid) {
    return {
        "$candidateId": {
            ".write":
                writeRule(uid) +
                " && $candidateId.matches(/^[A-Za-z0-9_-]{1,128}$/)",
            ".validate":
                "newData.isString() && " +
                "newData.val().length > 0 && " +
                "newData.val().length <= 4096"
        }
    };
}
config.rules.sosCallSignals = {
    "$senderUid": {
        "$eventId": {
            "$recipientUid": {
                "$callId": {
                    ".read": access,
                    "offer": descriptionRule("$senderUid"),
                    "answer": descriptionRule("$recipientUid"),
                    "senderCandidates":
                        candidateRules("$senderUid"),
                    "recipientCandidates":
                        candidateRules("$recipientUid"),
                    "$other": {
                        ".validate": false
                    }
                }
            }
        }
    }
};
fs.writeFileSync(
    rulesPath,
    JSON.stringify(config, null, 2) + "\n",
    "utf8"
);
console.log("Secure voice signaling rules generated successfully");