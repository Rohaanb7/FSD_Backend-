package com.example.meeting.mapper;

import com.example.meeting.dto.meeting.MeetingActorDto;
import com.example.meeting.dto.meeting.MeetingResponseDto;
import com.example.meeting.dto.meeting.ParticipantAssignmentDto;
import com.example.meeting.dto.user.UserResponseDto;
import com.example.meeting.model.Meeting;
import com.example.meeting.model.User;
import java.util.List;

/** Converts MongoDB documents into safe API response DTOs. */
public final class DtoMapper {

    private DtoMapper() {
    }

    public static UserResponseDto user(User u) {
        return new UserResponseDto(
                u.getId(),
                u.getName(),
                u.getEmail(),
                u.getRole(),
                Boolean.TRUE.equals(u.getActive()),
                u.getCreatedAt());
    }

    public static MeetingResponseDto meeting(Meeting m) {
        MeetingActorDto organizer = m.getOrganizer() == null
                ? null
                : new MeetingActorDto(
                        m.getOrganizer().getUserId(),
                        m.getOrganizer().getName(),
                        m.getOrganizer().getEmail());

        List<ParticipantAssignmentDto> participants = m.getParticipants() == null
                ? List.of()
                : m.getParticipants().stream()
                        .map(p -> new ParticipantAssignmentDto(
                                p.getUserId(),
                                p.getName(),
                                p.getEmail(),
                                p.getAssignedAt()))
                        .toList();

        return new MeetingResponseDto(
                m.getId(),
                m.getTitle(),
                m.getDescription(),
                m.getMeetingDate(),
                m.getStartTime(),
                m.getEndTime(),
                organizer,
                participants,
                m.getCreatedAt(),
                m.getUpdatedAt(),
                m.getVersion());
    }
}
