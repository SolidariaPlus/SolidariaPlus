import { Box, Skeleton } from "@mui/material";
import { radii } from "../theme/tokens";

export interface LoadingBlockProps {
  /** What is loading, for screen readers. */
  readonly label: string;
  /** Height of the content that will take its place, so the page does not jump. */
  readonly height?: number;
}

export function LoadingBlock({ label, height = 120 }: LoadingBlockProps) {
  return (
    <Box role="status" aria-busy="true" aria-label={label} sx={{ width: "100%" }}>
      <Skeleton variant="rectangular" height={height} sx={{ borderRadius: `${radii.panel}px` }} />
    </Box>
  );
}
