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
    !config.rules ||
    config.rules[".read"] !== false ||
    config.rules[".write"] !== false ||
    !config.rules.sosRequests
) {
    throw new Error("Invalid staging database rules");
}
const eventPath =
    "root.child('sosEvents').child($senderUid).child($eventId)";
const contactPath =
    "root.child('emergencyContacts').child($senderUid).child($recipientUid)";
const sessionPath =
    "root.child('sosInternetCalls').child($senderUid).child($eventId).child('sessions').child($recipientUid)";
const activeEvent =
    `${eventPath}.child('id').val() === $eventId && ` +
    `${eventPath}.child('userUid').val() === $senderUid && ` +
    `${eventPath}.child('status').val() === 'active'`;
const acceptedRecipient =
    `$recipientUid !== $senderUid && ` +
    `${eventPath}.child('recipientUids').child($recipientUid).val() === true && ` +
    `${contactPath}.child('status').val() === 'accepted'`;
const participant =
    "auth != null && " +
    "(auth.uid === $senderUid || auth.uid === $recipientUid)";
const validSession =
    `${sessionPath}.child('callId').val() === $callId && ` +
    `${sessionPath}.child('senderUid').val() === $senderUid && ` +
    `${sessionPath}.child('recipientUid').val() === $recipientUid && ` +
    `${sessionPath}.child('eventId').val() === $eventId && ` +
    `${sessionPath}.child('expiresAt').val() > now && ` +
    `(${sessionPath}.child('status').val() === 'offered' || ` +
    `${sessionPath}.child('status').val() === 'ringing' || ` +
    `${sessionPath}.child('status').val() === 'answered' || ` +
    `${sessionPath}.child('status').val() === 'connecting' || ` +
    `${sessionPath}.child('status').val() === 'connected')`;
const signalingAccess =
    `${participant} && ${activeEvent} && ` +
    `${acceptedRecipient} && ${validSession}`;
function signalWriteRule(uid) {
    return `${signalingAccess} && auth.uid === ${uid} && ` +
        "!data.exists() && newData.exists()";
}
function candidateRules(uid) {
    return {
        "$candidateId": {
            ".write":
                `${signalWriteRule(uid)} && ` +
                "$candidateId.matches(/^[A-Za-z0-9_-]{1,128}$/)",
            ".validate":
                "newData.isString() && " +
                "newData.val().length > 0 && " +
                "newData.val().length <= 4096"
        }
    };
}
config.rules.sosInternetCalls = {
    ".write": false,
    "$senderUid": {
        "$eventId": {
            ".read":
                `auth != null && auth.uid === $senderUid && ${activeEvent}`,
            "sessions": {
                "$recipientUid": {
                    ".read":
                        `auth != null && auth.uid === $recipientUid && ` +
                        `${activeEvent} && ${acceptedRecipient}`
                }
            }
        }
    }
};
config.rules.sosCallSignals = {
    "$senderUid": {
        "$eventId": {
            "$recipientUid": {
                "$callId": {
                    ".read": signalingAccess,
                    "offer": {
                        ".write": signalWriteRule("$senderUid"),
                        ".validate":
                            "newData.isString() && " +
                            "newData.val().length > 0 && " +
                            "newData.val().length <= 65536"
                    },
                    "answer": {
                        ".write": signalWriteRule("$recipientUid"),
                        ".validate":
                            "newData.isString() && " +
                            "newData.val().length > 0 && " +
                            "newData.val().length <= 65536"
                    },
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
console.log("Staging emergency call rules generated successfully");