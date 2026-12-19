package com.torquegestao.service;

import com.torquegestao.domain.AuditLog;
import com.torquegestao.dto.AuditLogResponse;
import com.torquegestao.dto.PageResponse;
import com.torquegestao.repository.AuditLogRepository;
import com.torquegestao.security.AppUserDetails;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trilha de auditoria simples. O registro entra na mesma transação da alteração (se ela falhar, o
 * registro também não existe) e o autor vem do usuário autenticado, na web ou na API.
 */
@Service
@Transactional
public class AuditService {

    public static final String USER = "USER";
    public static final String PART = "PART";
    public static final String CLIENT = "CLIENT";

    private static final int MAX_DETAILS = 2000;

    private final AuditLogRepository logs;

    public AuditService(AuditLogRepository logs) {
        this.logs = logs;
    }

    /** Acumula as diferenças "campo: antes → depois"; campos iguais são ignorados. */
    public static final class Changes {

        private final List<String> lines = new ArrayList<>();

        public Changes field(String name, Object before, Object after) {
            if (!same(before, after)) {
                lines.add(name + ": " + show(before) + " → " + show(after));
            }
            return this;
        }

        /** Para dado pessoal (CPF, telefone...): registra que mudou, sem copiar o valor para o log. */
        public Changes maskedField(String name, Object before, Object after) {
            if (!same(before, after)) {
                lines.add(name + ": alterado");
            }
            return this;
        }

        public Changes note(String text) {
            lines.add(text);
            return this;
        }

        public boolean isEmpty() {
            return lines.isEmpty();
        }

        String render() {
            String text = String.join("; ", lines);
            return text.length() > MAX_DETAILS ? text.substring(0, MAX_DETAILS) : text;
        }

        private static boolean same(Object a, Object b) {
            if (a instanceof BigDecimal x && b instanceof BigDecimal y) {
                return x.compareTo(y) == 0;
            }
            return Objects.equals(a, b);
        }

        private static String show(Object value) {
            if (value == null) {
                return "(vazio)";
            }
            return value instanceof BigDecimal d ? d.stripTrailingZeros().toPlainString() : value.toString();
        }
    }

    public static Changes changes() {
        return new Changes();
    }

    /** Registra uma ação sem diferenças (criação, ativação, troca de senha...). */
    public void record(String entityType, UUID entityId, String action) {
        save(entityType, entityId, action, null);
    }

    /** Registra uma atualização; sem nenhuma diferença real, não grava nada. */
    public void recordUpdate(String entityType, UUID entityId, Changes changes) {
        if (!changes.isEmpty()) {
            save(entityType, entityId, "UPDATE", changes.render());
        }
    }

    public void record(String entityType, UUID entityId, String action, Changes details) {
        save(entityType, entityId, action, details.isEmpty() ? null : details.render());
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> page(String entityType, UUID entityId, Pageable pageable) {
        var page = entityType == null || entityType.isBlank()
                ? logs.findAllByOrderByCreatedAtDesc(pageable)
                : entityId == null
                        ? logs.findByEntityTypeOrderByCreatedAtDesc(entityType.trim().toUpperCase(), pageable)
                        : logs.findByEntityTypeAndEntityIdOrderByCreatedAtDesc(
                                entityType.trim().toUpperCase(), entityId, pageable);
        return PageResponse.from(page.map(AuditLogResponse::from));
    }

    private void save(String entityType, UUID entityId, String action, String details) {
        AuditLog entry = new AuditLog();
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setAction(action);
        entry.setDetails(details);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AppUserDetails actor) {
            entry.setActorId(actor.getId());
            entry.setActorEmail(actor.getEmail());
        }
        logs.save(entry);
    }
}
