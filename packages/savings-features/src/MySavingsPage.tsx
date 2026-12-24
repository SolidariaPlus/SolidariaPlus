import { Box } from "@mui/material";
import { PageTitle } from "@solidariaplus/app-features";
import { AccountView, useOwnAccountLoaders } from "./AccountView";

export function MySavingsPage() {
  const loaders = useOwnAccountLoaders();
  return (
    <Box sx={{ maxWidth: 800 }}>
      <PageTitle title="Mi cuenta de ahorros" />
      <AccountView {...loaders} />
    </Box>
  );
}
