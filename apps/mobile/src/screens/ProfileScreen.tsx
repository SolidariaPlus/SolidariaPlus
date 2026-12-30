import { memberErrorMessage } from "@solidariaplus/member-api";
import { useCallback, useState } from "react";
import { RefreshControl, ScrollView, StyleSheet, View } from "react-native";
import { CertificateCard } from "../member/CertificateCard";
import { useMemberApi } from "../member/MemberApiContext";
import { MembershipDetails } from "../member/MembershipDetails";
import { useRemote } from "../shared/useRemote";
import { AppText } from "../ui/AppText";
import { Button } from "../ui/Button";
import { Notice } from "../ui/Notice";
import { ScreenHeader } from "../ui/ScreenHeader";
import { SignOutSheet } from "../ui/SignOutSheet";
import { Skeleton } from "../ui/Skeleton";
import { column, colors, space } from "../ui/theme";
import { PRIVACY_NOTICE } from "./StatusScreen";

export function ProfileScreen() {
  const api = useMemberApi();
  const [signingOut, setSigningOut] = useState(false);
  const load = useCallback(() => api.getMyMembership(), [api]);
  const { data, error, loading, reload } = useRemote(load);

  return (
    <View style={styles.screen}>
      <ScreenHeader title="Perfil" />
      <ScrollView
        testID="membership-scroll"
        contentContainerStyle={styles.content}
        refreshControl={
          <RefreshControl
            refreshing={loading && data !== undefined}
            onRefresh={reload}
            colors={[colors.primary]}
          />
        }
      >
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
          error === undefined && <Skeleton label="Consultando tu membresía…" />
        )}
        <Button
          label="Cerrar sesión"
          variant="secondary"
          icon="logout"
          onPress={() => setSigningOut(true)}
        />
        <AppText variant="caption" style={styles.privacy}>
          {PRIVACY_NOTICE}
        </AppText>
      </ScrollView>
      <SignOutSheet visible={signingOut} onClose={() => setSigningOut(false)} />
    </View>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { ...column, padding: space.md, gap: space.md },
  error: { gap: space.sm },
  privacy: { textAlign: "center" },
});
