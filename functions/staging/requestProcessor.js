"use strict";
const { database } = require("./firebase");
const { createSos, validKey } = require("./createSos");
const { HttpsError } = require("firebase-functions/v2/https");
const POLL_INTERVAL_MS = 1000;
const RETRY_INTERVAL_MS = 5000;
const MAX_REQUESTS_PER_CYCLE = 10;
const requestsRef = database.ref("sosRequests");
const retryTimes = new Map();
let running = false;
let processing = false;
let timer = null;
function sameRequest(current, original) {
    return Boolean(
        current &&
        original &&
        current.status === "pending" &&
        current.requestId === original.requestId &&
        current.type === original.type &&
        current.createdAt === original.createdAt &&
        current.authTime === original.authTime
    );
}
function isPermanentError(error) {
    return error instanceof HttpsError &&
        [
            "invalid-argument",
            "unauthenticated",
            "permission-denied",
            "failed-precondition",
            "resource-exhausted",
            "not-found"
        ].includes(error.code);
}
function getErrorResponse(error) {
    const response = {
        success: false,
        code: error.code,
        message: error.message
    };
    const retryAfterSeconds = error.details?.retryAfterSeconds;
    if (
        Number.isSafeInteger(retryAfterSeconds) &&
        retryAfterSeconds > 0
    ) {
        response.retryAfterSeconds = retryAfterSeconds;
    }
    return response;
}
async function completeRequest(uid, request, status, response) {
    const result = await requestsRef.child(uid).transaction(
        current => {
            if (!sameRequest(current, request)) {
                return;
            }
            return {
                requestId: request.requestId,
                type: request.type,
                createdAt: request.createdAt,
                authTime: request.authTime,
                status,
                completedAt: Date.now(),
                response
            };
        },
        undefined,
        false
    );
    return result.committed;
}
async function processRequest(uid, request) {
    if (
        !validKey(uid) ||
        !request ||
        !validKey(request.requestId) ||
        request.status !== "pending"
    ) {
        return;
    }
    const retryKey = `${uid}:${request.requestId}`;
    if ((retryTimes.get(retryKey) || 0) > Date.now()) {
        return;
    }
    try {
        const latest = (await requestsRef.child(uid).get()).val();
        if (!sameRequest(latest, request)) {
            retryTimes.delete(retryKey);
            return;
        }
        let response;
        try {
            response = await createSos(uid, latest);
        } catch (error) {
            if (!isPermanentError(error)) {
                throw error;
            }
            await completeRequest(
                uid,
                latest,
                "failed",
                getErrorResponse(error)
            );
            retryTimes.delete(retryKey);
            return;
        }
        if (
            response?.success !== true ||
            !validKey(response.eventId)
        ) {
            throw new Error("Invalid SOS creation response");
        }
        await completeRequest(
            uid,
            latest,
            "completed",
            {
                success: true,
                eventId: response.eventId,
                reused: response.reused === true
            }
        );
        retryTimes.delete(retryKey);
    } catch (error) {
        retryTimes.set(
            retryKey,
            Date.now() + RETRY_INTERVAL_MS
        );
        console.error("SOS request processing failed; retry scheduled");
    }
}
async function processPendingRequests() {
    if (!running || processing) {
        return;
    }
    processing = true;
    try {
        const snapshot = await requestsRef.get();
        const requests = Object.entries(snapshot.val() || {})
            .filter(([uid, request]) =>
                validKey(uid) &&
                validKey(request?.requestId) &&
                request?.status === "pending"
            );
        const pendingKeys = new Set(
            requests.map(([uid, request]) =>
                `${uid}:${request.requestId}`
            )
        );
        for (const key of retryTimes.keys()) {
            if (!pendingKeys.has(key)) {
                retryTimes.delete(key);
            }
        }
        const now = Date.now();
        const eligible = requests
            .filter(([uid, request]) =>
                (retryTimes.get(`${uid}:${request.requestId}`) || 0) <= now
            )
            .sort((a, b) =>
                (a[1].createdAt || 0) -
                (b[1].createdAt || 0)
            )
            .slice(0, MAX_REQUESTS_PER_CYCLE);
        for (const [uid, request] of eligible) {
            if (!running) {
                break;
            }
            await processRequest(uid, request);
        }
    } catch (error) {
        console.error("Unable to read pending SOS requests");
    } finally {
        processing = false;
        if (running) {
            timer = setTimeout(
                processPendingRequests,
                POLL_INTERVAL_MS
            );
        }
    }
}
function startRequestProcessor() {
    if (running) {
        return;
    }
    if (process.env.GLIMPSE_STAGING_SOS_ENABLED !== "true") {
        throw new Error("Staging SOS processing is disabled");
    }
    running = true;
    console.log("Staging SOS request processor started");
    void processPendingRequests();
}
async function stopRequestProcessor() {
    running = false;
    if (timer) {
        clearTimeout(timer);
        timer = null;
    }
    while (processing) {
        await new Promise(resolve => setTimeout(resolve, 100));
    }
    retryTimes.clear();
    console.log("Staging SOS request processor stopped");
}
module.exports = {
    startRequestProcessor,
    stopRequestProcessor
};