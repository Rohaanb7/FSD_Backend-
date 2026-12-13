package com.example.jwtauth.dto.common;

import java.time.Instant;

/* Standard success envelope: { success, message, data, timestamp }. Every controller returns it. */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Instant timestamp) {

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, Instant.now());
    }

    /* For responses that only carry a message, such as logout. "data" is null. */
    public static ApiResponse<Void> success(String message) {
        return new ApiResponse<>(true, message, null, Instant.now());
    }
}
