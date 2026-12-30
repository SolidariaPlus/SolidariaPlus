import { colors, fontSizes, radii } from "@solidariaplus/ui/tokens";
import type { TextStyle } from "react-native";

export { colors, radii };

/** 4/8 dp rhythm. */
export const space = { xs: 4, sm: 8, md: 16, lg: 24, xl: 32 } as const;

/** Widest a column of content gets on tablets and unfolded phones. */
export const CONTENT_WIDTH = 640;

/** Spread into the scroll content of a screen. */
export const column = { width: "100%", maxWidth: CONTENT_WIDTH, alignSelf: "center" } as const;

/** From this width Material 3 moves the navigation to the side. */
export const EXPANDED_WIDTH = 600;

/** Minimum Android touch target. */
export const TOUCH_TARGET = 48;

/** Android picks the weight from the family name, so each weight is its own family. */
export const fonts = {
  body: "Inter_400Regular",
  bodyMedium: "Inter_500Medium",
  bodySemiBold: "Inter_600SemiBold",
  heading: "PlusJakartaSans_600SemiBold",
  headingBold: "PlusJakartaSans_700Bold",
} as const;

export const typography = {
  display: {
    fontFamily: fonts.headingBold,
    fontSize: fontSizes.displayCompact,
    lineHeight: 32,
    color: colors.text,
  },
  title: {
    fontFamily: fonts.heading,
    fontSize: fontSizes.title,
    lineHeight: 26,
    color: colors.text,
  },
  body: {
    fontFamily: fonts.body,
    fontSize: fontSizes.body + 1,
    lineHeight: 24,
    color: colors.text,
  },
  label: {
    fontFamily: fonts.bodyMedium,
    fontSize: fontSizes.label,
    lineHeight: 20,
    color: colors.textMuted,
  },
  caption: {
    fontFamily: fonts.body,
    fontSize: fontSizes.caption,
    lineHeight: 19,
    color: colors.textMuted,
  },
} as const satisfies Record<string, TextStyle>;
