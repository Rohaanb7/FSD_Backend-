package com.example.jwtauth.controller;

import com.example.jwtauth.dto.common.ApiResponse;
import com.example.jwtauth.dto.user.ProfileResponse;
import com.example.jwtauth.dto.user.UserDashboardResponse;
import com.example.jwtauth.mapper.UserMapper;
import com.example.jwtauth.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserMapper userMapper;
    private final UserService userService;

    public UserController(UserMapper userMapper, UserService userService) {
        this.userMapper = userMapper;
        this.userService = userService;
    }

    // Any authenticated user
    @GetMapping("/profile")
    public ApiResponse<ProfileResponse> profile(@AuthenticationPrincipal UserDetails user) {
        return ApiResponse.success("Profile loaded", userMapper.toProfileResponse(user));
    }

    // USER dashboard: open to USER and ADMIN (an admin is also a user of the application)
    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ApiResponse<UserDashboardResponse> dashboard(@AuthenticationPrincipal UserDetails user) {
        UserDashboardResponse dashboard = userService.userDashboard(user.getUsername());
        return ApiResponse.success("Welcome to your dashboard, " + dashboard.name(), dashboard);
    }
}
