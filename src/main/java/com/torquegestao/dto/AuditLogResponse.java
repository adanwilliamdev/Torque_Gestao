package com.torquegestao.dto;

import com.torquegestao.domain.AuditLog;
import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        String entityType,
        UUID entityId,
        String action,
        UUID actorId,
        String actorEmail,
        String details,
        Instant createdAt) {

    public static AuditLogResponse from(AuditLog a) {
        return new AuditLogResponse(a.getId(), a.getEntityType(), a.getEntityId(), a.getAction(),
                a.getActorId(), a.getActorEmail(), a.getDetails(), a.getCreatedAt());
    }
}
