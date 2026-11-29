package com.portfolio.gateway.grpc;

import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.identity.Participant;
import com.portfolio.contracts.identity.ParticipantId;
import com.portfolio.gateway.catalog.exception.CatalogValidationException;
import com.portfolio.gateway.catalog.model.ParticipantCard;
import com.portfolio.gateway.catalog.port.ParticipantDirectory;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class GrpcParticipantDirectory implements ParticipantDirectory {

    private final IdentityServiceGrpc.IdentityServiceBlockingStub identity;

    public GrpcParticipantDirectory(@Qualifier("identity") ManagedChannel identityChannel) {
        this.identity = IdentityServiceGrpc.newBlockingStub(identityChannel);
    }

    @Override
    public Optional<ParticipantCard> findById(UUID id) {
        try {
            Participant participant = identity
                    .withDeadlineAfter(3, TimeUnit.SECONDS)
                    .getParticipant(ParticipantId.newBuilder().setId(id.toString()).build());
            return Optional.of(new ParticipantCard(UUID.fromString(participant.getId()), participant.getDisplayName()));
        } catch (StatusRuntimeException ex) {
            if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) {
                return Optional.empty();
            }
            throw new CatalogValidationException("Identity lookup failed");
        }
    }
}
