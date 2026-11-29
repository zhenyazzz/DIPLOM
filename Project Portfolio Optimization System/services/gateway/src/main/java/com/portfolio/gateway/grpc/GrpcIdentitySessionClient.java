package com.portfolio.gateway.grpc;

import com.portfolio.contracts.identity.ActiveSessionRequest;
import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.gateway.security.IdentitySessionClient;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!test")
public class GrpcIdentitySessionClient implements IdentitySessionClient {

    private final IdentityServiceGrpc.IdentityServiceBlockingStub identity;

    public GrpcIdentitySessionClient(@Qualifier("identity") ManagedChannel identityChannel) {
        this.identity = IdentityServiceGrpc.newBlockingStub(identityChannel);
    }

    @Override
    public boolean isSessionActive(String rawAccessToken) {
        if (rawAccessToken == null || rawAccessToken.isBlank()) {
            return false;
        }
        try {
            identity.withDeadlineAfter(3, TimeUnit.SECONDS)
                    .checkActiveSession(ActiveSessionRequest.newBuilder().setAccessToken(rawAccessToken).build());
            return true;
        } catch (StatusRuntimeException ex) {
            log.warn("Identity session check failed: {}", ex.getStatus().getCode());
            return false;
        }
    }
}
