import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { App } from "./App";

afterEach(cleanup);

describe("App (desktop renderer)", () => {
  it("renders the role dashboard with demo data when authenticated", async () => {
    render(<App />);

    expect(await screen.findByRole("heading", { name: "Panel de ventanilla" })).toBeDefined();
    expect(screen.getByText("Efectivo en caja")).toBeDefined();
    expect(screen.getByRole("button", { name: "Cerrar sesión" })).toBeDefined();
  });
});
