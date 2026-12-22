// Stands for MS-17 in the functional and load tests of MS-01, like the JWKS endpoint of the JUnit
// integration tests: a new ES256 key per run and tokens with the claims MS-17 issues. Local use only.
//
//   node token-issuer.mjs <port>
//   GET /jwks
//   GET /token?role=BOARD&fn=COMPLIANCE&sub=<uuid>&mid=<uuid>&ttl=<seconds>
import { generateKeyPairSync, randomUUID, sign } from "node:crypto";
import { createServer } from "node:http";

const port = Number(process.argv[2] ?? 9899);
const issuer = process.env.IDENTITY_ISSUER ?? "http://token-issuer.test/auth";
const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "prime256v1" });
const jwks = {
  keys: [{ ...publicKey.export({ format: "jwk" }), kid: "test", alg: "ES256", use: "sig" }],
};

const encode = (value) => Buffer.from(JSON.stringify(value)).toString("base64url");

function token(query) {
  const now = Math.floor(Date.now() / 1000);
  const claims = {
    iss: issuer,
    aud: "solidaria-api",
    sub: query.get("sub") ?? randomUUID(),
    iat: now,
    exp: now + Number(query.get("ttl") ?? 900),
    sid: randomUUID(),
    roles: query.getAll("role"),
    ...(query.has("fn") && { fn: query.getAll("fn") }),
    ...(query.has("mid") && { mid: query.get("mid") }),
    ...(query.has("scope") && { scope: query.get("scope") }),
  };
  const content = `${encode({ alg: "ES256", kid: "test", typ: "JWT" })}.${encode(claims)}`;
  const signature = sign("sha256", Buffer.from(content), {
    key: privateKey,
    dsaEncoding: "ieee-p1363",
  });
  return `${content}.${signature.toString("base64url")}`;
}

createServer((request, response) => {
  const url = new URL(request.url, "http://localhost");
  if (url.pathname === "/jwks") {
    response.writeHead(200, { "Content-Type": "application/json" }).end(JSON.stringify(jwks));
  } else if (url.pathname === "/token") {
    response.writeHead(200, { "Content-Type": "text/plain" }).end(token(url.searchParams));
  } else {
    response.writeHead(404).end();
  }
}).listen(port, "127.0.0.1");
