package com.example.jwtauth.dto.user;

import com.example.jwtauth.model.enums.Role;

import java.time.Instant;
import java.util.Set;

/* What GET /api/users/dashboard returns to the logged-in USER (or ADMIN). */
public record UserDashboardResponse(
        String name,
        String email,
        Set<Role> roles,
        Instant memberSince
) {}
