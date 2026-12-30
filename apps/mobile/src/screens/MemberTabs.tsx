import { createBottomTabNavigator } from "@react-navigation/bottom-tabs";
import { DefaultTheme, NavigationContainer } from "@react-navigation/native";
import { StyleSheet, useWindowDimensions, View } from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { Icon, type IconName } from "../ui/Icon";
import { colors, EXPANDED_WIDTH, fonts, space } from "../ui/theme";
import { DuesScreen } from "./DuesScreen";
import { HomeScreen } from "./HomeScreen";
import { ProfileScreen } from "./ProfileScreen";
import { ReceiptsScreen } from "./ReceiptsScreen";
import { SavingsScreen } from "./SavingsScreen";
import type { TabList } from "./tabs";

const Tab = createBottomTabNavigator<TabList>();

const THEME = {
  ...DefaultTheme,
  colors: {
    ...DefaultTheme.colors,
    primary: colors.primary,
    background: colors.background,
    card: colors.surface,
    text: colors.text,
    border: colors.borderSubtle,
  },
};

/** Material 3 navigation bar: the active destination sits on a tinted pill. */
const tabIcon =
  (active: IconName, inactive: IconName) =>
  ({ focused }: { focused: boolean }) => (
    <View style={[styles.pill, focused && styles.pillActive]}>
      <Icon name={focused ? active : inactive} color={focused ? colors.info : colors.textMuted} />
    </View>
  );

/** The back button of Android returns to the first tab before leaving the app. */
export function MemberTabs() {
  const insets = useSafeAreaInsets();
  // Tablets and unfolded phones get a rail; phones keep the bar at the bottom.
  const rail = useWindowDimensions().width >= EXPANDED_WIDTH;
  return (
    <NavigationContainer theme={THEME}>
      <Tab.Navigator
        screenOptions={{
          headerShown: false,
          tabBarActiveTintColor: colors.info,
          tabBarInactiveTintColor: colors.textMuted,
          tabBarLabelStyle: styles.label,
          tabBarPosition: rail ? "left" : "bottom",
          tabBarVariant: rail ? "material" : "uikit",
          tabBarLabelPosition: "below-icon",
          tabBarStyle: rail
            ? { paddingTop: insets.top + space.sm }
            : { height: 72 + insets.bottom, paddingTop: space.sm },
          tabBarIconStyle: styles.icon,
        }}
      >
        <Tab.Screen
          name="Inicio"
          component={HomeScreen}
          options={{
            tabBarIcon: tabIcon("home", "home-outline"),
            tabBarButtonTestID: "tab-inicio",
          }}
        />
        <Tab.Screen
          name="Ahorros"
          component={SavingsScreen}
          options={{
            tabBarIcon: tabIcon("piggy-bank", "piggy-bank-outline"),
            tabBarButtonTestID: "tab-ahorros",
          }}
        />
        <Tab.Screen
          name="Cuotas"
          component={DuesScreen}
          options={{
            tabBarIcon: tabIcon("receipt-text", "receipt-text-outline"),
            tabBarButtonTestID: "tab-cuotas",
          }}
        />
        <Tab.Screen
          name="Comprobantes"
          component={ReceiptsScreen}
          options={{
            tabBarIcon: tabIcon("file-document", "file-document-outline"),
            // Five destinations share a narrow bar.
            tabBarLabel: "Recibos",
            tabBarAccessibilityLabel: "Comprobantes",
            tabBarButtonTestID: "tab-comprobantes",
          }}
        />
        <Tab.Screen
          name="Perfil"
          component={ProfileScreen}
          options={{
            tabBarIcon: tabIcon("account", "account-outline"),
            tabBarButtonTestID: "tab-perfil",
          }}
        />
      </Tab.Navigator>
    </NavigationContainer>
  );
}

const styles = StyleSheet.create({
  pill: { width: 56, height: 32, borderRadius: 16, alignItems: "center", justifyContent: "center" },
  pillActive: { backgroundColor: colors.infoSurface },
  icon: { width: 56, height: 32 },
  label: { fontFamily: fonts.bodySemiBold, fontSize: 12 },
});
