import {
  RequireAuth,
  ROLES,
  satisfies,
  type AppModule,
  type HomeContext,
} from "@solidariaplus/app-features";
import type { ComponentType } from "react";
import type { MemberManagementApi } from "@solidariaplus/member-api";
import { ActionCard } from "@solidariaplus/ui";
import { Link as RouterLink, Route } from "react-router";
import { CAN_LIST_MEMBERS, CAN_REGISTER_CANDIDATES, CAN_VIEW_MEMBER } from "./access";
import { MemberCountsSection, MyMembershipSection } from "./HomeSections";
import { MemberApiProvider } from "./MemberApiContext";
import { MemberDetailPage, type MemberPanelProps } from "./MemberDetailPage";
import { MembersPage } from "./MembersPage";
import { RegisterCandidatePage } from "./RegisterCandidatePage";

function MemberSections({ shownRoles }: HomeContext) {
  return (
    <>
      {shownRoles.includes(ROLES.member) && <MyMembershipSection />}
      {shownRoles.includes(ROLES.board) && <MemberCountsSection />}
    </>
  );
}

function MemberCards({ claims, shownRoles }: HomeContext) {
  const canListMembers = shownRoles.some((role) => CAN_LIST_MEMBERS.roles?.includes(role));
  const canRegisterCandidates =
    shownRoles.includes(ROLES.teller) && satisfies(claims, CAN_REGISTER_CANDIDATES);
  return (
    <>
      {canListMembers && (
        <ActionCard
          title="Socios"
          description="Consulta el registro de socios, su estado y sus derechos vigentes."
          actionLabel="Ver socios"
          actionComponent={RouterLink}
          actionTo="/members"
        />
      )}
      {canRegisterCandidates && (
        <ActionCard
          title="Registrar candidato"
          description="Primer paso para que una persona sea socia de la caja."
          actionLabel="Registrar"
          actionComponent={RouterLink}
          actionTo="/members/new"
        />
      )}
    </>
  );
}

/** The member register: list, detail, candidate registration and the member's own membership (MS-01). */
export function createMembersModule(
  api: MemberManagementApi,
  { MemberPanel }: { readonly MemberPanel?: ComponentType<MemberPanelProps> } = {},
): AppModule {
  return {
    id: "members",
    Provider: ({ children }) => <MemberApiProvider api={api}>{children}</MemberApiProvider>,
    routes: (
      <>
        <Route
          path="/members"
          element={
            <RequireAuth requirement={CAN_LIST_MEMBERS}>
              <MembersPage />
            </RequireAuth>
          }
        />
        <Route
          path="/members/new"
          element={
            <RequireAuth requirement={CAN_REGISTER_CANDIDATES}>
              <RegisterCandidatePage />
            </RequireAuth>
          }
        />
        <Route
          path="/members/:memberId"
          element={
            <RequireAuth requirement={CAN_VIEW_MEMBER}>
              <MemberDetailPage {...(MemberPanel ? { Panel: MemberPanel } : {})} />
            </RequireAuth>
          }
        />
      </>
    ),
    HomeSections: MemberSections,
    HomeCards: MemberCards,
    navItems: (claims) =>
      satisfies(claims, CAN_LIST_MEMBERS) ? [{ label: "Socios", to: "/members" }] : [],
  };
}
