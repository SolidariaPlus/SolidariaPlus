import { memberErrorMessage } from "@solidariaplus/member-api";
import { useCallback, useState } from "react";
import { Pressable, RefreshControl, ScrollView, StyleSheet, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { CertificateCard } from "../member/CertificateCard";
import { useMemberApi } from "../member/MemberApiContext";
import { MembershipDetails } from "../member/MembershipDetails";
import { useRemote } from "../member/useRemote";
import { AppText } from "../ui/AppText";
import { BrandLogo } from "../ui/BrandLogo";
import { Button } from "../ui/Button";
import { Card } from "../ui/Card";
import { Icon } from "../ui/Icon";
import { Notice } from "../ui/Notice";
import { SignOutSheet } from "../ui/SignOutSheet";
import { colors, radii, space, TOUCH_TARGET } from "../ui/theme";

/** Placeholder with the shape of the cards, so the content does not jump when it arrives. */
function Skeleton() {
  return (
    <View
      accessible
      accessibilityLabel="Consultando tu membresía…"
      accessibilityState={{ busy: true }}
    >
      <Card>
        {["60%", "90%", "75%", "85%"].map((width) => (
          <View key={width} style={[styles.bar, { width: width as `${number}%` }]} />
        ))}
      </Card>
    </View>
  );
}

export function HomeScreen() {
  const api = useMemberApi();
  const insets = useSafeAreaInsets();
  const [signingOut, setSigningOut] = useState(false);
  const load = useCallback(() => api.getMyMembership(), [api]);
  const { data, error, loading, reload } = useRemote(load);

  return (
    <View style={styles.screen}>
      <View style={[styles.header, { paddingTop: insets.top + space.sm }]}>
        <BrandLogo inverted />
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Cerrar sesión"
          onPress={() => setSigningOut(true)}
          android_ripple={{ color: colors.navyRaised, borderless: true }}
          style={styles.signOut}
        >
          <Icon name="logout" color={colors.onNavy} />
        </Pressable>
      </View>
      <ScrollView
        testID="membership-scroll"
        contentContainerStyle={[styles.content, { paddingBottom: insets.bottom + space.lg }]}
        refreshControl={
          <RefreshControl
            refreshing={loading && data !== undefined}
            onRefresh={reload}
            colors={[colors.primary]}
          />
        }
      >
        <AppText variant="display">Inicio del socio</AppText>
        {error !== undefined && (
          <View style={styles.error}>
            <Notice tone="error">{memberErrorMessage(error)}</Notice>
            <Button label="Reintentar" variant="secondary" icon="refresh" onPress={reload} />
          </View>
        )}
        {data ? (
          <>
            <MembershipDetails member={data} />
            {data.status === "ACTIVE" && data.certificateNumber !== undefined && (
              <CertificateCard memberId={data.memberId} />
            )}
          </>
        ) : (
          error === undefined && <Skeleton />
        )}
      </ScrollView>
      <SignOutSheet visible={signingOut} onClose={() => setSigningOut(false)} />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  header: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    paddingHorizontal: space.md,
    paddingBottom: space.sm,
    backgroundColor: colors.navy,
  },
  signOut: {
    width: TOUCH_TARGET,
    height: TOUCH_TARGET,
    alignItems: "center",
    justifyContent: "center",
  },
  content: { padding: space.md, gap: space.md },
  error: { gap: space.sm },
  bar: { height: 16, borderRadius: radii.control, backgroundColor: colors.surfaceMuted },
});
