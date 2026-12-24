export interface DesktopEnvironment {
  readonly name: "dev" | "qa" | "prod";
  readonly productName: string;
  readonly appId: string;
  readonly config: {
    readonly issuer: string;
    readonly apiEndpoint: string;
    readonly savingsApiEndpoint: string;
    readonly clientId: string;
    readonly redirectUri: string;
  };
}

export function resolveEnvironment(env?: Record<string, string | undefined>): DesktopEnvironment;
