// Signed Cloudinary uploads. The API secret never leaves the Worker; the app only receives a
// short-lived signature that is valid for one fixed public ID (one photo slot per user).

const NOT_SIGNED = ["file", "cloud_name", "resource_type", "api_key", "signature_algorithm"];

export function buildSignString(params, secret) {
  const body = Object.keys(params)
    .filter((k) => !NOT_SIGNED.includes(k) && params[k] !== undefined && params[k] !== "")
    .sort()
    .map((k) => `${k}=${params[k]}`)
    .join("&");
  return body + secret;
}

export async function sha256Hex(text) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export function photoUploadParams(uid, now) {
  return {
    allowed_formats: "jpg,jpeg,png,webp",
    overwrite: "true",
    public_id: `glimpse/profiles/${uid}`,
    timestamp: String(Math.floor(now / 1000)),
  };
}

export function signRateLimited(lastMs, now, windowMs = 30_000) {
  return Number.isFinite(lastMs) && lastMs > 0 && now - lastMs < windowMs;
}
