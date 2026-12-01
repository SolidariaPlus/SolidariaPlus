import { shell } from "electron";
import { URL } from "node:url";
import type {
  PlatformAdapter,
  AuthorizationTransaction,
  RefreshTokenVault,
  TransactionStore,
} from "@solidariaplus/auth";
import { SafeStorageRefreshTokenVault } from "./safe-storage-vault.js";

export class ElectronTransactionStore implements TransactionStore {
  private transaction: AuthorizationTransaction | undefined;

  async save(transaction: AuthorizationTransaction): Promise<void> {
    this.transaction = transaction;
  }

  async take(): Promise<AuthorizationTransaction | undefined> {
    const tx = this.transaction;
    this.transaction = undefined;
    return tx;
  }
}

export class ElectronPlatformAdapter implements PlatformAdapter {
  readonly refreshTokenVault: RefreshTokenVault;
  readonly transactionStore: TransactionStore;
  private readonly redirectUriBase: string;
  private loopbackPort: number | undefined;
  private redirectReceiver: (() => Promise<URL>) | undefined;

  constructor(redirectUriBase: string = "http://127.0.0.1", vault?: RefreshTokenVault) {
    this.redirectUriBase = redirectUriBase;
    this.refreshTokenVault = vault ?? new SafeStorageRefreshTokenVault();
    this.transactionStore = new ElectronTransactionStore();
  }

  setLoopbackPort(port: number): void {
    this.loopbackPort = port;
  }

  setRedirectReceiver(receiver: (() => Promise<URL>) | undefined): void {
    this.redirectReceiver = receiver;
  }

  async prepareRedirectUri(configuredRedirectUri: string): Promise<string> {
    if (!this.loopbackPort) return configuredRedirectUri;

    const redirectUri = new URL(configuredRedirectUri);
    const configuredBase = new URL(this.redirectUriBase);
    if (
      !["127.0.0.1", "localhost", "::1"].includes(redirectUri.hostname) ||
      redirectUri.hostname !== configuredBase.hostname
    ) {
      throw new Error("Desktop redirect URI must use a loopback host");
    }
    redirectUri.port = String(this.loopbackPort);
    return redirectUri.toString();
  }

  async openAuthorization(url: URL): Promise<void> {
    await shell.openExternal(url.toString());
  }

  async receiveRedirect(): Promise<URL> {
    if (!this.redirectReceiver) {
      throw new Error("No loopback callback receiver is available");
    }
    return this.redirectReceiver();
  }
}

export function createElectronPlatformAdapter(
  redirectUriBase?: string,
  vault?: RefreshTokenVault,
): ElectronPlatformAdapter {
  return new ElectronPlatformAdapter(redirectUriBase, vault);
}
