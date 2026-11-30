import { safeStorage, app } from "electron";
import { readFileSync, writeFileSync, unlinkSync, existsSync } from "node:fs";
import { join } from "node:path";
import type { RefreshTokenVault } from "@solidariaplus/auth";

const REFRESH_TOKEN_KEY = "solidaria.refresh_token";

export class SafeStorageRefreshTokenVault implements RefreshTokenVault {
  readonly managedByCookie = false;

  async read(): Promise<string | undefined> {
    if (!safeStorage.isEncryptionAvailable()) {
      console.warn("[safe-storage] Encryption not available, cannot read refresh token");
      return undefined;
    }

    try {
      const encrypted = this.getStoredBuffer();
      if (!encrypted) return undefined;

      const decrypted = safeStorage.decryptString(encrypted);
      return decrypted;
    } catch (error) {
      console.error("[safe-storage] Failed to decrypt refresh token:", error);
      return undefined;
    }
  }

  async write(refreshToken: string): Promise<void> {
    if (!safeStorage.isEncryptionAvailable()) {
      const cause = new Error("Encryption unavailable");
      throw new Error("safeStorage encryption is not available on this platform", { cause });
    }

    try {
      const encrypted = safeStorage.encryptString(refreshToken);
      this.storeBuffer(encrypted);
    } catch (error) {
      console.error("[safe-storage] Failed to encrypt refresh token:", error);
      if (error instanceof Error) throw error;
      throw new Error("Failed to store refresh token securely", { cause: error });
    }
  }

  async clear(): Promise<void> {
    try {
      this.clearStoredBuffer();
    } catch (error) {
      console.error("[safe-storage] Failed to clear refresh token:", error);
    }
  }

  private getStoredBuffer(): Buffer | undefined {
    const userDataPath = app.getPath("userData");
    const filePath = join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      if (existsSync(filePath)) {
        return readFileSync(filePath);
      }
    } catch (error) {
      console.error("[safe-storage] Failed to read token file:", error);
    }
    return undefined;
  }

  private storeBuffer(buffer: Buffer): void {
    const userDataPath = app.getPath("userData");
    const filePath = join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      writeFileSync(filePath, buffer, { mode: 0o600 });
    } catch (error) {
      console.error("[safe-storage] Failed to write token file:", error);
      throw error;
    }
  }

  private clearStoredBuffer(): void {
    const userDataPath = app.getPath("userData");
    const filePath = join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      if (existsSync(filePath)) {
        unlinkSync(filePath);
      }
    } catch (error) {
      console.error("[safe-storage] Failed to delete token file:", error);
    }
  }
}

export function createSafeStorageVault(): SafeStorageRefreshTokenVault {
  if (!safeStorage.isEncryptionAvailable()) {
    console.warn("[safe-storage] Encryption not available at startup");
  }
  return new SafeStorageRefreshTokenVault();
}
