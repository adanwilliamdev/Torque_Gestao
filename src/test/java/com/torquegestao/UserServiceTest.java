package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.torquegestao.domain.Role;
import com.torquegestao.domain.User;
import com.torquegestao.exception.BusinessException;
import com.torquegestao.exception.NotFoundException;
import com.torquegestao.repository.RefreshTokenRepository;
import com.torquegestao.repository.UserRepository;
import com.torquegestao.service.AuditService;
import com.torquegestao.service.UserService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Regras de gestão de contas isoladas do Spring e do banco (Mockito). */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository users;
    @Mock RefreshTokenRepository refreshTokens;

    // Custo mínimo: o teste não precisa do custo de produção.
    final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    UserService service;

    final UUID actorId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new UserService(users, refreshTokens, encoder, org.mockito.Mockito.mock(AuditService.class));
    }

    private User user(Role role, boolean active) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setName("Fulano");
        u.setEmail(u.getId() + "@teste.com");
        u.setPasswordHash(encoder.encode("senhaAtual1"));
        u.setRole(role);
        u.setActive(active);
        when(users.findById(u.getId())).thenReturn(Optional.of(u));
        return u;
    }

    // ------------------------------------------------------------------ troca de senha

    @Test
    void trocarSenhaComSenhaAtualCorretaGravaHashNovoERevogaSessoes() {
        User u = user(Role.RECEPTIONIST, true);

        service.changeOwnPassword(u.getId(), "senhaAtual1", "novaSenha2");

        assertTrue(encoder.matches("novaSenha2", u.getPasswordHash()));
        verify(refreshTokens).revokeAllByUserId(u.getId());
    }

    @Test
    void trocarSenhaComSenhaAtualErradaERecusado() {
        User u = user(Role.RECEPTIONIST, true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.changeOwnPassword(u.getId(), "errada123", "novaSenha2"));

        assertEquals("Senha atual incorreta", ex.getMessage());
        assertTrue(encoder.matches("senhaAtual1", u.getPasswordHash()));
        verify(refreshTokens, never()).revokeAllByUserId(any());
    }

    @Test
    void novaSenhaFracaOuIgualAAtualERecusada() {
        User u = user(Role.RECEPTIONIST, true);

        assertThrows(BusinessException.class, () -> service.changeOwnPassword(u.getId(), "senhaAtual1", "curta1"));
        assertThrows(BusinessException.class,
                () -> service.changeOwnPassword(u.getId(), "senhaAtual1", "senhaAtual1"));
        verify(refreshTokens, never()).revokeAllByUserId(any());
    }

    @Test
    void redefinirSenhaAplicaAPoliticaERevogaSessoes() {
        User u = user(Role.MANAGER, true);

        assertThrows(BusinessException.class, () -> service.resetPassword(u.getId(), "semnumeros"));
        verify(refreshTokens, never()).revokeAllByUserId(any());

        service.resetPassword(u.getId(), "outraSenha9");
        assertTrue(encoder.matches("outraSenha9", u.getPasswordHash()));
        verify(refreshTokens).revokeAllByUserId(u.getId());
    }

    @Test
    void usuarioInexistenteDevolveNotFound() {
        UUID id = UUID.randomUUID();
        when(users.findById(id)).thenReturn(Optional.empty());
        assertThrows(NotFoundException.class, () -> service.resetPassword(id, "outraSenha9"));
    }

    // ------------------------------------------------------------------ ativação

    @Test
    void desativarContaRevogaSessoes() {
        User u = user(Role.RECEPTIONIST, true);

        service.setActive(u.getId(), false, actorId);

        assertFalse(u.isActive());
        verify(refreshTokens).revokeAllByUserId(u.getId());
    }

    @Test
    void reativarContaNaoRevogaNada() {
        User u = user(Role.RECEPTIONIST, false);

        service.setActive(u.getId(), true, actorId);

        assertTrue(u.isActive());
        verify(refreshTokens, never()).revokeAllByUserId(any());
    }

    @Test
    void ninguemDesativaASiMesmo() {
        User u = user(Role.ADMIN, true);

        assertThrows(BusinessException.class, () -> service.setActive(u.getId(), false, u.getId()));
        assertTrue(u.isActive());
    }

    @Test
    void ultimoAdministradorAtivoNaoPodeSerDesativado() {
        User admin = user(Role.ADMIN, true);
        when(users.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.setActive(admin.getId(), false, actorId));

        assertEquals("O sistema precisa de pelo menos um administrador ativo", ex.getMessage());
        assertTrue(admin.isActive());
    }

    @Test
    void administradorPodeSerDesativadoQuandoHaOutroAtivo() {
        User admin = user(Role.ADMIN, true);
        when(users.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(2L);

        service.setActive(admin.getId(), false, actorId);

        assertFalse(admin.isActive());
    }

    // ------------------------------------------------------------------ perfil

    @Test
    void ninguemAlteraOProprioPerfil() {
        User admin = user(Role.ADMIN, true);

        assertThrows(BusinessException.class,
                () -> service.update(admin.getId(), "Fulano", Role.MANAGER, admin.getId()));
        assertEquals(Role.ADMIN, admin.getRole());
    }

    @Test
    void ultimoAdministradorNaoPodeSerRebaixado() {
        User admin = user(Role.ADMIN, true);
        when(users.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThrows(BusinessException.class,
                () -> service.update(admin.getId(), "Fulano", Role.MANAGER, actorId));
        assertEquals(Role.ADMIN, admin.getRole());
    }

    @Test
    void atualizarNomeSemMudarPerfilNaoExigeOutroAdmin() {
        User admin = user(Role.ADMIN, true);

        service.update(admin.getId(), "  Novo Nome  ", Role.ADMIN, admin.getId());

        assertEquals("Novo Nome", admin.getName());
    }
}
