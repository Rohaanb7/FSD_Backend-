package com.example.meeting.controller;

import com.example.meeting.dto.common.ApiResponse;
import com.example.meeting.dto.common.PageResponseDto;
import com.example.meeting.dto.meeting.AssignParticipantsRequestDto;
import com.example.meeting.dto.meeting.CreateMeetingRequestDto;
import com.example.meeting.dto.meeting.MeetingResponseDto;
import com.example.meeting.security.UserPrincipal;
import com.example.meeting.service.MeetingService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/meetings")
@SecurityRequirement(name = "csrfToken")
public class MeetingController {

    private final MeetingService meetingService;

    public MeetingController(MeetingService meetingService) {
        this.meetingService = meetingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ORGANIZER')")
    public ResponseEntity<ApiResponse<MeetingResponseDto>> createMeeting(
            @Valid @RequestBody CreateMeetingRequestDto dto,
            @AuthenticationPrincipal UserPrincipal organizer) {
        MeetingResponseDto created = meetingService.createMeeting(dto, organizer);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Meeting scheduled successfully", created));
    }

    /** ORGANIZER sees all scheduled meetings; PARTICIPANT sees only invited meetings. */
    @GetMapping
    public ApiResponse<PageResponseDto<MeetingResponseDto>> listMeetings(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success("Meetings fetched", meetingService.listMeetings(principal, page, size));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('PARTICIPANT')")
    public ApiResponse<PageResponseDto<MeetingResponseDto>> myMeetings(
            @AuthenticationPrincipal UserPrincipal participant,
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success("Assigned meetings fetched", meetingService.listMeetings(participant, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<MeetingResponseDto> getMeeting(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Meeting fetched", meetingService.getMeeting(id, principal));
    }

    @PostMapping("/{id}/participants")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ApiResponse<MeetingResponseDto> assignParticipants(
            @PathVariable String id,
            @Valid @RequestBody AssignParticipantsRequestDto dto) {
        return ApiResponse.success(
                "Participants assigned successfully",
                meetingService.assignParticipants(id, dto.participantIds()));
    }

    @DeleteMapping("/{id}/participants/{participantId}")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ApiResponse<MeetingResponseDto> removeParticipant(
            @PathVariable String id,
            @PathVariable String participantId) {
        return ApiResponse.success(
                "Participant removed successfully",
                meetingService.removeParticipant(id, participantId));
    }
}
