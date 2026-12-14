package com.portfolio.identity.identity;

import com.portfolio.identity.api.identity.ChangeRoleRequest;
import com.portfolio.identity.api.identity.CreateUserRequest;
import com.portfolio.identity.api.identity.SetBlockedRequest;
import com.portfolio.identity.api.identity.UpdateUserRequest;
import com.portfolio.identity.api.identity.UserResponse;
import com.portfolio.identity.api.identity.UserRole;
import com.portfolio.identity.auth.AccessSessionService;
import com.portfolio.identity.auth.RefreshSessionService;
import com.portfolio.identity.shared.ApiException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserMapper userMapper;
    private final RefreshSessionService refreshSessionService;
    private final AccessSessionService accessSessionService;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .map(userMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId) {
        return userMapper.toResponse(requireUser(userId));
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Email already registered");
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(requireRoleEntity(request.role()));
        user.setBlocked(false);
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateUser(UUID userId, UpdateUserRequest request) {
        UserEntity user = requireUser(userId);

        if (request.email() != null && !request.email().isBlank()) {
            String email = normalizeEmail(request.email());
            if (!email.equalsIgnoreCase(user.getEmail())
                    && userRepository.existsByEmailIgnoreCase(email)) {
                throw ApiException.conflict("Email already registered");
            }
            user.setEmail(email);
        }

        if (request.displayName() != null && !request.displayName().isBlank()) {
            user.setDisplayName(request.displayName().trim());
        }

        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
            revokeAllSessions(userId);
        }

        if (request.role() != null) {
            applyRoleChange(user, request.role());
        }

        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse changeRole(UUID userId, ChangeRoleRequest request) {
        UserEntity user = requireUser(userId);
        applyRoleChange(user, request.role());
        return userMapper.toResponse(user);
    }

    @Transactional
    public UserResponse setBlocked(UUID userId, SetBlockedRequest request) {
        UserEntity user = requireUser(userId);
        boolean blocked = request.blocked();
        if (blocked && !user.isBlocked()) {
            if (user.hasRole(UserRole.ADMIN)) {
                ensureNotLastActiveAdmin();
            }
            user.setBlocked(true);
            revokeAllSessions(userId);
        } else if (!blocked) {
            user.setBlocked(false);
        }
        return userMapper.toResponse(user);
    }

    @Transactional
    public void deleteUser(UUID userId) {
        UserEntity user = requireUser(userId);
        if (isActiveAdmin(user)) {
            ensureNotLastActiveAdmin();
        }
        revokeAllSessions(userId);
        userRepository.delete(user);
    }

    private void applyRoleChange(UserEntity user, UserRole newRole) {
        if (isActiveAdmin(user) && newRole != UserRole.ADMIN) {
            ensureNotLastActiveAdmin();
        }
        String currentRole = user.getRole() == null ? null : user.getRole().getCode();
        user.setRole(requireRoleEntity(newRole));
        if (currentRole == null || !currentRole.equals(newRole.name())) {
            revokeAllSessions(user.getId());
        }
    }

    private void revokeAllSessions(UUID userId) {
        refreshSessionService.revokeAllForUser(userId);
        accessSessionService.revokeAllForUser(userId);
    }

    private RoleEntity requireRoleEntity(UserRole role) {
        return roleRepository
                .findByCode(role.name())
                .orElseThrow(() -> ApiException.badRequest("Unknown role: " + role));
    }

    private UserEntity requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
    }

    private void ensureNotLastActiveAdmin() {
        if (userRepository.countActiveUsersWithRole(UserRole.ADMIN.name()) <= 1) {
            throw ApiException.conflict("Cannot demote or block the last active Admin");
        }
    }

    private static boolean isActiveAdmin(UserEntity user) {
        return user.hasRole(UserRole.ADMIN) && !user.isBlocked();
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
