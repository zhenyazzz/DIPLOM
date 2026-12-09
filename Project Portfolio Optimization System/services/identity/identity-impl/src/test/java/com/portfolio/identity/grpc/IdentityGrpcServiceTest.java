package com.portfolio.identity.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.common.security.jwt.AccessTokenVerifier;
import com.portfolio.contracts.identity.ActiveSession;
import com.portfolio.contracts.identity.ActiveSessionRequest;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.identity.RoleEntity;
import com.portfolio.identity.identity.UserEntity;
import com.portfolio.identity.identity.UserRepository;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class IdentityGrpcServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000021");
    private static final String JTI = "jti-active-1";
    private static final String TOKEN = "access-token";

    @Mock
    private UserRepository users;

    @Mock
    private AccessSessionService sessions;

    @Mock
    private AccessTokenVerifier tokens;

    @InjectMocks
    private IdentityGrpcService service;

    @Test
    void checkActiveSessionRejectsBlockedUser() {
        stubValidSession("INITIATOR");
        UserEntity user = user("INITIATOR", true);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        CapturingObserver<ActiveSession> observer = new CapturingObserver<>();

        service.checkActiveSession(ActiveSessionRequest.newBuilder().setAccessToken(TOKEN).build(), observer);

        assertThat(observer.error).isNotNull();
        assertThat(observer.error.getStatus().getCode()).isEqualTo(Status.Code.UNAUTHENTICATED);
        assertThat(observer.error.getStatus().getDescription()).isEqualTo("USER_BLOCKED");
    }

    @Test
    void checkActiveSessionRejectsMissingUser() {
        stubValidSession("INITIATOR");
        when(users.findById(USER_ID)).thenReturn(Optional.empty());
        CapturingObserver<ActiveSession> observer = new CapturingObserver<>();

        service.checkActiveSession(ActiveSessionRequest.newBuilder().setAccessToken(TOKEN).build(), observer);

        assertThat(observer.error).isNotNull();
        assertThat(observer.error.getStatus().getDescription()).isEqualTo("USER_BLOCKED");
    }

    @Test
    void checkActiveSessionRejectsStaleRole() {
        stubValidSession("INITIATOR");
        UserEntity user = user("ADMIN", false);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        CapturingObserver<ActiveSession> observer = new CapturingObserver<>();

        service.checkActiveSession(ActiveSessionRequest.newBuilder().setAccessToken(TOKEN).build(), observer);

        assertThat(observer.error).isNotNull();
        assertThat(observer.error.getStatus().getDescription()).isEqualTo("ROLE_STALE");
    }

    @Test
    void checkActiveSessionReturnsPayloadWhenRoleMatches() {
        stubValidSession("INITIATOR");
        UserEntity user = user("INITIATOR", false);
        when(users.findById(USER_ID)).thenReturn(Optional.of(user));
        CapturingObserver<ActiveSession> observer = new CapturingObserver<>();

        service.checkActiveSession(ActiveSessionRequest.newBuilder().setAccessToken(TOKEN).build(), observer);

        assertThat(observer.error).isNull();
        assertThat(observer.value).isNotNull();
        assertThat(observer.value.getJti()).isEqualTo(JTI);
        assertThat(observer.value.getUserId()).isEqualTo(USER_ID.toString());
        assertThat(observer.value.getRole()).isEqualTo("INITIATOR");
        assertThat(observer.completed).isTrue();
        verify(sessions).requireActive(JTI);
    }

    private void stubValidSession(String role) {
        Instant now = Instant.now();
        when(tokens.verify(TOKEN))
                .thenReturn(new AccessTokenClaims(
                        USER_ID, JTI, role, List.of(role), "u@example.com", now.minusSeconds(30), now.plusSeconds(600)));
        when(sessions.requireActive(anyString()))
                .thenReturn(new AccessSessionService.SessionPayload(USER_ID, role));
    }

    private static UserEntity user(String roleCode, boolean blocked) {
        RoleEntity role = new RoleEntity();
        role.setId(UUID.randomUUID());
        role.setCode(roleCode);
        role.setName(roleCode);
        UserEntity user = new UserEntity();
        user.setId(USER_ID);
        user.setEmail("u@example.com");
        user.setDisplayName("User");
        user.setPasswordHash("hash");
        user.setRole(role);
        user.setBlocked(blocked);
        return user;
    }

    private static final class CapturingObserver<T> implements StreamObserver<T> {
        private T value;
        private StatusRuntimeException error;
        private boolean completed;

        @Override
        public void onNext(T value) {
            this.value = value;
        }

        @Override
        public void onError(Throwable t) {
            this.error = (StatusRuntimeException) t;
        }

        @Override
        public void onCompleted() {
            this.completed = true;
        }
    }
}
