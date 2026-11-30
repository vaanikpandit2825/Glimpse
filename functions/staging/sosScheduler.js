"use strict";
const { randomUUID } = require("node:crypto");
const { database } = require("./firebase");
const { validKey } = require("./createSos");
const {
    getActiveEvent,
    sendSosNotificationStage
} = require("./sosNotifications");
const POLL_INTERVAL_MS = 1000;
const RETRY_DELAY_MS = 5000;
const LEASE_DURATION_MS = 120000;
const MAX_ESCALATION_AGE_MS = 15 * 60 * 1000;
const FIRST_WAIT_MS = 30000;
const SECOND_WAIT_MS = 30000;
let running = false;
let processing = false;
let timer = null;
function getStateRef(senderUid, eventId) {
    return database.ref(
        `sosEscalationState/${senderUid}/${eventId}`
    );
}
function isEnabled() {
    return process.env.GLIMPSE_STAGING_SOS_ENABLED === "true" &&
        process.env.GLIMPSE_STAGING_PUSH_ENABLED === "true";
}
async function initializeEscalation(senderUid, eventId) {
    const ref = getStateRef(senderUid, eventId);
    await ref.transaction(
        current => {
            if (current) {
                return;
            }
            const now = Date.now();
            return {
                status: "pending",
                nextStage: 1,
                nextRunAt: now,
                createdAt: now,
                updatedAt: now
            };
        },
        undefined,
        false
    );
}
async function claimStage(senderUid, eventId, stage) {
    const ref = getStateRef(senderUid, eventId);
    const leaseId = randomUUID();
    const result = await ref.transaction(
        current => {
            const now = Date.now();
            if (
                !current ||
                current.nextStage !== stage ||
                !["pending", "processing"].includes(current.status) ||
                current.nextRunAt > now ||
                (
                    current.status === "processing" &&
                    current.leaseUntil > now
                )
            ) {
                return;
            }
            return {
                ...current,
                status: "processing",
                leaseId,
                leaseUntil: now + LEASE_DURATION_MS,
                updatedAt: now
            };
        },
        undefined,
        false
    );
    return result.committed ? leaseId : null;
}
async function completeStage(
    senderUid,
    eventId,
    stage,
    leaseId
) {
    const ref = getStateRef(senderUid, eventId);
    const result = await ref.transaction(
        current => {
            const now = Date.now();
            if (
                !current ||
                current.status !== "processing" ||
                current.nextStage !== stage ||
                current.leaseId !== leaseId ||
                current.leaseUntil <= now
            ) {
                return;
            }
            if (stage === 3) {
                return {
                    ...current,
                    status: "awaiting_calls",
                    nextStage: 3,
                    nextRunAt: now,
                    callsReadyAt: now,
                    lastCompletedStage: 2,
                    leaseId: null,
                    leaseUntil: null,
                    updatedAt: now
                };
            }
            const delay = stage === 1
                ? FIRST_WAIT_MS
                : SECOND_WAIT_MS;
            return {
                ...current,
                status: "pending",
                nextStage: stage + 1,
                lastCompletedStage: stage,
                nextRunAt: now + delay,
                leaseId: null,
                leaseUntil: null,
                updatedAt: now
            };
        },
        undefined,
        false
    );
    return result.committed;
}
async function releaseStage(
    senderUid,
    eventId,
    leaseId
) {
    const ref = getStateRef(senderUid, eventId);
    await ref.transaction(
        current => {
            if (
                !current ||
                current.status !== "processing" ||
                current.leaseId !== leaseId
            ) {
                return;
            }
            return {
                ...current,
                status: "pending",
                nextRunAt: Date.now() + RETRY_DELAY_MS,
                leaseId: null,
                leaseUntil: null,
                updatedAt: Date.now()
            };
        },
        undefined,
        false
    );
}
async function stopEscalation(senderUid, eventId) {
    if (!validKey(senderUid) || !validKey(eventId)) {
        return;
    }
    const ref = getStateRef(senderUid, eventId);
    await ref.transaction(
        current => {
            if (!current || current.status === "stopped") {
                return;
            }
            return {
                ...current,
                status: "stopped",
                nextRunAt: 0,
                leaseId: null,
                leaseUntil: null,
                updatedAt: Date.now()
            };
        },
        undefined,
        false
    );
}
async function processStage(
    senderUid,
    eventId,
    stage
) {
    if (!isEnabled() || ![1, 2, 3].includes(stage)) {
        return;
    }
    if (!(await getActiveEvent(senderUid, eventId))) {
        await stopEscalation(senderUid, eventId);
        return;
    }
    const leaseId = await claimStage(
        senderUid,
        eventId,
        stage
    );
    if (!leaseId) {
        return;
    }
    try {
        if (!(await getActiveEvent(senderUid, eventId))) {
            await stopEscalation(senderUid, eventId);
            return;
        }
        if (stage === 1 || stage === 2) {
            await sendSosNotificationStage(
                senderUid,
                eventId,
                stage,
                "SOS"
            );
        }
        if (!(await getActiveEvent(senderUid, eventId))) {
            await stopEscalation(senderUid, eventId);
            return;
        }
        await completeStage(
            senderUid,
            eventId,
            stage,
            leaseId
        );
    } catch (error) {
        await releaseStage(
            senderUid,
            eventId,
            leaseId
        );
        console.error("SOS escalation stage will be retried");
    }
}
async function processEmergency(senderUid, eventId, event) {
    if (
        !validKey(senderUid) ||
        !validKey(eventId) ||
        !event ||
        event.id !== eventId ||
        event.userUid !== senderUid
    ) {
        return;
    }
    const ref = getStateRef(senderUid, eventId);
    let state = (await ref.get()).val();
    const age = Date.now() - event.createdAt;
    if (
        event.status !== "active" ||
        !Number.isSafeInteger(event.createdAt) ||
        age < 0 ||
        age > MAX_ESCALATION_AGE_MS
    ) {
        if (state && state.status !== "stopped") {
            await stopEscalation(senderUid, eventId);
        }
        return;
    }
    if (!(await getActiveEvent(senderUid, eventId))) {
        if (state && state.status !== "stopped") {
            await stopEscalation(senderUid, eventId);
        }
        return;
    }
    if (!state) {
        await initializeEscalation(senderUid, eventId);
        state = (await ref.get()).val();
    }
    if (
        !state ||
        ![1, 2, 3].includes(state.nextStage) ||
        !["pending", "processing"].includes(state.status)
    ) {
        return;
    }
    const now = Date.now();
    if (
        state.nextRunAt > now ||
        (
            state.status === "processing" &&
            state.leaseUntil > now
        )
    ) {
        return;
    }
    await processStage(
        senderUid,
        eventId,
        state.nextStage
    );
}
async function processEmergencies() {
    if (!running || processing) {
        return;
    }
    processing = true;
    try {
        if (!isEnabled()) {
            return;
        }
        const snapshot = await database.ref("sosEvents").get();
        const emergencies = [];
        for (
            const [senderUid, events]
            of Object.entries(snapshot.val() || {})
        ) {
            if (!validKey(senderUid)) {
                continue;
            }
            for (
                const [eventId, event]
                of Object.entries(events || {})
            ) {
                if (!validKey(eventId)) {
                    continue;
                }
                emergencies.push({
                    senderUid,
                    eventId,
                    event
                });
            }
        }
        emergencies.sort(
            (a, b) =>
                (b.event?.createdAt || 0) -
                (a.event?.createdAt || 0)
        );
        for (const item of emergencies) {
            if (!running || !isEnabled()) {
                break;
            }
            try {
                await processEmergency(
                    item.senderUid,
                    item.eventId,
                    item.event
                );
            } catch (error) {
                console.error("Unable to process SOS escalation");
            }
        }
    } catch (error) {
        console.error("SOS scheduler cycle failed");
    } finally {
        processing = false;
        if (running) {
            timer = setTimeout(
                processEmergencies,
                POLL_INTERVAL_MS
            );
        }
    }
}
function startSosScheduler() {
    if (running) {
        return;
    }
    if (!isEnabled()) {
        throw new Error("Staging SOS escalation is disabled");
    }
    running = true;
    console.log("Staging SOS scheduler started");
    void processEmergencies();
}
async function stopSosScheduler() {
    running = false;
    if (timer) {
        clearTimeout(timer);
        timer = null;
    }
    while (processing) {
        await new Promise(resolve => setTimeout(resolve, 100));
    }
    console.log("Staging SOS scheduler stopped");
}
module.exports = {
    startSosScheduler,
    stopSosScheduler,
    stopEscalation
};