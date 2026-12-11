# core-savings-service (MS-03)

Servicio de arquitectura para el contexto `d02-savings`. Java 21 y Spring Boot 4.2; este scaffold no implementa operaciones de negocio.

## Desarrollo y validación

Desde la raíz del monorepo:

```bash
./gradlew :core-savings-service:bootRun
./gradlew :core-savings-service:build
pnpm exec turbo run build --filter=@solidariaplus/core-savings-service
```

La compilación genera Java y stubs gRPC desde `contracts/proto/core_savings.proto`. `check` ejecuta Checkstyle, Buf lint/breaking, GraphQL Inspector y la validación AsyncAPI. Requiere Java 21, Node.js 24/npm, Buf CLI disponible vía npm y acceso al repositorio Git para comparar el contrato Protobuf con `HEAD^` (en CI se usa el commit base del cambio).

## Seguridad de ejecución

- Los endpoints salvo health, info y Prometheus requieren JWT bearer. Configurar `SOLIDARIA_SECURITY_JWK_SET_URI`; el módulo compartido valida ES256 y `aud=solidaria-api`.
- gRPC requiere `Authorization: Bearer <token-de-servicio>` con el scope configurable `SOLIDARIA_SECURITY_GRPC_M2M_SCOPE` (por defecto `savings.command`) y `X-User-Token` con un JWT válido.
- El perfil `prod` deshabilita GraphiQL e introspección GraphQL.
- No habilitar trazas de request/body ni registrar tokens. Los contratos usan referencias opacas en vez de nombres o documentos de identidad.

## Salud, métricas y observabilidad

- Liveness/readiness: `/actuator/health/liveness` y `/actuator/health/readiness`.
- Prometheus: `/actuator/prometheus`.
- Propagación W3C Trace Context y logs JSON estructurados.
- La métrica `savings.http.server.request.duration` publica histograma y etiquetas de método/clase de estado; `savings.http.server.requests.active` es un gauge. No se etiquetan URLs, identificadores, nombres ni importes.
- `SENTRY_DSN` configura Sentry. El callback `beforeSend` elimina usuario, request, mensaje, excepción, breadcrumbs, etiquetas, extras y contextos para impedir la exportación de datos sensibles.

## Contratos

- Protobuf/gRPC: `contracts/proto/core_savings.proto`.
- GraphQL: `contracts/graphql/core-savings.graphql`.
- CloudEvents/AsyncAPI: `contracts/asyncapi/core-savings.asyncapi.yaml`.

Los identificadores regulatorios RN-02-15, N-09 y N-11 se representan en el schema; el contenido normativo debe provenir de la fuente regulatoria aprobada y no se inventa aquí. Las referencias ADR-088, ADR-105, ADR-108 y MS-17 se implementan conforme a los requisitos proporcionados; sus documentos canónicos deben enlazarse cuando estén disponibles en el repositorio.
