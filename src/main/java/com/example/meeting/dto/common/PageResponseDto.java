package com.example.meeting.dto.common;

import java.util.List;

/** Generic page wrapper used by list endpoints. */
public record PageResponseDto<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {
}
