import type { CryptoProvider } from "@solidariaplus/auth";
import * as Crypto from "expo-crypto";

/** Hermes has no Web Crypto, so PKCE uses the native implementation of Expo. */
export const expoCryptoProvider: CryptoProvider = {
  randomBytes: (length) => Crypto.getRandomBytes(length),
  sha256: async (data) =>
    new Uint8Array(await Crypto.digest(Crypto.CryptoDigestAlgorithm.SHA256, data)),
};
