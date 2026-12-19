// Helpers of the MS-03 load tests.
export function env(name, fallback) {
  const value = __ENV[name] || fallback;
  if (value === undefined) {
    throw new Error(`${name} is required`);
  }
  return value;
}

// RFC 4122 version 4 id, enough for Idempotency-Key and ids of the load tests.
export function uuid() {
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
  });
}
