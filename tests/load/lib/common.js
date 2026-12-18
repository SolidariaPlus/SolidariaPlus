// Shared settings of the load tests (ADR-103, KAN-98).
import http from "k6/http";

export function env(name, fallback) {
  const value = __ENV[name] || fallback;
  if (value === undefined) {
    throw new Error(`${name} is required`);
  }
  return value;
}

// 150 requests per second for 667 s are about 100 000 requests.
export function arrivalRate(thresholds) {
  return {
    scenarios: {
      load: {
        executor: "constant-arrival-rate",
        rate: Number(env("RATE", "150")),
        timeUnit: "1s",
        duration: env("DURATION", "667s"),
        preAllocatedVUs: Number(env("VUS", "50")),
        maxVUs: Number(env("MAX_VUS", "300")),
      },
    },
    thresholds: { http_req_failed: ["rate<0.01"], checks: ["rate>0.99"], ...thresholds },
  };
}

// The edge adds this header in front of the ALB; the public URL of the API needs it.
export function edgeHeaders(extra = {}) {
  const origin = __ENV.ORIGIN_VERIFY;
  return origin ? { ...extra, "X-Origin-Verify": origin } : extra;
}

export function get(url, tag, headers = {}) {
  return http.get(url, { headers: edgeHeaders(headers), tags: { endpoint: tag } });
}
