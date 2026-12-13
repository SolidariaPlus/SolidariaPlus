// MS-02 smart-kyc-onboarding-service baseline (KAN-126): kycFile and documentDownload reads, plus an
// optional openKycFile write scenario.
//
//   k6 run -e BASE_URL=http://localhost:8082 -e GRAPHQL_PATH=/graphql \
//          -e TOKEN=<teller access token> -e KYC_FILE_ID=<id> -e DOCUMENT_ID=<id> \
//          tests/load/smart-kyc-onboarding.js
//
// TOKEN must belong to a TELLER (BOARD can read but not open files). In QA the path defaults to the
// API Gateway route and needs ORIGIN_VERIFY. Reads use an existing file: KYC_FILE_ID and DOCUMENT_ID.
// WRITE=1 also runs openKycFile with a fresh member per call (creates data: QA only, never Production).
// documentDownload writes one AccessRecord + AuditRecord per call, so it runs at DOWNLOAD_RATE only.
// Quick check: RATE=5 DURATION=1m. Variables: RATE, DURATION, VUS, MAX_VUS, P95_MS, WRITE_RATE, DOWNLOAD_RATE.
import { check } from "k6";
import http from "k6/http";
import { edgeHeaders, env } from "./lib/common.js";

const duration = env("DURATION", "667s");
const p95 = env("P95_MS", "300");
const write = env("WRITE", "0") === "1";

function scenario(exec, rate) {
  return {
    executor: "constant-arrival-rate",
    exec,
    rate: Number(rate),
    timeUnit: "1s",
    duration,
    preAllocatedVUs: Number(env("VUS", "20")),
    maxVUs: Number(env("MAX_VUS", "200")),
  };
}

const scenarios = {
  read_file: scenario("readFile", env("RATE", "100")),
  download: scenario("download", env("DOWNLOAD_RATE", "10")),
};
const thresholds = {
  http_req_failed: ["rate<0.01"],
  checks: ["rate>0.99"],
  "http_req_duration{endpoint:kycFile}": [`p(95)<=${p95}`],
  "http_req_duration{endpoint:documentDownload}": [`p(95)<=${env("DOWNLOAD_P95_MS", "500")}`],
};
if (write) {
  scenarios.open_file = scenario("openFile", env("WRITE_RATE", "5"));
  thresholds["http_req_duration{endpoint:openKycFile}"] = [`p(95)<=${env("WRITE_P95_MS", "500")}`];
}
export const options = { scenarios, thresholds };

const url = `${env("BASE_URL")}${env("GRAPHQL_PATH", "/api/membership/smart-kyc-onboarding/graphql")}`;

function call(query, variables, endpoint) {
  return http.post(url, JSON.stringify({ query, variables }), {
    headers: edgeHeaders({
      "Content-Type": "application/json",
      Authorization: `Bearer ${env("TOKEN")}`,
    }),
    tags: { endpoint },
  });
}

// UUIDv7: 48-bit millisecond timestamp, version 7, variant 10.
function uuid7() {
  const hex = (n, len) => n.toString(16).padStart(len, "0");
  const rnd = (len) =>
    Array.from({ length: len }, () => Math.floor(Math.random() * 16).toString(16)).join("");
  const ts = hex(Date.now(), 12);
  const variant = "89ab"[Math.floor(Math.random() * 4)];
  return `${ts.slice(0, 8)}-${ts.slice(8)}-7${rnd(3)}-${variant}${rnd(3)}-${rnd(12)}`;
}

// Fails before the load starts if the token or the ids do not work.
export function setup() {
  const response = call(
    "query($id: UUID!) { kycFile(kycFileId: $id) { kycFileId } }",
    { id: env("KYC_FILE_ID") },
    "setup",
  );
  if (response.status !== 200 || response.json("data.kycFile.kycFileId") === undefined) {
    throw new Error(`Setup failed: ${response.status} ${response.body}`);
  }
}

export function readFile() {
  const response = call(
    "query($id: UUID!) { kycFile(kycFileId: $id) { kycFileId status documents { documentId status } } }",
    { id: env("KYC_FILE_ID") },
    "kycFile",
  );
  check(response, {
    "returns the file": (r) => r.status === 200 && r.json("data.kycFile.kycFileId") !== undefined,
  });
}

export function download() {
  const response = call(
    "query($id: UUID!) { documentDownload(documentId: $id) { downloadUrl expiresAt } }",
    { id: env("DOCUMENT_ID") },
    "documentDownload",
  );
  check(response, {
    "returns a presigned URL": (r) =>
      r.status === 200 &&
      String(r.json("data.documentDownload.downloadUrl")).includes("X-Amz-Expires="),
  });
}

export function openFile() {
  const response = call(
    "mutation($i: OpenKycFileInput!) { openKycFile(input: $i) { kycFileId documents { documentId } } }",
    { i: { memberId: uuid7(), extractionMode: "MANUAL" } },
    "openKycFile",
  );
  check(response, {
    "opens the file with four slots": (r) =>
      r.status === 200 && (r.json("data.openKycFile.documents") || []).length === 4,
  });
}
