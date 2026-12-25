# interest-and-contributions-service (MS-04)

- Bounded context: `d02-savings` (cuenta AWS A2)
- Stack: Java 21 · Spring Boot 4
- Paquete base: `com.solidariaplus.savings.interestandcontributions`
- Puertos locales: HTTP `8084`, gRPC `9090`

## Estructura

`domain` (reglas puras) ← `application` (casos de uso y puertos) ← `adapter` (`in`, `out`, `config`).
ArchUnit verifica la dirección de las dependencias.

## Contratos

- gRPC: `contracts/proto/solidariaplus/deposits/contributions/v1/interest_and_contributions.proto`
- GraphQL: `contracts/graphql/interest-and-contributions.graphql`
- Eventos y comandos: `contracts/asyncapi/interest-and-contributions.asyncapi.yaml`

## Desarrollo local

```bash
./gradlew :interest-and-contributions-service:bootRun --args="--spring.profiles.active=local"
./gradlew :interest-and-contributions-service:check
```

Health: <http://localhost:8084/actuator/health> · Métricas: <http://localhost:8084/actuator/prometheus>
