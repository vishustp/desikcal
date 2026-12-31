const FIREBASE_JWKS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

interface Jwk {
  kid: string;
  kty: string;
  alg?: string;
  n: string;
  e: string;
}

let cachedJwks: { keys: Jwk[]; expiresAt: number } | null = null;

function base64UrlToUint8Array(input: string): Uint8Array<ArrayBuffer> {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/");
  const padLength = (4 - (padded.length % 4)) % 4;
  const binary = atob(padded + "=".repeat(padLength));
  const bytes = new Uint8Array(new ArrayBuffer(binary.length));
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJsonSegment<T>(segment: string): T {
  const bytes = base64UrlToUint8Array(segment);
  return JSON.parse(new TextDecoder().decode(bytes)) as T;
}

async function getFirebaseJwks(forceRefresh = false): Promise<Jwk[]> {
  if (!forceRefresh && cachedJwks && cachedJwks.expiresAt > Date.now()) {
    return cachedJwks.keys;
  }
  const response = await fetch(FIREBASE_JWKS_URL);
  if (!response.ok) {
    throw new Error(`Failed to fetch Firebase JWKS: ${response.status}`);
  }
  const cacheControl = response.headers.get("cache-control") ?? "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const maxAgeMs = maxAgeMatch ? Number(maxAgeMatch[1]) * 1000 : 3600_000;
  const data = (await response.json()) as { keys: Jwk[] };
  cachedJwks = { keys: data.keys, expiresAt: Date.now() + maxAgeMs };
  return data.keys;
}

/**
 * Verifies a Firebase Auth ID token using Web Crypto RS256 and Google's public JWKS.
 * Works natively on Cloudflare Workers free tier with zero Firebase Admin SDK overhead.
 */
export async function verifyFirebaseIdToken(
  token: string,
  projectId: string
): Promise<string> {
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT");
  }
  const [headerSeg, payloadSeg, sigSeg] = parts;
  const header = decodeJsonSegment<{ alg?: string; kid?: string }>(headerSeg);
  const payload = decodeJsonSegment<{
    aud?: string;
    iss?: string;
    sub?: string;
    exp?: number;
    iat?: number;
  }>(payloadSeg);

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Invalid JWT algorithm or key ID");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (
    payload.aud !== projectId ||
    payload.iss !== `https://securetoken.google.com/${projectId}` ||
    !payload.sub ||
    typeof payload.exp !== "number" ||
    payload.exp <= nowSec
  ) {
    throw new Error("Invalid or expired Firebase ID token");
  }

  let keys = await getFirebaseJwks();
  let jwk = keys.find((k) => k.kid === header.kid);
  if (!jwk) {
    keys = await getFirebaseJwks(true);
    jwk = keys.find((k) => k.kid === header.kid);
  }
  if (!jwk) {
    throw new Error("Matching Firebase signing key not found");
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5",
    cryptoKey,
    base64UrlToUint8Array(sigSeg),
    new TextEncoder().encode(`${headerSeg}.${payloadSeg}`)
  );

  if (!valid) {
    throw new Error("Invalid JWT signature");
  }

  return payload.sub;
}
