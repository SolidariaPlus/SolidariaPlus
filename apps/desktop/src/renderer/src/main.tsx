import "@fontsource/inter/400.css";
import "@fontsource/inter/500.css";
import "@fontsource/inter/600.css";
import "@fontsource/plus-jakarta-sans/600.css";
import "@fontsource/plus-jakarta-sans/700.css";
import { CssBaseline, ThemeProvider } from "@mui/material";
import { solidariaTheme } from "@solidariaplus/ui/theme";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./App";

const root = document.getElementById("root");
if (!root) throw new Error("Root element #root not found");

createRoot(root).render(
  <StrictMode>
    <ThemeProvider theme={solidariaTheme}>
      <CssBaseline />
      <App bridge={window.solidaria} />
    </ThemeProvider>
  </StrictMode>,
);
