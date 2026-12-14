package com.example.meeting.controller;

import com.example.meeting.dto.common.ApiResponse;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthController {

    @GetMapping({"/", "/api/health"})
    public ApiResponse<Map<String, String>> health() {
        return ApiResponse.success(
                "Service running",
                Map.of("service", "FSD-19 Meeting Scheduling Management System", "status", "UP"));
    }
}
