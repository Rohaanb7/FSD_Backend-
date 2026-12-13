package com.example.jwtauth.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class AuthCookieService {
    public static final String ACCESS_COOKIE = "ACCESS_TOKEN";
    public static final String REFRESH_COOKIE = "REFRESH_TOKEN";

    private final boolean secure;
    private final String sameSite;
    private final long accessMaxAgeSeconds;
    private final long refreshMaxAgeSeconds;

    public AuthCookieService(
            @Value("${app.cookie.secure:false}") boolean secure,
            @Value("${app.cookie.same-site:Lax}") String sameSite,
            @Value("${app.jwt.access-expiration-ms:900000}") long accessMs,
            @Value("${app.jwt.refresh-expiration-ms:604800000}") long refreshMs) {
        this.secure = secure;
        this.sameSite = sameSite;
        this.accessMaxAgeSeconds = accessMs / 1000;
        this.refreshMaxAgeSeconds = refreshMs / 1000;
    }

    public ResponseCookie accessCookie(String token) {
        return build(ACCESS_COOKIE, token, "/api", accessMaxAgeSeconds);
    }

    public ResponseCookie refreshCookie(String token) {
        return build(REFRESH_COOKIE, token, "/api/auth", refreshMaxAgeSeconds);
    }

    public ResponseCookie clearAccessCookie() {
        return build(ACCESS_COOKIE, "", "/api", 0);
    }

    public ResponseCookie clearRefreshCookie() {
        return build(REFRESH_COOKIE, "", "/api/auth", 0);
    }

    private ResponseCookie build(String name, String value, String path, long maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(Duration.ofSeconds(maxAge))
                .build();
    }
}
