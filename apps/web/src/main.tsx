import "@fontsource/inter/400.css";
import "@fontsource/inter/500.css";
import "@fontsource/inter/600.css";
import "@fontsource/plus-jakarta-sans/600.css";
import "@fontsource/plus-jakarta-sans/700.css";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { App } from "./app/App";
import { createModules } from "./app/modules";
import { createWebAuthClient } from "./features/auth/infrastructure/create-web-auth-client";

const container = document.getElementById("root");
if (!container) throw new Error("Root element #root not found");

const authClient = await createWebAuthClient();
const modules = createModules(authClient);

createRoot(container).render(
  <StrictMode>
    <App authClient={authClient} modules={modules} sessionStorage={window.sessionStorage} />
  </StrictMode>,
);
