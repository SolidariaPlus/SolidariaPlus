# smart-kyc-onboarding-service (MS-02)

- Bounded context: `d01-membership`
- Stack: Java 21 · Spring Boot 4
- Paquete base: `com.solidariaplus.membership.smartkyconboarding`
- Puerto local: `8082`

## Desarrollo local

```bash
./gradlew :smart-kyc-onboarding-service:bootRun   # levantar el servicio
./gradlew :smart-kyc-onboarding-service:test      # tests + reporte JaCoCo
./gradlew :smart-kyc-onboarding-service:bootJar   # build/libs/app.jar
```

Health check: <http://localhost:8082/actuator/health>

## Notes on the design

- **Teller notification:** when every document is read the file moves to `READY_FOR_REVIEW` and MS-02 publishes
  `KycFileReady` (audience `TELLER`) through the outbox. The WebSocket push to the teller belongs to the consumer
  of that event ("Push (teller)"); MS-02 holds no WebSocket connections.
- **Bedrock:** the vision-language model is called with the AWS SDK `bedrockruntime` client (Nova Lite) behind a
  circuit breaker; Spring AI is not used because the service only needs one call.
- **Runtime:** the API and the document worker share one image. `RABBITMQ_ENABLED=true` makes a pod consume
  `smart-kyc-onboarding.processing`; `helm/values-worker.yaml` scales those pods on the queue depth with KEDA.
