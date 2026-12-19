import { startFakeGateway } from "./fake-gateway";

// Without BASE_URL the tests run against the dev server and a fake gateway.
export default async function globalSetup() {
  if (process.env["BASE_URL"]) {
    return undefined;
  }
  const gateway = await startFakeGateway();
  return () => gateway.close();
}
