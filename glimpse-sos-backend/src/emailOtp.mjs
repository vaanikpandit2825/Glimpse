const encoder = new TextEncoder();
const decoder = new TextDecoder();
const TTL_MS = 300000;
const COOLDOWN_MS = 60000;
const MAX_ATTEMPTS = 5;
const MAX_DAILY_USER = 5;
const MAX_DAILY_EMAIL = 5;
const MAX_DAILY_GLOBAL = 200;

const hex = bytes => Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2, "0")).join("");
const unhex = value => Uint8Array.from(value.match(/../g) || [], byte => parseInt(byte, 16));
const result = (status, body) => ({ status, body });
const dayOf = now => new Date(now).toISOString().slice(0, 10);
const validUid = uid => typeof uid === "string" && /^[A-Za-z0-9_-]{1,128}$/.test(uid);
const validEmail = email => typeof email === "string" && email.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);
const normalizedEmail = email => email.trim().toLowerCase();

const safeProviderReasons = new Set([
  "PERMISSION_DENIED", "UNAUTHENTICATED", "INVALID_ARGUMENT", "RESOURCE_EXHAUSTED",
  "FAILED_PRECONDITION", "INTERNAL", "NOT_FOUND", "UNAVAILABLE", "SERVICE_DISABLED",
  "API_KEY_INVALID", "API_KEY_SERVICE_BLOCKED", "CONFIGURATION_NOT_FOUND",
  "OPERATION_NOT_ALLOWED", "EMAIL_NOT_FOUND", "INVALID_EMAIL", "INVALID_ID_TOKEN",
  "USER_DISABLED", "INVALID_OOB_CODE", "EXPIRED_OOB_CODE", "PROJECT_NOT_FOUND",
  "TOO_MANY_ATTEMPTS_TRY_LATER", "INSUFFICIENT_PERMISSION",
  "invalid_grant", "invalid_scope", "unauthorized_client", "invalid_client",
  "unauthorized", "invalid_parameter", "missing_parameter", "permission_denied",
  "not_enough_credits", "document_not_found", "account_under_validation",
  "method_not_allowed", "out_of_range", "duplicate_parameter"
]);

export function otpTrace(step, status, reason) {
  const fields = { step };
  if (Number.isInteger(status)) fields.httpStatus = status;
  if (safeProviderReasons.has(reason)) fields.reason = reason;
  console.log("[GLIMPSE_OTP]", JSON.stringify(fields));
}

export async function otpHttp(step, response) {
  let reason;
  if (!response.ok) {
    try {
      const body = await response.json();
      const candidates = [
        body?.code, body?.error?.status,
        typeof body?.error?.message === "string" ? body.error.message.split(/[:\\s]/, 1)[0] : null,
        typeof body?.error === "string" ? body.error : null,
        ...(Array.isArray(body?.error?.details) ? body.error.details.map(item => item?.reason) : [])
      ];
      reason = candidates.find(candidate => safeProviderReasons.has(candidate));
    } catch {}
  }
  otpTrace(step, response.status, reason);
}

function randomOtp() {
  const sample = new Uint32Array(1);
  const limit = Math.floor(4294967296 / 1000000) * 1000000;
  do { crypto.getRandomValues(sample); } while (sample[0] >= limit);
  return String(sample[0] % 1000000).padStart(6, "0");
}

function constantEqual(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let difference = 0;
  for (let i = 0; i < a.length; i++) difference |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return difference === 0;
}

export function otpConfigured(env) {
  return env.GLIMPSE_ENV === "staging" &&
    env.EMAIL_OTP_ENABLED === "true" &&
    /^[0-9a-fA-F]{64}$/.test(env.EMAIL_OTP_SECRET || "") &&
    typeof env.BREVO_API_KEY === "string" && env.BREVO_API_KEY.length > 0 &&
    validEmail(env.EMAIL_OTP_SENDER);
}

export function createEmailOtpService({env, projectId, databaseUrl, accessToken, fetcher = fetch, now = Date.now}) {
  if (!otpConfigured(env) || projectId !== "glimpse-staging-28022505") throw new Error("OTP not configured");
  const master = unhex(env.EMAIL_OTP_SECRET);
  const hmacKey = crypto.subtle.importKey("raw", master, {name:"HMAC", hash:"SHA-256"}, false, ["sign"]);
  const aesKey = (async () => {
    const material = new Uint8Array(master.length + 3);
    material.set(master);
    material.set(encoder.encode("enc"), master.length);
    const derived = await crypto.subtle.digest("SHA-256", material);
    return crypto.subtle.importKey("raw", derived, "AES-GCM", false, ["encrypt","decrypt"]);
  })();
  const mac = async value => hex(await crypto.subtle.sign("HMAC", await hmacKey, encoder.encode(value)));
  const bind = (uid, emailHash, id) => JSON.stringify([projectId, uid, emailHash, id]);
  const codeHash = (uid, emailHash, id, otp) => mac(JSON.stringify(["otp", bind(uid,emailHash,id),otp]));
  async function seal(code, associated) {
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const encrypted = await crypto.subtle.encrypt({name:"AES-GCM",iv,additionalData:encoder.encode(associated)},await aesKey,encoder.encode(code));
    return {iv:hex(iv),data:hex(encrypted)};
  }
  async function openSealed(value, associated) {
    const decrypted = await crypto.subtle.decrypt({name:"AES-GCM",iv:unhex(value.iv),additionalData:encoder.encode(associated)},await aesKey,unhex(value.data));
    return decoder.decode(decrypted);
  }

  async function read(path) {
    const response = await fetcher(`${databaseUrl}/${path}.json`, {
      headers: {Authorization:`Bearer ${accessToken}`,"X-Firebase-ETag":"true"},
    });
    if (!response.ok) {
      await otpHttp("rtdb_read_failed", response);
      throw new Error("OTP state unavailable");
    }
    const etag = response.headers.get("etag");
    if (!etag) {
      otpTrace("rtdb_etag_missing");
      throw new Error("OTP state version unavailable");
    }
    return {value:await response.json(),etag};
  }

  async function compareSet(path,etag,value) {
    const response = await fetcher(`${databaseUrl}/${path}.json`, {
      method:"PUT",
      headers:{Authorization:`Bearer ${accessToken}`,"If-Match":etag,"Content-Type":"application/json"},
      body:JSON.stringify(value),
    });
    if (response.status === 412) return false;
    if (!response.ok) {
      await otpHttp("rtdb_write_failed", response);
      throw new Error("OTP state write failed");
    }
    return true;
  }

  async function quota(path, limit, day) {
    for (let retry=0;retry<8;retry++) {
      const current = await read(path);
      const count = current.value?.day === day ? Number(current.value.count || 0) : 0;
      if (count >= limit) return false;
      if (await compareSet(path,current.etag,{day,count:count+1})) return true;
    }
    return false;
  }

  async function changeChallenge(path,id,transform) {
    for (let retry=0;retry<8;retry++) {
      const current = await read(path);
      if (current.value?.id !== id) return false;
      const next = transform(current.value);
      if (next === null) return false;
      if (await compareSet(path,current.etag,next)) return true;
    }
    return false;
  }

  async function firebaseAction(email) {
    const response = await fetcher(`https://identitytoolkit.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/accounts:sendOobCode`, {
      method:"POST",
      headers:{Authorization:`Bearer ${accessToken}`,"Content-Type":"application/json"},
      body:JSON.stringify({requestType:"VERIFY_EMAIL",email,returnOobLink:true}),
      signal:AbortSignal.timeout(15000),
    });
    await otpHttp("firebase_oob_response", response);
    if (!response.ok) throw new Error("Firebase verification code could not be created");
    const data = await response.json();
    const oobCode = data.oobCode || (data.oobLink ? new URL(data.oobLink).searchParams.get("oobCode") : null);
    if (typeof oobCode !== "string" || !oobCode || oobCode.length > 4096) {
      otpTrace("firebase_oob_missing");
      throw new Error("Firebase verification code missing");
    }
    return oobCode;
  }

  async function sendEmail(email,otp) {
    const response = await fetcher("https://api.brevo.com/v3/smtp/email", {
      method:"POST",
      headers:{"api-key":env.BREVO_API_KEY,"Content-Type":"application/json",Accept:"application/json"},
      body:JSON.stringify({
        sender:{name:"GLIMPSE",email:env.EMAIL_OTP_SENDER},
        to:[{email}],
        subject:"Your GLIMPSE verification code",
        textContent:`Your GLIMPSE verification code is ${otp}. It expires in 5 minutes. Do not share this code. If you did not request it, ignore this email.`,
        htmlContent:`<html><body><h2>Verify your GLIMPSE account</h2><p>Your verification code:</p><p style="font-size:32px;font-weight:bold;letter-spacing:6px">${otp}</p><p>Expires in 5 minutes. Do not share this code.</p><p>If you did not request it, ignore this email.</p></body></html>`,
      }),
      signal:AbortSignal.timeout(15000),
    });
    await otpHttp("brevo_send_response", response);
    if (!response.ok) throw new Error("Email delivery was not confirmed");
  }

  async function send(user) {
    if (!validUid(user.localId) || !validEmail(user.email)) return result(400,{error:"A valid signed-in email account is required."});
    if (user.emailVerified === true) return result(200,{verified:true});
    const uid = user.localId;
    const email = user.email;
    const emailHash = await mac(JSON.stringify(["email",normalizedEmail(email)]));
    const path = `emailOtpChallenges/${uid}`;
    const ts = now();
    const day = dayOf(ts);
    const id = crypto.randomUUID();
    let reserved = false;
    otpTrace("rtdb_reserve_start");
    for (let retry=0;retry<8;retry++) {
      const current = await read(path);
      const previous = current.value || {};
      const remaining = Number(previous.sentAt || 0) + COOLDOWN_MS - ts;
      if (remaining > 0) return result(429,{error:"Please wait before requesting another code.",retryAfterSeconds:Math.ceil(remaining/1000)});
      const count = previous.day === day ? Number(previous.sendCount || 0) : 0;
      if (count >= MAX_DAILY_USER) return result(429,{error:"Daily code limit reached. Try again tomorrow."});
      const next = {id,emailHash,day,sendCount:count+1,sentAt:ts,expiresAt:ts+TTL_MS,attempts:0,status:"sending"};
      if (await compareSet(path,current.etag,next)) { reserved=true; break; }
    }
    if (!reserved) return result(409,{error:"Another verification request is in progress. Try again shortly."});
    let phase = "quota";
    otpTrace("rtdb_reserve_ok");
    try {
      if (!await quota(`emailOtpQuotas/email/${emailHash}`,MAX_DAILY_EMAIL,day) ||
          !await quota("emailOtpQuotas/global",MAX_DAILY_GLOBAL,day)) {
        await changeChallenge(path,id,s=>({...s,status:"locked"}));
        return result(429,{error:"Daily verification email limit reached. Try again tomorrow."});
      }
      phase = "firebase_oob";
      otpTrace("firebase_oob_start");
      const otp = randomOtp();
      const firebaseCode = await firebaseAction(email);
      phase = "challenge_activation";
      const encrypted = await seal(firebaseCode,bind(uid,emailHash,id));
      const digest = await codeHash(uid,emailHash,id,otp);
      const activated = await changeChallenge(path,id,s=>s.status==="sending" && s.expiresAt>now()?{...s,status:"active",digest,encrypted}:null);
      if (!activated) return result(409,{error:"This code was replaced. Request another code."});
      phase = "brevo_send";
      otpTrace("brevo_send_start");
      await sendEmail(email,otp);
      otpTrace("delivery_accepted");
      return result(200,{sent:true,expiresInSeconds:Math.max(0,Math.floor((ts+TTL_MS-now())/1000)),resendAfterSeconds:Math.max(0,Math.ceil((ts+COOLDOWN_MS-now())/1000))});
    } catch {
      otpTrace("send_failed_" + phase);
      return result(502,{error:"Unable to confirm email delivery. Check your inbox or try again after the cooldown."});
    }
  }

  async function verify(user,otp) {
    if (!validUid(user.localId) || !validEmail(user.email)) return result(400,{error:"A valid signed-in email account is required."});
    if (user.emailVerified === true) return result(200,{verified:true});
    if (typeof otp !== "string" || !/^\d{6}$/.test(otp)) return result(400,{error:"Enter a six-digit code."});
    const uid = user.localId;
    const emailHash = await mac(JSON.stringify(["email",normalizedEmail(user.email)]));
    const path = `emailOtpChallenges/${uid}`;
    for (let retry=0;retry<8;retry++) {
      const current = await read(path);
      const s = current.value;
      if (!s || s.status !== "active" || s.emailHash !== emailHash || s.expiresAt <= now() || s.attempts >= MAX_ATTEMPTS) {
        return result(400,{error:"Code expired, unavailable, or attempts exhausted. Request a new code."});
      }
      const expected = await codeHash(uid,emailHash,s.id,otp);
      const correct = constantEqual(s.digest,expected);
      const attempts = s.attempts+1;
      let next;
      if (correct || attempts >= MAX_ATTEMPTS) {
        const {digest,encrypted,...rest} = s;
        next = {...rest,attempts,status:correct?"consumed":"locked"};
      } else {
        next = {...s,attempts};
      }
      if (!await compareSet(path,current.etag,next)) continue;
      if (!correct) return result(400,{error:"Incorrect verification code.",attemptsRemaining:MAX_ATTEMPTS-attempts});
      try {
        const firebaseCode = await openSealed(s.encrypted,bind(uid,emailHash,s.id));
        const response = await fetcher(`https://identitytoolkit.googleapis.com/v1/accounts:update?key=${encodeURIComponent(env.FIREBASE_WEB_API_KEY)}`,{
          method:"POST",
          headers:{"Content-Type":"application/json"},
          body:JSON.stringify({oobCode:firebaseCode}),
          signal:AbortSignal.timeout(15000),
        });
        await otpHttp("firebase_apply_response", response);
        if (!response.ok) throw new Error("Verification did not complete");
        const verified = await response.json();
        if (verified.localId !== uid || normalizedEmail(verified.email || "") !== normalizedEmail(user.email) ||
           (verified.emailVerified !== true && verified.emailVerified !== "true")) {
          throw new Error("Verification could not be confirmed");
        }
        return result(200,{verified:true});
      } catch {
        return result(502,{error:"Could not confirm email verification. Reopen the app or request another code."});
      }
    }
    return result(409,{error:"Another verification attempt is in progress. Try again."});
  }

  return {send,verify};
}
