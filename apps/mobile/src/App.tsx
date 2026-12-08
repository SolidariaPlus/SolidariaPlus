import { Inter_400Regular } from "@expo-google-fonts/inter/400Regular";
import { Inter_500Medium } from "@expo-google-fonts/inter/500Medium";
import { Inter_600SemiBold } from "@expo-google-fonts/inter/600SemiBold";
import { PlusJakartaSans_600SemiBold } from "@expo-google-fonts/plus-jakarta-sans/600SemiBold";
import { PlusJakartaSans_700Bold } from "@expo-google-fonts/plus-jakarta-sans/700Bold";
import { createMemberManagementApi } from "@solidariaplus/member-api";
import { useFonts } from "expo-font";
import { StatusBar } from "expo-status-bar";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { SafeAreaProvider, useSafeAreaInsets } from "react-native-safe-area-context";
import { AuthProvider, useAuth } from "./auth/AuthContext";
import { createMobileSession, type MobileSession } from "./auth/create-session";
import { loadConfig } from "./config/runtime-config";
import { MemberApiContext } from "./member/MemberApiContext";
import { RootScreen } from "./screens/RootScreen";
import { colors } from "./ui/theme";

function createServices() {
  const config = loadConfig();
  const session = createMobileSession(config);
  return {
    session,
    memberApi: createMemberManagementApi({
      apiEndpoint: config.apiEndpoint,
      fetch: session.client.fetch,
    }),
  };
}

/** Keeps content clear of the system bars; the home screen paints its own header behind them. */
function Frame() {
  const insets = useSafeAreaInsets();
  const { state } = useAuth();
  const home = state.status === "authenticated" && state.claims.roles.includes("MEMBER");
  return (
    <View style={[styles.frame, !home && { paddingTop: insets.top, paddingBottom: insets.bottom }]}>
      <StatusBar style={home ? "light" : "dark"} />
      <RootScreen />
    </View>
  );
}

export function AppProviders({
  session,
  memberApi,
}: {
  readonly session: MobileSession;
  readonly memberApi: ReturnType<typeof createMemberManagementApi>;
}) {
  return (
    <SafeAreaProvider>
      <AuthProvider session={session}>
        <MemberApiContext value={memberApi}>
          <Frame />
        </MemberApiContext>
      </AuthProvider>
    </SafeAreaProvider>
  );
}

export function App() {
  const [services] = useState(createServices);
  const [fontsLoaded, fontError] = useFonts({
    Inter_400Regular,
    Inter_500Medium,
    Inter_600SemiBold,
    PlusJakartaSans_600SemiBold,
    PlusJakartaSans_700Bold,
  });
  // A font that fails to load falls back to the system one.
  if (!fontsLoaded && !fontError) return null;
  return <AppProviders {...services} />;
}

const styles = StyleSheet.create({
  frame: { flex: 1, backgroundColor: colors.background },
});
