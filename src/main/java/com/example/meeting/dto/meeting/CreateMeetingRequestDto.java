package com.example.meeting.dto.meeting;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record CreateMeetingRequestDto(
        @NotBlank(message = "Meeting title is required")
        @Size(min = 2, max = 150, message = "Title must be between 2 and 150 characters")
        String title,

        @Size(max = 1000, message = "Description must be at most 1000 characters")
        String description,

        @NotNull(message = "meetingDate is required (YYYY-MM-DD)")
        LocalDate meetingDate,

        @NotNull(message = "startTime is required (HH:mm)")
        LocalTime startTime,

        @NotNull(message = "endTime is required (HH:mm)")
        LocalTime endTime,

        List<String> participantIds) {

    @AssertTrue(message = "endTime must be strictly after startTime")
    public boolean isValidTimeRange() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return endTime.isAfter(startTime);
    }
}
