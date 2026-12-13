package com.example.jwtauth.exception;

import com.example.jwtauth.dto.common.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/*
 * Turns every exception into the same ApiErrorResponse JSON shape.
 * Errors from controllers and services arrive here directly. Errors from the security filter chain
 * (not logged in, wrong role, bad CSRF token) are forwarded here by SecurityConfig.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /* @Valid failures: one message per invalid field in "errors". */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validation(MethodArgumentNotValidException e, HttpServletRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        return build(HttpStatus.BAD_REQUEST, "Validation failed", req, errors);
    }

    /* Business errors thrown by the services: 400, 401, 404, 409 ... */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiErrorResponse> status(ResponseStatusException e, HttpServletRequest req) {
        HttpStatus status = HttpStatus.valueOf(e.getStatusCode().value());
        return build(status, e.getReason(), req, Map.of());
    }

    /* Missing or wrong X-XSRF-TOKEN header. More specific than AccessDeniedException, so it wins. */
    @ExceptionHandler(CsrfException.class)
    public ResponseEntity<ApiErrorResponse> csrf(CsrfException e, HttpServletRequest req) {
        return build(HttpStatus.FORBIDDEN, "Invalid or missing CSRF token", req, Map.of());
    }

    /* Wrong role: from @PreAuthorize, or forwarded by SecurityConfig for URL rules. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> accessDenied(AccessDeniedException e, HttpServletRequest req) {
        return build(HttpStatus.FORBIDDEN, "Access denied", req, Map.of());
    }

    /* Wrong e-mail/password at login, or a protected endpoint called without a valid token. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> authentication(AuthenticationException e, HttpServletRequest req) {
        String message = e instanceof InsufficientAuthenticationException
                ? "Authentication required: log in and send a valid access cookie"
                : "Invalid email or password";
        return build(HttpStatus.UNAUTHORIZED, message, req, Map.of());
    }

    /* Malformed JSON, or an unknown enum value such as "roles": ["SUPERUSER"] */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> unreadable(HttpMessageNotReadableException e, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "Malformed JSON or invalid enum value in request body", req, Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> typeMismatch(MethodArgumentTypeMismatchException e, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "Invalid value '" + e.getValue() + "' for parameter '" + e.getName() + "'", req, Map.of());
    }

    /* Unique index on users.email (two registrations with the same e-mail at the same moment). */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<ApiErrorResponse> duplicate(DuplicateKeyException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "Email is already registered", req, Map.of());
    }

    /* Everything else. Spring's own web errors (405, 415, unknown URL ...) keep their status; the rest is 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> other(Exception e, HttpServletRequest req) {
        if (e instanceof ErrorResponse springError) {
            HttpStatus status = HttpStatus.valueOf(springError.getStatusCode().value());
            return build(status, status.getReasonPhrase(), req, Map.of());
        }
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error", req, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String message, HttpServletRequest req,
                                                   Map<String, String> errors) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                false, message, status.value(), req.getRequestURI(), Instant.now(), errors));
    }
}
