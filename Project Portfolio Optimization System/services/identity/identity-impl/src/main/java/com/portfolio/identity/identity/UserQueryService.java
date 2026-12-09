package com.portfolio.identity.identity;

import com.portfolio.identity.api.identity.UpdateProfileRequest;
import com.portfolio.identity.api.identity.UserResponse;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.auth.RefreshSessionService;
import com.portfolio.identity.shared.ApiException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserQueryService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshSessionService refreshSessionService;
    private final AccessSessionService accessSessionService;

    @Transactional(readOnly = true)
    public UserResponse me() {
        return userMapper.toResponse(requireCurrentUser());
    }

    @Transactional
    public UserResponse updateMe(UpdateProfileRequest request) {
        UserEntity user = requireCurrentUser();
        boolean nameChanged = applyDisplayName(user, request.displayName());
        boolean passwordChanged = applyPassword(user, request.currentPassword(), request.newPassword());
        if (!nameChanged && !passwordChanged) {
            throw ApiException.badRequest("Nothing to update");
        }
        if (passwordChanged) {
            refreshSessionService.revokeAllForUser(user.getId());
            accessSessionService.revokeAllForUser(user.getId());
        }
        return userMapper.toResponse(user);
    }

    private boolean applyDisplayName(UserEntity user, String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return false;
        }
        user.setDisplayName(displayName.trim());
        return true;
    }

    private boolean applyPassword(UserEntity user, String currentPassword, String newPassword) {
        boolean hasNew = newPassword != null && !newPassword.isBlank();
        if (!hasNew) {
            return false;
        }
        if (currentPassword == null || currentPassword.isBlank()) {
            throw ApiException.badRequest("Current password is required");
        }
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        return true;
    }

    private UserEntity requireCurrentUser() {
        UUID userId = currentUserId();
        return userRepository.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("User not found"));
    }

    private static UUID currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw ApiException.unauthorized("Authentication required");
        }
        return UUID.fromString(jwt.getSubject());
    }
}
