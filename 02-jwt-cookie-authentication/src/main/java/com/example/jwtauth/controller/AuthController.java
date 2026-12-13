package com.example.jwtauth.controller;

import com.example.jwtauth.dto.auth.LoginRequest;
import com.example.jwtauth.dto.auth.RegisterRequest;
import com.example.jwtauth.dto.common.ApiResponse;
import com.example.jwtauth.security.AuthCookieService;
import com.example.jwtauth.security.AuthTokens;
import com.example.jwtauth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/* The JWTs travel only in HttpOnly cookies; every JSON body is an ApiResponse with "data": null. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuthCookieService cookieService;

    public AuthController(AuthService authService, AuthCookieService cookieService) {
        this.authService = authService;
        this.cookieService = cookieService;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<Void>> register(
            @Valid @RequestBody RegisterRequest request) {
        return cookieResponse(authService.register(request), "Registration successful");
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<Void>> login(
            @Valid @RequestBody LoginRequest request) {
        return cookieResponse(authService.login(request), "Login successful");
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<Void>> refresh(
            @CookieValue(name = AuthCookieService.REFRESH_COOKIE, required = false)
            String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh cookie is missing");
        }
        return cookieResponse(authService.refresh(refreshToken), "Tokens refreshed");
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout() {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieService.clearAccessCookie().toString())
                .header(HttpHeaders.SET_COOKIE, cookieService.clearRefreshCookie().toString())
                .body(ApiResponse.success("Logged out"));
    }

    private ResponseEntity<ApiResponse<Void>> cookieResponse(AuthTokens tokens, String message) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookieService.accessCookie(tokens.accessToken()).toString())
                .header(HttpHeaders.SET_COOKIE, cookieService.refreshCookie(tokens.refreshToken()).toString())
                .body(ApiResponse.success(message));
    }
}
