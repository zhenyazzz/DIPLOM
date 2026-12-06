package com.portfolio.notify.integration;

import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.identity.Participant;
import com.portfolio.contracts.identity.ParticipantId;
import com.portfolio.contracts.support.GrpcRetry;
import io.grpc.StatusRuntimeException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class IdentityClient {

    private final IdentityServiceGrpc.IdentityServiceBlockingStub identity;

    public Optional<String> findEmail(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        try {
            Participant participant = GrpcRetry.call(() -> identity
                    .withDeadlineAfter(3, TimeUnit.SECONDS)
                    .getParticipant(ParticipantId.newBuilder().setId(userId.toString()).build()));
            String email = participant.getEmail();
            if (email == null || email.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(email.trim());
        } catch (StatusRuntimeException ex) {
            log.warn("Identity lookup failed for {}: {}", userId, ex.getStatus().getCode());
            return Optional.empty();
        }
    }
}
