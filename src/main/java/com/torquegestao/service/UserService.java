package com.torquegestao.service;

import com.torquegestao.domain.Role;
import com.torquegestao.domain.User;
import com.torquegestao.dto.UserResponse;
import com.torquegestao.exception.BusinessException;
import com.torquegestao.exception.NotFoundException;
import com.torquegestao.repository.RefreshTokenRepository;
import com.torquegestao.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão de contas: perfil, ativação, redefinição e troca de senha. Toda ação que invalida
 * credenciais (desativar, trocar ou redefinir a senha) também encerra os refresh tokens do usuário.
 */
@Service
@Transactional
public class UserService {

    /** Usado quando não há conta atual a preservar na busca de usuários vinculáveis. */
    private static final UUID NO_USER = new UUID(0L, 0L);

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(
            UserRepository users,
            RefreshTokenRepository refreshTokens,
            PasswordEncoder encoder,
            AuditService audit) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.encoder = encoder;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAllByOrderByNameAsc().stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return UserResponse.from(getUser(id));
    }

    /** Contas MECHANIC disponíveis para vincular a um perfil de mecânico (ver {@code MechanicRequest.userId}). */
    @Transactional(readOnly = true)
    public List<UserResponse> linkableMechanicUsers(UUID currentUserId) {
        return users.findLinkableMechanicUsers(currentUserId == null ? NO_USER : currentUserId).stream()
                .map(UserResponse::from)
                .toList();
    }

    public UserResponse update(UUID id, String name, Role role, UUID actingUserId) {
        User user = getUser(id);
        if (user.getRole() != role) {
            if (id.equals(actingUserId)) {
                throw new BusinessException("Você não pode alterar o seu próprio perfil");
            }
            if (user.getRole() == Role.ADMIN && user.isActive()) {
                assertAnotherActiveAdmin();
            }
        }
        var changes = AuditService.changes()
                .field("nome", user.getName(), name.trim())
                .field("perfil", user.getRole(), role);
        user.setName(name.trim());
        user.setRole(role);
        users.saveAndFlush(user);
        audit.recordUpdate(AuditService.USER, id, changes);
        return UserResponse.from(user);
    }

    public UserResponse setActive(UUID id, boolean active, UUID actingUserId) {
        User user = getUser(id);
        if (user.isActive() == active) {
            return UserResponse.from(user);
        }
        if (!active) {
            if (id.equals(actingUserId)) {
                throw new BusinessException("Você não pode desativar a sua própria conta");
            }
            if (user.getRole() == Role.ADMIN) {
                assertAnotherActiveAdmin();
            }
        }
        user.setActive(active);
        users.saveAndFlush(user);
        audit.record(AuditService.USER, id, active ? "ACTIVATE" : "DEACTIVATE");
        if (!active) {
            refreshTokens.revokeAllByUserId(id);
        }
        return UserResponse.from(user);
    }

    /** Definida por um administrador; o usuário precisa entrar de novo em todos os dispositivos. */
    public void resetPassword(UUID id, String newPassword) {
        PasswordPolicy.validate(newPassword);
        User user = getUser(id);
        user.setPasswordHash(encoder.encode(newPassword));
        users.saveAndFlush(user);
        refreshTokens.revokeAllByUserId(id);
        audit.record(AuditService.USER, id, "PASSWORD_RESET");
    }

    public void changeOwnPassword(UUID userId, String currentPassword, String newPassword) {
        User user = getUser(userId);
        boolean currentOk = currentPassword != null
                && currentPassword.getBytes(StandardCharsets.UTF_8).length <= PasswordPolicy.MAX_BYTES
                && encoder.matches(currentPassword, user.getPasswordHash());
        if (!currentOk) {
            throw new BusinessException("Senha atual incorreta");
        }
        PasswordPolicy.validate(newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new BusinessException("A nova senha deve ser diferente da atual");
        }
        user.setPasswordHash(encoder.encode(newPassword));
        users.saveAndFlush(user);
        refreshTokens.revokeAllByUserId(userId);
        audit.record(AuditService.USER, userId, "PASSWORD_CHANGE");
    }

    private User getUser(UUID id) {
        return users.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuário não encontrado com ID: " + id));
    }

    /** Chamado quando o usuário afetado é um ADMIN ativo que deixaria de sê-lo. */
    private void assertAnotherActiveAdmin() {
        if (users.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessException("O sistema precisa de pelo menos um administrador ativo");
        }
    }
}
