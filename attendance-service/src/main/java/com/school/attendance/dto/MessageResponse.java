package com.school.attendance.dto;

import java.time.LocalDateTime;

public record MessageResponse(LocalDateTime timestamp, String message) {

    public static MessageResponse of(String message) {
        return new MessageResponse(LocalDateTime.now(), message);
    }
}
