package com.example.meeting.service;

import com.example.meeting.dto.common.PageResponseDto;
import com.example.meeting.dto.meeting.CreateMeetingRequestDto;
import com.example.meeting.dto.meeting.MeetingResponseDto;
import com.example.meeting.exception.BadRequestException;
import com.example.meeting.exception.ConflictException;
import com.example.meeting.exception.ForbiddenException;
import com.example.meeting.exception.ResourceNotFoundException;
import com.example.meeting.mapper.DtoMapper;
import com.example.meeting.model.Meeting;
import com.example.meeting.model.User;
import com.example.meeting.model.enums.Role;
import com.example.meeting.repository.MeetingRepository;
import com.example.meeting.repository.UserRepository;
import com.example.meeting.security.UserPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class MeetingService {

    private final MeetingRepository meetings;
    private final UserRepository users;

    public MeetingService(MeetingRepository meetings, UserRepository users) {
        this.meetings = meetings;
        this.users = users;
    }

    /**
     * Creates a meeting in MongoDB. If initial participantIds are provided,
     * validates roles and overlapping schedules BEFORE persisting anything.
     */
    public MeetingResponseDto createMeeting(CreateMeetingRequestDto dto, UserPrincipal organizerPrincipal) {
        if (!dto.endTime().isAfter(dto.startTime())) {
            throw new BadRequestException("endTime must be strictly after startTime");
        }

        User organizer = organizerPrincipal.getUser();
        Instant now = Instant.now();

        Meeting meeting = new Meeting();
        meeting.setTitle(dto.title().trim());
        meeting.setDescription(dto.description() == null ? "" : dto.description().trim());
        meeting.setMeetingDate(dto.meetingDate());
        meeting.setStartTime(dto.startTime());
        meeting.setEndTime(dto.endTime());
        meeting.setOrganizer(new Meeting.UserSnapshot(
                organizer.getId(), organizer.getName(), organizer.getEmail()));
        meeting.setCreatedAt(now);
        meeting.setUpdatedAt(now);

        if (dto.participantIds() != null && !dto.participantIds().isEmpty()) {
            validateAndAttachParticipants(meeting, dto.participantIds(), now);
        }

        return DtoMapper.meeting(meetings.save(meeting));
    }

    /**
     * Assigns one or more participants to an existing meeting.
     * Critical business rule: rejects ANY overlapping meeting conflict for any participant
     * before saving, preventing partial assignments.
     */
    public MeetingResponseDto assignParticipants(String meetingId, List<String> participantIds) {
        Meeting meeting = findMeetingOrThrow(meetingId);
        Instant now = Instant.now();

        validateAndAttachParticipants(meeting, participantIds, now);
        meeting.setUpdatedAt(now);
        return DtoMapper.meeting(meetings.save(meeting));
    }

    public MeetingResponseDto removeParticipant(String meetingId, String participantId) {
        Meeting meeting = findMeetingOrThrow(meetingId);
        boolean removed = meeting.getParticipantIds().removeIf(id -> id.equals(participantId));
        if (!removed) {
            throw new ResourceNotFoundException("Participant is not assigned to this meeting");
        }
        meeting.getParticipants().removeIf(p -> p.getUserId().equals(participantId));
        meeting.setUpdatedAt(Instant.now());
        return DtoMapper.meeting(meetings.save(meeting));
    }

    public PageResponseDto<MeetingResponseDto> listMeetings(
            UserPrincipal principal,
            Integer page,
            Integer size) {
        int p = Math.max(0, page == null ? 0 : page);
        int n = Math.min(100, Math.max(1, size == null ? 20 : size));

        List<Meeting> source = principal.getUser().getRole() == Role.ORGANIZER
                ? meetings.findAllByOrderByMeetingDateAscStartTimeAsc()
                : meetings.findByParticipantIdsContainingOrderByMeetingDateAscStartTimeAsc(principal.getId());

        List<MeetingResponseDto> mapped = source.stream().map(DtoMapper::meeting).toList();
        int from = Math.min(p * n, mapped.size());
        int to = Math.min(from + n, mapped.size());
        int totalPages = (int) Math.ceil((double) mapped.size() / n);

        return new PageResponseDto<>(
                mapped.subList(from, to),
                p,
                n,
                mapped.size(),
                totalPages,
                p >= Math.max(0, totalPages - 1));
    }

    public MeetingResponseDto getMeeting(String meetingId, UserPrincipal principal) {
        Meeting meeting = findMeetingOrThrow(meetingId);
        if (principal.getUser().getRole() == Role.PARTICIPANT
                && !meeting.getParticipantIds().contains(principal.getId())) {
            throw new ForbiddenException("Access denied: you are not invited to this meeting");
        }
        return DtoMapper.meeting(meeting);
    }

    private Meeting findMeetingOrThrow(String meetingId) {
        return meetings.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
    }

    private void validateAndAttachParticipants(
            Meeting targetMeeting,
            List<String> rawParticipantIds,
            Instant assignedAt) {
        Set<String> uniqueIds = new LinkedHashSet<>();
        for (String id : rawParticipantIds) {
            if (id != null && !id.isBlank()) {
                uniqueIds.add(id.trim());
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new BadRequestException("At least one valid participantId is required");
        }

        List<User> resolvedUsers = new ArrayList<>();
        for (String pid : uniqueIds) {
            User candidate = users.findById(pid)
                    .orElseThrow(() -> new ResourceNotFoundException("Participant not found: " + pid));
            if (candidate.getRole() != Role.PARTICIPANT) {
                throw new BadRequestException(
                        "Only users with role PARTICIPANT can be scheduled (user " + pid + " is " + candidate.getRole() + ")");
            }
            resolvedUsers.add(candidate);
        }

        Map<String, String> conflicts = new LinkedHashMap<>();
        for (User participant : resolvedUsers) {
            if (targetMeeting.getParticipantIds().contains(participant.getId())) {
                conflicts.put(
                        participant.getId(),
                        participant.getName() + " is already assigned to this meeting");
                continue;
            }

            Meeting overlap = findOverlappingMeeting(
                    participant.getId(),
                    targetMeeting.getMeetingDate(),
                    targetMeeting.getStartTime(),
                    targetMeeting.getEndTime(),
                    targetMeeting.getId());
            if (overlap != null) {
                conflicts.put(
                        participant.getId(),
                        "Time conflict for " + participant.getName() + " with '" + overlap.getTitle()
                                + "' (" + overlap.getMeetingDate() + " " + overlap.getStartTime()
                                + "-" + overlap.getEndTime() + ")");
            }
        }

        if (!conflicts.isEmpty()) {
            throw new ConflictException(
                    "Participant scheduling rejected due to overlapping meeting conflict",
                    conflicts);
        }

        for (User participant : resolvedUsers) {
            targetMeeting.getParticipantIds().add(participant.getId());
            targetMeeting.getParticipants().add(new Meeting.ParticipantSnapshot(
                    participant.getId(),
                    participant.getName(),
                    participant.getEmail(),
                    assignedAt));
        }
    }

    /**
     * Checks all meetings for this participant on meetingDate.
     * Two intervals [startA, endA) and [startB, endB) overlap iff startA < endB && startB < endA.
     */
    private Meeting findOverlappingMeeting(
            String participantId,
            LocalDate meetingDate,
            LocalTime newStart,
            LocalTime newEnd,
            String excludeMeetingId) {
        List<Meeting> sameDayMeetings =
                meetings.findByParticipantIdsContainingAndMeetingDate(participantId, meetingDate);

        for (Meeting existing : sameDayMeetings) {
            if (excludeMeetingId != null && excludeMeetingId.equals(existing.getId())) {
                continue;
            }
            boolean overlaps = existing.getStartTime().isBefore(newEnd)
                    && newStart.isBefore(existing.getEndTime());
            if (overlaps) {
                return existing;
            }
        }
        return null;
    }
}
