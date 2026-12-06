package com.portfolio.identity.api.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;


@RequestMapping("/api/v1/auth/sessions")
public interface AccessSessionApi {

    @GetMapping("/active")
    ResponseEntity<AccessSessionResponse> active();
}
