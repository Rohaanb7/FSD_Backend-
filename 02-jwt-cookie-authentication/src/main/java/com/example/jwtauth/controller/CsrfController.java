package com.example.jwtauth.controller;

import com.example.jwtauth.dto.common.ApiResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class CsrfController {
    /*
     * Call this endpoint before POST/PUT/PATCH/DELETE requests.
     * The CSRF token is not an authentication token and contains no user identity.
     * Response: { "success": true, "message": "...", "data": { "headerName": "X-XSRF-TOKEN", "token": "..." } }
     */
    @GetMapping("/csrf")
    public ApiResponse<Map<String, String>> csrf(CsrfToken csrfToken) {
        return ApiResponse.success("CSRF token issued", Map.of(
                "headerName", csrfToken.getHeaderName(),
                "token", csrfToken.getToken()));
    }
}
