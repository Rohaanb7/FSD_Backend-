package com.example.meeting.dto.meeting;

import java.time.Instant;

public record ParticipantAssignmentDto(
        String userId,
        String name,
        String email,
        Instant assignedAt) {
}
