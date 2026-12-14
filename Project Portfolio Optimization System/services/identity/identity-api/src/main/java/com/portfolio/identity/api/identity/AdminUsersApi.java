package com.portfolio.identity.api.identity;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;


@RequestMapping("/api/v1/admin/users")
public interface AdminUsersApi {

    @GetMapping
    ResponseEntity<List<UserResponse>> listUsers();

    @GetMapping("/{userId}")
    ResponseEntity<UserResponse> getUser(@PathVariable UUID userId);

    @PostMapping
    ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request);

    @PutMapping("/{userId}")
    ResponseEntity<UserResponse> updateUser(
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserRequest request);

    @PutMapping("/{userId}/role")
    ResponseEntity<UserResponse> changeRole(
            @PathVariable UUID userId,
            @Valid @RequestBody ChangeRoleRequest request);

    @PutMapping("/{userId}/blocked")
    ResponseEntity<UserResponse> setBlocked(
            @PathVariable UUID userId,
            @Valid @RequestBody SetBlockedRequest request);

    @DeleteMapping("/{userId}")
    ResponseEntity<Void> deleteUser(@PathVariable UUID userId);
}
