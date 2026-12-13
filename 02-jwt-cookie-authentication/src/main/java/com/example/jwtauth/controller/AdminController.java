package com.example.jwtauth.controller;

import com.example.jwtauth.dto.admin.AdminDashboardResponse;
import com.example.jwtauth.dto.admin.CreateUserRequest;
import com.example.jwtauth.dto.admin.UpdateRolesRequest;
import com.example.jwtauth.dto.common.ApiResponse;
import com.example.jwtauth.dto.user.UserSummaryResponse;
import com.example.jwtauth.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/* Every method here needs ROLE_ADMIN: checked by SecurityConfig (/api/admin/**) and again by @PreAuthorize. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final UserService userService;

    public AdminController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<AdminDashboardResponse> dashboard() {
        return ApiResponse.success("Welcome to the ADMIN dashboard", userService.adminDashboard());
    }

    @GetMapping("/users")
    public ApiResponse<List<UserSummaryResponse>> users() {
        return ApiResponse.success("Users loaded", userService.listUsers());
    }

    // Create a USER or another ADMIN, e.g. { "name": "...", "email": "...", "password": "...", "roles": ["ADMIN"] }
    @PostMapping("/users")
    public ResponseEntity<ApiResponse<UserSummaryResponse>> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User created", userService.createUser(request)));
    }

    @PutMapping("/users/{id}/roles")
    public ApiResponse<UserSummaryResponse> updateRoles(@PathVariable String id,
                                                        @Valid @RequestBody UpdateRolesRequest request,
                                                        @AuthenticationPrincipal UserDetails admin) {
        return ApiResponse.success("Roles updated", userService.updateRoles(id, request.roles(), admin.getUsername()));
    }
}
