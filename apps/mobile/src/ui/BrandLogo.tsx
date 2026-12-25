import { Image, StyleSheet, View } from "react-native";
import { AppText } from "./AppText";
import { colors, fonts, space } from "./theme";

// Metro resolves bundled images through require.
// eslint-disable-next-line @typescript-eslint/no-require-imports
const MARK = require("../../assets/logo-mark.png") as number;
/** Width over height of the shield in the official logo. */
const MARK_RATIO = 790 / 860;

export function BrandLogo({ size = 32 }: { readonly size?: number }) {
  return (
    <View accessible accessibilityLabel="Solidaria+" style={styles.logo}>
      <Image source={MARK} style={{ width: size * MARK_RATIO, height: size }} />
      <AppText style={[styles.name, { fontSize: size * 0.6, lineHeight: size * 0.85 }]}>
        Solidaria
        <AppText
          style={[styles.name, { fontSize: size * 0.6, color: colors.success }]}
          accessible={false}
        >
          +
        </AppText>
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  logo: { flexDirection: "row", alignItems: "center", gap: space.sm },
  name: { fontFamily: fonts.headingBold, color: colors.navy },
});
