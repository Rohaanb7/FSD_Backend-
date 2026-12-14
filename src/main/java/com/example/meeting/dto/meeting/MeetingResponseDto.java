package com.example.meeting.dto.meeting;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record MeetingResponseDto(
        String id,
        String title,
        String description,
        LocalDate meetingDate,
        LocalTime startTime,
        LocalTime endTime,
        MeetingActorDto organizer,
        List<ParticipantAssignmentDto> participants,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
