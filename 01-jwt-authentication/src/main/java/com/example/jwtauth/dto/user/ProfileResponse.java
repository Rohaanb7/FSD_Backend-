package com.example.jwtauth.dto.user;

import java.util.List;

/* What GET /api/users/profile returns: the e-mail and the authorities from the verified JWT. */
public record ProfileResponse(
        String email,
        List<String> authorities
) {}
