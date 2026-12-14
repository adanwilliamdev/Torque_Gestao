package com.torquegestao.api;

import com.torquegestao.dto.ResetPasswordRequest;
import com.torquegestao.dto.UpdateUserRequest;
import com.torquegestao.dto.UserResponse;
import com.torquegestao.dto.UserStatusRequest;
import com.torquegestao.security.Access;
import com.torquegestao.security.AppUserDetails;
import com.torquegestao.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestão de contas de acesso. Restrito a ADMIN; a criação continua em {@code POST /api/auth/users}. */
@Tag(name = "Usuários")
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    private final UserService users;

    public UserApiController(UserService users) {
        this.users = users;
    }

    @GetMapping
    @PreAuthorize(Access.ADMIN_ONLY)
    public List<UserResponse> list() {
        return users.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize(Access.ADMIN_ONLY)
    public UserResponse get(@PathVariable UUID id) {
        return users.get(id);
    }

    @PatchMapping("/{id}")
    @PreAuthorize(Access.ADMIN_ONLY)
    public UserResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest data,
            @AuthenticationPrincipal AppUserDetails actor) {
        return users.update(id, data.name(), data.role(), actor.getId());
    }

    /** Ativa ou desativa a conta; desativar encerra as sessões do usuário. */
    @PatchMapping("/{id}/status")
    @PreAuthorize(Access.ADMIN_ONLY)
    public UserResponse setStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UserStatusRequest data,
            @AuthenticationPrincipal AppUserDetails actor) {
        return users.setActive(id, data.active(), actor.getId());
    }

    @PostMapping("/{id}/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(Access.ADMIN_ONLY)
    public void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest data) {
        users.resetPassword(id, data.newPassword());
    }
}
