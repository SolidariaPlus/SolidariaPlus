import react from "@solidariaplus/eslint-config/react";

export default [
  ...react,
  // Node build scripts.
  {
    files: ["scripts/**/*.mjs"],
    languageOptions: { globals: { console: "readonly", process: "readonly" } },
  },
  { ignores: ["metro.config.js", "android/**", "ios/**"] },
];
