import { Box, CircularProgress, Typography } from "@mui/material";
import type { ReactNode } from "react";

interface FullPageProgressProps {
  readonly message: string;
}

export function FullPageProgress({ message }: FullPageProgressProps) {
  return (
    <Box
      sx={{
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        justifyContent: "center",
        minHeight: "50vh",
        gap: 2,
      }}
    >
      <CircularProgress />
      <Typography variant="body1" color="text.secondary">
        {message}
      </Typography>
    </Box>
  );
}
