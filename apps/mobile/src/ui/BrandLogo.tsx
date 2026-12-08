import { StyleSheet, View } from "react-native";
import { AppText } from "./AppText";
import { colors, fonts, space } from "./theme";

/** The mark of the web client: a rounded square with a plus sign. */
export function BrandLogo({ inverted = false }: { readonly inverted?: boolean }) {
  const mark = inverted ? colors.onNavy : colors.navy;
  const cross = inverted ? colors.navy : colors.onNavy;
  return (
    <View accessible accessibilityLabel="Solidaria+" style={styles.logo}>
      <View style={[styles.mark, { backgroundColor: mark }]}>
        <View style={[styles.horizontal, { backgroundColor: cross }]} />
        <View style={[styles.vertical, { backgroundColor: cross }]} />
      </View>
      <AppText style={[styles.name, { color: inverted ? colors.onNavy : colors.navy }]}>
        Solidaria
        <AppText style={[styles.name, { color: inverted ? colors.navyAccent : colors.primary }]}>
          +
        </AppText>
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  logo: { flexDirection: "row", alignItems: "center", gap: space.sm },
  mark: { width: 30, height: 30, borderRadius: 7, alignItems: "center", justifyContent: "center" },
  horizontal: { position: "absolute", width: 16, height: 3, borderRadius: 2 },
  vertical: { position: "absolute", width: 3, height: 16, borderRadius: 2 },
  name: { fontFamily: fonts.headingBold, fontSize: 19 },
});
