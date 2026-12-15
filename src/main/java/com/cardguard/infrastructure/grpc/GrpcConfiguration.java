package com.cardguard.infrastructure.grpc;

import com.cardguard.authorization.AuthorizationService;
import com.cardguard.lifecycle.LifecycleService;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import java.io.IOException;
import java.net.InetSocketAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "cardguard.grpc.enabled", havingValue = "true")
public class GrpcConfiguration {
    @Bean(destroyMethod = "shutdownNow")
    Server cardguardGrpc(AuthorizationService authorization, LifecycleService lifecycle,
            @Value("${cardguard.grpc.port:9095}") int port) throws IOException {
        return NettyServerBuilder.forAddress(new InetSocketAddress("127.0.0.1", port))
                .addService(new GrpcAuthorizationEndpoint(authorization, lifecycle))
                .maxInboundMessageSize(64 * 1024)
                .build()
                .start();
    }
}
