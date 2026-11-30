import { createHashRouter, RouterProvider } from "react-router";
import { AppProviders } from "./app/AppProviders";
import { routes } from "./app/AppRoutes";

// Hash routing: the packaged app loads index.html from file://, where path routing cannot work.
const router = createHashRouter(routes);

export function App() {
  return (
    <AppProviders>
      <RouterProvider router={router} />
    </AppProviders>
  );
}
