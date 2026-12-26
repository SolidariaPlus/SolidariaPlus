// Access tokens of MS-17 on localhost, without a browser (authorization code with PKCE; staff add TOTP).
// Prints the access token. An enrolled staff member passes the code of their authenticator app in TOTP_CODE.
// TOTP_ENROL=true (tests on a new database) enrols one without it; the secret is never stored or printed.
//
//   node sign-in.mjs staff <user>                          STAFF_LOCAL_PASSWORD
//   node sign-in.mjs member <member number> <password>
//   node sign-in.mjs activate <member number> <code> <password>
import { createHash, createHmac, randomBytes } from "node:crypto";

const BASE = process.env.IDENTITY_URL ?? "http://localhost:8097/auth";
const REDIRECT = "http://localhost:5173/callback";
let session = "";

async function request(url, form) {
  const response = await fetch(new URL(url, BASE), {
    method: form ? "POST" : "GET",
    redirect: "manual",
    headers: { Accept: "text/html", ...(session && { Cookie: session }) },
    body: form && new URLSearchParams(form),
  });
  const cookie = response.headers.getSetCookie().find((value) => value.startsWith("JSESSIONID="));
  if (cookie) session = cookie.split(";")[0];
  return { status: response.status, location: response.headers.get("location") ?? "", response };
}

async function page(path) {
  const html = await (await request(`${BASE}${path}`)).response.text();
  const csrf = html.match(/(?:name="_csrf"\s+value|data-csrf-token)="([^"]+)"/);
  if (!csrf) throw new Error(`${path} has no CSRF token`);
  return { html, _csrf: csrf[1] };
}

function totp(secret) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  const bits = [...secret.replace(/=+$/, "")]
    .map((symbol) => alphabet.indexOf(symbol).toString(2).padStart(5, "0"))
    .join("");
  const key = Buffer.from(bits.match(/.{8}/g).map((byte) => parseInt(byte, 2)));
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(Date.now() / 30000)));
  const hash = createHmac("sha1", key).update(counter).digest();
  const offset = hash.at(-1) & 0x0f;
  return String((hash.readUInt32BE(offset) & 0x7fffffff) % 1_000_000).padStart(6, "0");
}

async function signIn(username, password) {
  const verifier = randomBytes(32).toString("base64url");
  const query = new URLSearchParams({
    response_type: "code",
    client_id: "solidaria-web",
    redirect_uri: REDIRECT,
    scope: "openid offline_access",
    state: randomBytes(16).toString("base64url"),
    code_challenge: createHash("sha256").update(verifier).digest("base64url"),
    code_challenge_method: "S256",
  });
  await request(`${BASE}/oauth2/authorize?${query}`);
  const login = await page("/login");
  let next = (await request(`${BASE}/login`, { username, password, _csrf: login._csrf })).location;
  if (next.includes("/mfa")) {
    const mfa = await page("/mfa");
    const enrolment = mfa.html.match(/<code>([A-Z2-7]+)<\/code>/)?.[1];
    if (enrolment && process.env.TOTP_ENROL !== "true") {
      throw new Error(`${username} has no authenticator: enrol it at ${BASE}/login`);
    }
    const otp = enrolment ? totp(enrolment) : process.env.TOTP_CODE;
    if (!otp) throw new Error(`Set TOTP_CODE to the code of the authenticator of ${username}`);
    next = (await request(`${BASE}/mfa`, { otp, _csrf: mfa._csrf })).location;
  }
  if (!next.includes("/oauth2/authorize"))
    throw new Error(`Sign-in of ${username} rejected: ${next}`);
  const code = new URL((await request(next)).location).searchParams.get("code");
  const tokens = await request(`${BASE}/oauth2/token`, {
    grant_type: "authorization_code",
    code,
    redirect_uri: REDIRECT,
    client_id: "solidaria-web",
    code_verifier: verifier,
  });
  return (await tokens.response.json()).access_token;
}

async function activate(memberNumber, activationCode, newPassword) {
  const { _csrf } = await page("/activate");
  const result = await request(`${BASE}/activate`, {
    memberNumber,
    activationCode,
    newPassword,
    _csrf,
  });
  if (!result.location.includes("activated"))
    throw new Error(`Activation rejected: ${result.status}`);
}

const [command, user, ...rest] = process.argv.slice(2);
if (command === "staff") {
  console.log(await signIn(user, process.env.STAFF_LOCAL_PASSWORD ?? "local-staff-password"));
} else if (command === "member") {
  console.log(await signIn(user, rest[0]));
} else if (command === "activate") {
  await activate(user, rest[0], rest[1]);
} else {
  console.error("Usage: node sign-in.mjs staff|member|activate ...");
  process.exit(1);
}
