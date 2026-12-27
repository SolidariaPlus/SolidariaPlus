# teller-transactions-service (MS-08)

Única interfaz transaccional de ventanilla: depósitos, retiros, cobros, comprobantes y reversos.

- Bounded context: `d04-teller-treasury` (cuenta A2)
- Stack: Java 21 · Spring Boot 4 · PostgreSQL · Valkey · Kafka
- Paquete base: `com.solidariaplus.tellertreasury.tellertransactions`
- Puerto local: `8088`
- Contratos: `contracts/graphql/teller-transactions.graphql`, `contracts/asyncapi/teller-transactions.asyncapi.yaml`
- Llama por gRPC a MS-03 (crédito y débito) y MS-04 (cuotas pendientes); no expone gRPC.

## Desarrollo local

Con `docker compose up -d` y MS-17 levantado:

```bash
./gradlew :teller-transactions-service:bootRun --args='--spring.profiles.active=local'
./gradlew :teller-transactions-service:test
./gradlew :teller-transactions-service:check     # además valida los contratos
```

Health check: <http://localhost:8088/actuator/health>
