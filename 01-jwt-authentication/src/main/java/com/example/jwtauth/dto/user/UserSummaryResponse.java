package com.example.jwtauth.dto.user;

import com.example.jwtauth.model.enums.Role;

import java.time.Instant;
import java.util.Set;

/* A user as the API shows it: no password hash. Used in the admin user list and dashboard. */
public record UserSummaryResponse(
        String id,
        String name,
        String email,
        Set<Role> roles,
        Instant createdAt
) {}
