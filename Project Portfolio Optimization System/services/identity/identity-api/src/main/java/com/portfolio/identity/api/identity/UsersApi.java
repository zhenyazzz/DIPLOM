package com.portfolio.identity.api.identity;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Current-user profile contract ({@code /api/v1/users/me}).
 */
@RequestMapping("/api/v1/users")
public interface UsersApi {

    @GetMapping("/me")
    ResponseEntity<UserResponse> me();

    @PutMapping("/me")
    ResponseEntity<UserResponse> updateMe(@Valid @RequestBody UpdateProfileRequest request);
}
