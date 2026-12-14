package com.example.meeting.dto.meeting;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record AssignParticipantsRequestDto(
        @NotEmpty(message = "At least one participantId is required")
        List<String> participantIds) {
}
