package com.example.meeting.controller;

import com.example.meeting.dto.common.ApiResponse;
import com.example.meeting.dto.common.PageResponseDto;
import com.example.meeting.dto.user.UserResponseDto;
import com.example.meeting.mapper.DtoMapper;
import com.example.meeting.security.UserPrincipal;
import com.example.meeting.service.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "csrfToken")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ApiResponse<UserResponseDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Current user", DtoMapper.user(userService.get(principal.getId())));
    }

    @GetMapping("/participants")
    @PreAuthorize("hasRole('ORGANIZER')")
    public ApiResponse<PageResponseDto<UserResponseDto>> listParticipants(
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success("Participants fetched", userService.listParticipants(page, size));
    }
}
