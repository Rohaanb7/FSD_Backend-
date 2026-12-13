package com.example.jwtauth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;

@Service
public class JwtService {
    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String base64Secret,
            @Value("${app.jwt.access-expiration-ms}") long accessExpirationMs,
            @Value("${app.jwt.refresh-expiration-ms}") long refreshExpirationMs) {
        byte[] keyBytes = java.util.Base64.getDecoder().decode(base64Secret);
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
    }

    public String generateAccessToken(UserDetails user) {
        return generateToken(user, "ACCESS", accessExpirationMs);
    }

    public String generateRefreshToken(UserDetails user) {
        return generateToken(user, "REFRESH", refreshExpirationMs);
    }

    private String generateToken(UserDetails user, String type, long lifetimeMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .claims(Map.of("type", type))
                .subject(user.getUsername())
                .issuedAt(new Date(now))
                .expiration(new Date(now + lifetimeMs))
                .signWith(signingKey)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUsername(String token) {
        return parse(token).getSubject();
    }

    public boolean isValid(String token, UserDetails user, String expectedType) {
        Claims claims = parse(token);
        return user.getUsername().equals(claims.getSubject())
                && expectedType.equals(claims.get("type", String.class))
                && claims.getExpiration() != null
                && claims.getExpiration().after(new Date());
    }

    public long getAccessExpirationSeconds() {
        return accessExpirationMs / 1000;
    }
}
