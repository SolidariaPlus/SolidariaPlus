/* eslint-disable @typescript-eslint/no-require-imports, no-undef -- Expo loads config plugins as CommonJS. */
const { AndroidConfig, withAndroidStyles } = require("expo/config-plugins");

/** `colors.primary` of @solidariaplus/ui/tokens: native dialogs, such as the date picker, use it. */
const PRIMARY = "#2563EB";

/**
 * The app has a light theme only. Some vendors (MIUI) darken such apps by inverting their colours,
 * which breaks the brand and the contrast, so that is turned off.
 */
const ITEMS = [
  { name: "android:forceDarkAllowed", value: "false", targetApi: "29" },
  { name: "android:colorAccent", value: PRIMARY },
  { name: "colorAccent", value: PRIMARY },
];

module.exports = (config) =>
  withAndroidStyles(config, (modified) => {
    for (const item of ITEMS) {
      modified.modResults = AndroidConfig.Styles.assignStylesValue(modified.modResults, {
        ...item,
        add: true,
        parent: AndroidConfig.Styles.getAppThemeGroup(),
      });
    }
    return modified;
  });
