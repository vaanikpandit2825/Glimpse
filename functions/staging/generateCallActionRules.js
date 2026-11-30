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
const sessionRules = config.rules
    ?.sosInternetCalls
    ?.["$senderUid"]
    ?.["$eventId"]
    ?.sessions
    ?.["$recipientUid"];
if (
    !sessionRules ||
    config.rules[".read"] !== false ||
    config.rules[".write"] !== false
) {
    throw new Error("Call signaling rules are missing");
}
const event =
    "root.child('sosEvents').child($senderUid).child($eventId)";
const contact =
    "root.child('emergencyContacts').child($senderUid).child($recipientUid)";
const call =
    "root.child('sosInternetCalls').child($senderUid).child($eventId)";
const session =
    `${call}.child('sessions').child($recipientUid)`;
const acknowledgment =
    "root.child('sosAcknowledgements').child($senderUid).child($eventId)";
sessionRules.response = {
    ".write": [
        "auth != null",
        "auth.uid === $recipientUid",
        "$recipientUid !== $senderUid",
        "!data.exists()",
        "newData.exists()",
        `${event}.child('id').val() === $eventId`,
        `${event}.child('userUid').val() === $senderUid`,
        `${event}.child('status').val() === 'active'`,
        `${event}.child('recipientUids').child($recipientUid).val() === true`,
        `${contact}.child('status').val() === 'accepted'`,
        `!${acknowledgment}.exists()`,
        `${call}.child('status').val() === 'ringing'`,
        `${call}.child('ringUntil').val() > now`,
        `${session}.child('expiresAt').val() > now`,
        `(${session}.child('status').val() === 'offered' || ${session}.child('status').val() === 'ringing')`
    ].join(" && "),
    ".validate":
        "newData.isString() && " +
        "(newData.val() === 'answer' || " +
        "newData.val() === 'decline')"

    ".validate":
        "newData.isString() && " +
        `(newData.val() === ${session}.child('callId').val() + ':answer' || ` +
        `newData.val() === ${session}.child('callId').val() + ':decline')`
};
fs.writeFileSync(
    rulesPath,
    JSON.stringify(config, null, 2) + "\n",
    "utf8"
);
console.log("Staging call action rules generated successfully");

