package com.torquegestao.api;

import com.torquegestao.dto.AuditLogResponse;
import com.torquegestao.dto.PageResponse;
import com.torquegestao.security.Access;
import com.torquegestao.service.AuditService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta da trilha de auditoria (somente leitura, restrito a ADMIN). */
@Tag(name = "Auditoria")
@RestController
@RequestMapping("/api/audit")
public class AuditApiController {

    private static final int MAX_SIZE = 100;

    private final AuditService audit;

    public AuditApiController(AuditService audit) {
        this.audit = audit;
    }

    /** Filtros opcionais: {@code entityType} (USER, PART, CLIENT) e {@code entityId}. Mais recentes primeiro. */
    @GetMapping
    @PreAuthorize(Access.ADMIN_ONLY)
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return audit.page(entityType, entityId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_SIZE)));
    }
}
