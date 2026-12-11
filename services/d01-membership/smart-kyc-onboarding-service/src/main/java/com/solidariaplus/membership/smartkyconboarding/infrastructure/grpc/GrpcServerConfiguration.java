package com.solidariaplus.membership.smartkyconboarding.infrastructure.grpc;

import com.solidariaplus.membership.smartkyconboarding.api.grpc.KycGrpcSecurityInterceptor;
import com.solidariaplus.membership.smartkyconboarding.api.grpc.KycReviewGrpcService;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.ClientAuth;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import java.io.File;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GrpcServerConfiguration {
    @Bean(initMethod = "start", destroyMethod = "shutdown")
    Server kycGrpcServer(
            KycReviewGrpcService service,
            KycGrpcSecurityInterceptor securityInterceptor,
            @Value("${grpc.server.port:9090}") int port,
            @Value("${grpc.server.security.enabled:false}") boolean mtlsEnabled,
            @Value("${grpc.server.security.certificate-chain:}") String certificateChain,
            @Value("${grpc.server.security.private-key:}") String privateKey,
            @Value("${grpc.server.security.trust-cert-collection:}") String trustCertificate)
            throws IOException {
        NettyServerBuilder builder =
                NettyServerBuilder.forPort(port).addService(ServerInterceptors.intercept(service, securityInterceptor));
        if (mtlsEnabled) {
            if (certificateChain.isBlank() || privateKey.isBlank() || trustCertificate.isBlank()) {
                throw new IllegalStateException("gRPC mTLS certificate and trust files are required.");
            }
            SslContext tlsContext = GrpcSslContexts.forServer(new File(certificateChain), new File(privateKey))
                    .trustManager(new File(trustCertificate))
                    .clientAuth(ClientAuth.REQUIRE)
                    .build();
            builder.sslContext(tlsContext);
        }
        return builder.build();
    }
}
