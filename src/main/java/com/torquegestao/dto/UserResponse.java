package com.torquegestao.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.torquegestao.domain.Role;
import com.torquegestao.domain.User;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String name,
        String email,
        Role role,
        @JsonProperty("isActive") boolean active,
        Instant createdAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.isActive(), u.getCreatedAt());
    }
}
