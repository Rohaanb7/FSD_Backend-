package com.example.meeting.controller;

import com.example.meeting.dto.auth.LoginRequestDto;
import com.example.meeting.dto.auth.LoginResponseDto;
import com.example.meeting.dto.auth.RegisterRequestDto;
import com.example.meeting.dto.common.ApiResponse;
import com.example.meeting.dto.user.UserResponseDto;
import com.example.meeting.mapper.DtoMapper;
import com.example.meeting.model.User;
import com.example.meeting.security.JwtAuthenticationFilter;
import com.example.meeting.security.JwtService;
import com.example.meeting.security.UserPrincipal;
import com.example.meeting.service.AuthService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;
    private final boolean secureCookie;
    private final String sameSite;

    public AuthController(AuthService authService,
                          JwtService jwtService,
                          @Value("${app.cookie.secure:false}") boolean secureCookie,
                          @Value("${app.cookie.same-site:Lax}") String sameSite) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.secureCookie = secureCookie;
        this.sameSite = sameSite;
    }

    /** Issues the XSRF-TOKEN cookie and returns its header name and value. */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of(
                "headerName", token.getHeaderName(),
                "token", token.getToken());
    }

    @PostMapping("/register")
    @SecurityRequirement(name = "csrfToken")
    public ResponseEntity<ApiResponse<UserResponseDto>> register(@Valid @RequestBody RegisterRequestDto dto) {
        User user = authService.register(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Registration successful", DtoMapper.user(user)));
    }

    /** Authenticates user and sets the JWT in an HttpOnly cookie. */
    @PostMapping("/login")
    @SecurityRequirement(name = "csrfToken")
    public ResponseEntity<ApiResponse<LoginResponseDto>> login(@Valid @RequestBody LoginRequestDto dto) {
        UserPrincipal principal = authService.login(dto);
        String token = jwtService.generateToken(principal);

        ResponseCookie cookie = accessTokenCookie(token, Duration.ofMillis(jwtService.getExpirationMs()));
        LoginResponseDto body = new LoginResponseDto(DtoMapper.user(principal.getUser()));

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success("Login successful", body));
    }

    @PostMapping("/logout")
    @SecurityRequirement(name = "csrfToken")
    public ResponseEntity<ApiResponse<String>> logout() {
        ResponseCookie cookie = accessTokenCookie("", Duration.ZERO);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.success("Logged out", "Access cookie cleared"));
    }

    private ResponseCookie accessTokenCookie(String value, Duration maxAge) {
        return ResponseCookie.from(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite(sameSite)
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}
