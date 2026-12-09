package com.portfolio.identity.grpc;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.common.security.jwt.AccessTokenVerifier;
import com.portfolio.contracts.identity.ActiveSession;
import com.portfolio.contracts.identity.ActiveSessionRequest;
import com.portfolio.contracts.identity.IdentityServiceGrpc;
import com.portfolio.contracts.identity.Participant;
import com.portfolio.contracts.identity.ParticipantId;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.identity.UserEntity;
import com.portfolio.identity.identity.UserRepository;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class IdentityGrpcService extends IdentityServiceGrpc.IdentityServiceImplBase {

    private final UserRepository users;
    private final AccessSessionService sessions;
    private final AccessTokenVerifier tokens;

    @Override
    public void getParticipant(ParticipantId request, StreamObserver<Participant> responseObserver) {
        UUID id;
        try {
            id = UUID.fromString(request.getId());
        } catch (IllegalArgumentException ex) {
            responseObserver.onError(Status.INVALID_ARGUMENT.withDescription("BAD_ID").asRuntimeException());
            return;
        }
        UserEntity user = users.findById(id).orElse(null);
        if (user == null) {
            responseObserver.onError(Status.NOT_FOUND.withDescription("PARTICIPANT_NOT_FOUND").asRuntimeException());
            return;
        }
        responseObserver.onNext(Participant.newBuilder()
                .setId(user.getId().toString())
                .setDisplayName(user.getDisplayName())
                .setEmail(user.getEmail())
                .setRole(user.getRole().getCode())
                .setBlocked(user.isBlocked())
                .build());
        responseObserver.onCompleted();
    }

    @Override
    public void checkActiveSession(ActiveSessionRequest request, StreamObserver<ActiveSession> responseObserver) {
        AccessTokenClaims claims;
        try {
            claims = tokens.verify(request.getAccessToken());
        } catch (IllegalArgumentException ex) {
            responseObserver.onError(Status.UNAUTHENTICATED.withDescription("INVALID_TOKEN").asRuntimeException());
            return;
        }
        if (claims.jti() == null || claims.jti().isBlank()) {
            responseObserver.onError(Status.UNAUTHENTICATED.withDescription("MISSING_JTI").asRuntimeException());
            return;
        }
        AccessSessionService.SessionPayload session = sessions.requireActive(claims.jti());
        if (session == null || !session.userId().equals(claims.subject())) {
            responseObserver.onError(Status.UNAUTHENTICATED.withDescription("SESSION_INACTIVE").asRuntimeException());
            return;
        }
        UserEntity user = users.findById(session.userId()).orElse(null);
        if (user == null || user.isBlocked()) {
            responseObserver.onError(Status.UNAUTHENTICATED.withDescription("USER_BLOCKED").asRuntimeException());
            return;
        }
        String currentRole = user.getRole() == null ? null : user.getRole().getCode();
        if (currentRole == null || !currentRole.equals(session.role())) {
            responseObserver.onError(Status.UNAUTHENTICATED.withDescription("ROLE_STALE").asRuntimeException());
            return;
        }
        responseObserver.onNext(ActiveSession.newBuilder()
                .setJti(claims.jti())
                .setUserId(session.userId().toString())
                .setRole(session.role())
                .build());
        responseObserver.onCompleted();
    }
}
