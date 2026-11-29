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

  constructor(redirectUriBase: string = "http://127.0.0.1", vault?: RefreshTokenVault) {
    this.redirectUriBase = redirectUriBase;
    this.refreshTokenVault = vault ?? new SafeStorageRefreshTokenVault();
    this.transactionStore = new ElectronTransactionStore();
  }

  setLoopbackPort(port: number): void {
    this.loopbackPort = port;
  }

  async prepareRedirectUri(configuredRedirectUri: string): Promise<string> {
    if (this.loopbackPort) {
      return `${this.redirectUriBase}:${this.loopbackPort}/callback`;
    }
    return configuredRedirectUri;
  }

  async openAuthorization(url: URL): Promise<void> {
    await shell.openExternal(url.toString());
  }

  async receiveRedirect(): Promise<URL> {
    throw new Error("receiveRedirect should not be called directly; use LoopbackServer");
  }
}

export function createElectronPlatformAdapter(
  redirectUriBase?: string,
  vault?: RefreshTokenVault,
): ElectronPlatformAdapter {
  return new ElectronPlatformAdapter(redirectUriBase, vault);
}
