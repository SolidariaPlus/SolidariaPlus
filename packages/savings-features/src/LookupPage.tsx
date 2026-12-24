import { Box } from "@mui/material";
import { PageTitle } from "@solidariaplus/app-features";
import { SurfaceCard } from "@solidariaplus/ui";
import { LookupForm } from "./LookupForm";

export function LookupPage() {
  return (
    <Box sx={{ maxWidth: 560 }}>
      <PageTitle
        title="Cuentas de ahorros"
        description="Consulta el saldo y el estado de cuenta de un socio."
      />
      <SurfaceCard>
        <LookupForm />
      </SurfaceCard>
    </Box>
  );
}
