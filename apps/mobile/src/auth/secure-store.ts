import type {
  AuthorizationTransaction,
  RefreshTokenVault,
  TransactionStore,
} from "@solidariaplus/auth";
import * as SecureStore from "expo-secure-store";

const REFRESH_TOKEN_KEY = "solidaria.refresh_token";
const TRANSACTION_KEY = "solidaria.authorization_transaction";
const ID_TOKEN_KEY = "solidaria.id_token";

export interface SecureValue {
  read(): Promise<string | undefined>;
  write(value: string): Promise<void>;
  clear(): Promise<void>;
}

/** One value encrypted with the Android Keystore. */
function secureValue(key: string): SecureValue {
  return {
    async read() {
      try {
        return (await SecureStore.getItemAsync(key)) ?? undefined;
      } catch {
        // The Keystore key can be lost (restore to another device): treat it as no value.
        await SecureStore.deleteItemAsync(key);
        return undefined;
      }
    },
    write: (value) => SecureStore.setItemAsync(key, value),
    clear: () => SecureStore.deleteItemAsync(key),
  };
}

export const refreshTokenVault: RefreshTokenVault = secureValue(REFRESH_TOKEN_KEY);

/** Kept only to end the browser session of MS-17 on sign-out. */
export const idTokenStore: SecureValue = secureValue(ID_TOKEN_KEY);

const transaction = secureValue(TRANSACTION_KEY);

export const transactionStore: TransactionStore = {
  save: (value) => transaction.write(JSON.stringify(value)),
  async take() {
    const stored = await transaction.read();
    if (!stored) return undefined;
    await transaction.clear();
    return JSON.parse(stored) as AuthorizationTransaction;
  },
};

/** Display preference of the member: whether amounts are hidden. */
export const balanceHiddenStore: SecureValue = secureValue("solidaria.balance_hidden");
