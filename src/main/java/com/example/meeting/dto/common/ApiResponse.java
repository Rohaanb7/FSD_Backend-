package com.example.meeting.dto.common;

import java.time.Instant;

/** Standard success envelope: { success, message, data, timestamp }. */
public record ApiResponse<T>(
        boolean success,
        String message,
        T data,
        Instant timestamp) {

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, Instant.now());
    }
}
