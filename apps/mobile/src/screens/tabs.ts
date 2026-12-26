import type { BottomTabNavigationProp } from "@react-navigation/bottom-tabs";

export type TabList = {
  Inicio: undefined;
  Ahorros: undefined;
  Cuotas: undefined;
  Perfil: undefined;
};

export type TabNavigation = BottomTabNavigationProp<TabList>;
