import { createServer, IncomingMessage, Server, ServerResponse } from "node:http";
import { URL } from "node:url";

export class LoopbackServer {
  private readonly server: Server;
  private resolvePromise: (value: URL) => void;
  private readonly promise: Promise<URL>;
  private port: number;
  private callbackReceived = false;

  constructor() {
    this.server = createServer(this.handleRequest.bind(this));
    this.port = 0;
    this.resolvePromise = () => {};
    this.promise = new Promise((resolve) => {
      this.resolvePromise = resolve;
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

  async waitForCallback(): Promise<URL> {
    return this.promise;
  }

  private handleRequest(req: IncomingMessage, res: ServerResponse): void {
    if (!req.url) {
      this.sendResponse(res, 400, "Solicitud inválida", "No se recibió una URL.");
      return;
    }

    if (req.method !== "GET") {
      this.sendResponse(res, 405, "Método no permitido", "Use el flujo de inicio de sesión.");
      return;
    }

    const url = new URL(req.url, `http://127.0.0.1:${this.port}`);
    if (url.pathname !== "/callback") {
      this.sendResponse(res, 404, "No encontrado", "La ruta solicitada no existe.");
      return;
    }

    if (this.callbackReceived) {
      this.sendResponse(res, 409, "Respuesta ya recibida", "Vuelve a la aplicación.");
      return;
    }

    this.callbackReceived = true;
    this.sendResponse(res, 200, "Respuesta recibida", this.getSuccessHtml());
    this.resolvePromise(url);
    this.shutdown();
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
    return "Vuelve a la aplicación SolidariaPlus para continuar.";
  }

  private shutdown(): void {
    this.server.close();
  }

  close(): void {
    if (this.server.listening) this.shutdown();
  }
}

export function createLoopbackServer(): LoopbackServer {
  return new LoopbackServer();
}
