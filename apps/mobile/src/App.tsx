import { Inter_400Regular } from "@expo-google-fonts/inter/400Regular";
import { Inter_500Medium } from "@expo-google-fonts/inter/500Medium";
import { Inter_600SemiBold } from "@expo-google-fonts/inter/600SemiBold";
import { PlusJakartaSans_600SemiBold } from "@expo-google-fonts/plus-jakarta-sans/600SemiBold";
import { PlusJakartaSans_700Bold } from "@expo-google-fonts/plus-jakarta-sans/700Bold";
import { createContributionsApi, type ContributionsApi } from "@solidariaplus/contributions-api";
import { createMemberManagementApi } from "@solidariaplus/member-api";
import { createSavingsApi, type SavingsApi } from "@solidariaplus/savings-api";
import { createTellerApi, type TellerApi } from "@solidariaplus/teller-api";
import { useFonts } from "expo-font";
import { StatusBar } from "expo-status-bar";
import { useState } from "react";
import { StyleSheet, View } from "react-native";
import { SafeAreaProvider } from "react-native-safe-area-context";
import { AuthProvider } from "./auth/AuthContext";
import { createMobileSession, type MobileSession } from "./auth/create-session";
import { balanceHiddenStore } from "./auth/secure-store";
import { loadConfig } from "./config/runtime-config";
import { DuesApiContext } from "./dues/DuesApiContext";
import { MemberApiContext } from "./member/MemberApiContext";
import { BalanceVisibilityProvider } from "./savings/BalanceVisibility";
import { SavingsApiContext } from "./savings/SavingsApiContext";
import { RootScreen } from "./screens/RootScreen";
import { TellerApiContext } from "./teller/TellerApiContext";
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
    savingsApi: createSavingsApi({
      apiEndpoint: config.apiEndpoint,
      fetch: session.client.fetch,
    }),
    contributionsApi: createContributionsApi({
      apiEndpoint: config.apiEndpoint,
      fetch: session.client.fetch,
    }),
    tellerApi: createTellerApi({
      apiEndpoint: config.apiEndpoint,
      fetch: session.client.fetch,
    }),
  };
}

export function AppProviders({
  session,
  memberApi,
  savingsApi,
  contributionsApi,
  tellerApi,
}: {
  readonly session: MobileSession;
  readonly memberApi: ReturnType<typeof createMemberManagementApi>;
  readonly savingsApi: SavingsApi;
  readonly contributionsApi: ContributionsApi;
  readonly tellerApi: TellerApi;
}) {
  return (
    <SafeAreaProvider>
      <AuthProvider session={session}>
        <MemberApiContext value={memberApi}>
          <SavingsApiContext value={savingsApi}>
            <DuesApiContext value={contributionsApi}>
              <TellerApiContext value={tellerApi}>
                <BalanceVisibilityProvider store={balanceHiddenStore}>
                  <View style={styles.frame}>
                    <StatusBar style="dark" />
                    <RootScreen />
                  </View>
                </BalanceVisibilityProvider>
              </TellerApiContext>
            </DuesApiContext>
          </SavingsApiContext>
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
