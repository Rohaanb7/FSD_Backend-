package com.example.meeting.dto.common;

import java.time.Instant;
import java.util.Map;

/** Standard error envelope: { success:false, message, status, path, timestamp, errors }. */
public record ApiErrorResponse(
        boolean success,
        String message,
        int status,
        String path,
        Instant timestamp,
        Map<String, String> errors) {
}
