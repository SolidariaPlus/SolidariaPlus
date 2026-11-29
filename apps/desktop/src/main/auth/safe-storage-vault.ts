import { safeStorage, app } from "electron";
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
      throw new Error("safeStorage encryption is not available on this platform");
    }

    try {
      const encrypted = safeStorage.encryptString(refreshToken);
      this.storeBuffer(encrypted);
    } catch (error) {
      console.error("[safe-storage] Failed to encrypt refresh token:", error);
      throw new Error("Failed to store refresh token securely");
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
    const fs = require("node:fs");
    const path = require("node:path");
    const filePath = path.join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      if (fs.existsSync(filePath)) {
        return fs.readFileSync(filePath);
      }
    } catch (error) {
      console.error("[safe-storage] Failed to read token file:", error);
    }
    return undefined;
  }

  private storeBuffer(buffer: Buffer): void {
    const userDataPath = app.getPath("userData");
    const fs = require("node:fs");
    const path = require("node:path");
    const filePath = path.join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      fs.writeFileSync(filePath, buffer, { mode: 0o600 });
    } catch (error) {
      console.error("[safe-storage] Failed to write token file:", error);
      throw error;
    }
  }

  private clearStoredBuffer(): void {
    const userDataPath = app.getPath("userData");
    const fs = require("node:fs");
    const path = require("node:path");
    const filePath = path.join(userDataPath, REFRESH_TOKEN_KEY);

    try {
      if (fs.existsSync(filePath)) {
        fs.unlinkSync(filePath);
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
