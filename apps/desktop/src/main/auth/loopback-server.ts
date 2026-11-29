import { createServer, IncomingMessage, Server, ServerResponse } from "node:http";
import { URL } from "node:url";
import { timingSafeEqual } from "node:crypto";
import type { AuthorizationTransaction } from "@solidariaplus/auth";

export interface LoopbackServerOptions {
  readonly expectedState: string;
  readonly transaction: AuthorizationTransaction;
  readonly tokenEndpoint: string;
  readonly clientId: string;
  readonly codeVerifier: string;
  readonly redirectUri: string;
}

export interface TokenResponse {
  readonly accessToken: string;
  readonly refreshToken?: string;
  readonly idToken?: string;
  readonly expiresIn: number;
  readonly tokenType: string;
  readonly scope: string;
}

export class LoopbackServer {
  private readonly server: Server;
  private readonly options: LoopbackServerOptions;
  private resolvePromise: (value: TokenResponse) => void;
  private rejectPromise: (error: Error) => void;
  private readonly promise: Promise<TokenResponse>;
  private port: number;

  constructor(options: LoopbackServerOptions) {
    this.options = options;
    this.server = createServer(this.handleRequest.bind(this));
    this.port = 0;
    this.resolvePromise = () => {};
    this.rejectPromise = () => {};
    this.promise = new Promise((resolve, reject) => {
      this.resolvePromise = resolve;
      this.rejectPromise = reject;
    });
  }

  async start(): Promise<number> {
    return new Promise((resolve, reject) => {
      this.server.listen(0, "127.0.0.1", () => {
        const address = this.server.address();
        if (address && typeof address === "object") {
          this.port = address.port;
          resolve(this.port);
        } else {
          reject(new Error("Failed to get loopback server port"));
        }
      });
      this.server.on("error", reject);
    });
  }

  getPort(): number {
    return this.port;
  }

  getRedirectUri(): string {
    return `http://127.0.0.1:${this.port}/callback`;
  }

  async waitForCallback(): Promise<TokenResponse> {
    return this.promise;
  }

  private async handleRequest(req: IncomingMessage, res: ServerResponse): Promise<void> {
    if (!req.url) {
      this.sendResponse(res, 400, "Bad Request", "Missing URL");
      this.rejectPromise(new Error("Missing URL in callback"));
      return;
    }

    const url = new URL(req.url, `http://127.0.0.1:${this.port}`);
    if (url.pathname !== "/callback") {
      this.sendResponse(res, 404, "Not Found", "Invalid callback path");
      this.rejectPromise(new Error("Invalid callback path"));
      return;
    }

    const state = url.searchParams.get("state");
    const code = url.searchParams.get("code");
    const error = url.searchParams.get("error");
    const errorDescription = url.searchParams.get("error_description");

    if (error) {
      this.sendResponse(res, 400, "Authorization Error", errorDescription ?? error);
      this.rejectPromise(new Error(`Authorization failed: ${error} - ${errorDescription ?? ""}`));
      this.shutdown();
      return;
    }

    if (!state || !code) {
      this.sendResponse(res, 400, "Bad Request", "Missing state or code parameter");
      this.rejectPromise(new Error("Missing state or code in callback"));
      this.shutdown();
      return;
    }

    if (!timingSafeEqual(Buffer.from(state), Buffer.from(this.options.expectedState))) {
      this.sendResponse(res, 400, "Invalid State", "State parameter does not match");
      this.rejectPromise(new Error("State mismatch in authorization response"));
      this.shutdown();
      return;
    }

    try {
      const tokens = await this.exchangeCodeForTokens(code);
      this.sendResponse(res, 200, "Success", this.getSuccessHtml());
      this.resolvePromise(tokens);
    } catch (err) {
      const message = err instanceof Error ? err.message : "Token exchange failed";
      this.sendResponse(res, 500, "Token Exchange Failed", message);
      this.rejectPromise(err instanceof Error ? err : new Error(message));
    } finally {
      this.shutdown();
    }
  }

  private async exchangeCodeForTokens(code: string): Promise<TokenResponse> {
    const params = new URLSearchParams({
      grant_type: "authorization_code",
      code,
      redirect_uri: this.options.redirectUri,
      code_verifier: this.options.codeVerifier,
      client_id: this.options.clientId,
    });

    const response = await fetch(this.options.tokenEndpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/x-www-form-urlencoded",
        Accept: "application/json",
      },
      body: params.toString(),
    });

    if (!response.ok) {
      const errorBody = await response.text().catch(() => "");
      throw new Error(
        `Token endpoint error: ${response.status} ${response.statusText} - ${errorBody}`,
      );
    }

    const data = (await response.json()) as Record<string, unknown>;

    return {
      accessToken: data.access_token as string,
      refreshToken: data.refresh_token as string | undefined,
      idToken: data.id_token as string | undefined,
      expiresIn: (data.expires_in as number) ?? 3600,
      tokenType: (data.token_type as string) ?? "Bearer",
      scope: (data.scope as string) ?? "",
    };
  }

  private sendResponse(res: ServerResponse, statusCode: number, title: string, body: string): void {
    res.writeHead(statusCode, { "Content-Type": "text/html; charset=utf-8" });
    res.end(this.getHtml(title, body));
  }

  private getHtml(title: string, body: string): string {
    return `<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${title} - SolidariaPlus</title>
  <style>
    body { font-family: system-ui, sans-serif; display: flex; align-items: center; justify-content: center; min-height: 100vh; margin: 0; background: #f5f5f5; }
    .card { background: white; padding: 2rem; border-radius: 8px; box-shadow: 0 2px 8px rgba(0,0,0,0.1); text-align: center; max-width: 400px; }
    h1 { margin: 0 0 1rem; color: #1a1a2e; }
    p { color: #4a4a6a; line-height: 1.5; }
    .success { color: #2e7d32; }
    .error { color: #c62828; }
  </style>
</head>
<body>
  <div class="card">
    <h1>${title}</h1>
    <p>${body}</p>
  </div>
</body>
</html>`;
  }

  private getSuccessHtml(): string {
    return `¡Inicio de sesión completado! Puedes cerrar esta ventana y volver a la aplicación.`;
  }

  private shutdown(): void {
    this.server.close();
  }
}

export function createLoopbackServer(
  transaction: AuthorizationTransaction,
  tokenEndpoint: string,
  clientId: string,
  redirectUri: string,
): LoopbackServer {
  return new LoopbackServer({
    expectedState: transaction.state,
    transaction,
    tokenEndpoint,
    clientId,
    codeVerifier: transaction.codeVerifier,
    redirectUri,
  });
}
