import { Box } from "@mui/material";
import { AppHeader, describeRoles } from "@solidariaplus/ui";
import { colors, spacing } from "@solidariaplus/ui/tokens";
import { useState, type ReactNode } from "react";
import { useAuth } from "../auth/hooks/useAuth";
import { SignOutDialog } from "./SignOutDialog";

export function AppShell({ children }: { readonly children: ReactNode }) {
  const { claims } = useAuth();
  const [signingOut, setSigningOut] = useState(false);

  return (
    <Box sx={{ minHeight: "100vh", bgcolor: colors.background }}>
      <AppHeader
        roleLabels={claims ? describeRoles(claims.roles, claims.functions) : []}
        onSignOut={() => setSigningOut(true)}
      />
      <Box
        component="main"
        sx={{
          maxWidth: spacing.contentMaxWidth,
          mx: "auto",
          px: { xs: 2, sm: 3, md: 6 },
          py: { xs: 3, md: 5 },
        }}
      >
        {children}
      </Box>
      <SignOutDialog open={signingOut} onClose={() => setSigningOut(false)} />
    </Box>
  );
}
