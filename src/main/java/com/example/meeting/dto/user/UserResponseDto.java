package com.example.meeting.dto.user;

import com.example.meeting.model.enums.Role;
import java.time.Instant;

public record UserResponseDto(
        String id,
        String name,
        String email,
        Role role,
        boolean active,
        Instant createdAt) {
}
