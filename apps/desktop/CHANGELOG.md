# Changelog

## Unreleased (KAN-78)

- Same screens and role guards as the web client, shared through `@solidariaplus/app-features`.
- Sign-in inside the application, in an isolated window (replaces the system browser flow).
- MS-17 and MS-01 calls from the main process; tokens no longer reach the renderer.
- Environments dev, qa and prod compiled into the app.
- Windows only: macOS and Linux targets removed.
- Versioned installer published to S3 by `deploy-qa.yml` and `promote-prod.yml`.
