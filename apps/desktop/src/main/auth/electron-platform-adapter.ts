import type {
  AuthorizationTransaction,
  PlatformAdapter,
  RefreshTokenVault,
  TransactionStore,
} from "@solidariaplus/auth";

export class MemoryTransactionStore implements TransactionStore {
  private transaction: AuthorizationTransaction | undefined;

  async save(transaction: AuthorizationTransaction): Promise<void> {
    this.transaction = transaction;
  }

  async take(): Promise<AuthorizationTransaction | undefined> {
    const transaction = this.transaction;
    this.transaction = undefined;
    return transaction;
  }
}

/** The part of AuthWindow that the adapter needs. */
export interface AuthorizationSurface {
  open(authorizationUrl: URL): Promise<URL>;
}

export class ElectronPlatformAdapter implements PlatformAdapter {
  readonly transactionStore: TransactionStore = new MemoryTransactionStore();
  private redirect: Promise<URL> | undefined;

  constructor(
    private readonly surface: AuthorizationSurface,
    readonly refreshTokenVault: RefreshTokenVault,
  ) {}

  async openAuthorization(url: URL): Promise<void> {
    this.redirect = this.surface.open(url);
    // receiveRedirect() reports the failure; this only avoids an unhandled rejection before that.
    this.redirect.catch(() => undefined);
  }

  receiveRedirect(): Promise<URL> {
    const redirect = this.redirect;
    this.redirect = undefined;
    return redirect ?? Promise.reject(new Error("No sign-in window is open"));
  }
}
