package com.torquegestao.api;

import com.torquegestao.dto.ChangePasswordRequest;
import com.torquegestao.dto.CreateUserRequest;
import com.torquegestao.dto.LoginRequest;
import com.torquegestao.dto.LoginResponse;
import com.torquegestao.dto.RefreshTokenRequest;
import com.torquegestao.security.Access;
import com.torquegestao.security.AppUserDetails;
import com.torquegestao.service.AuthService;
import com.torquegestao.service.UserService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Autenticação")
@RestController
@RequestMapping("/api/auth")
public class AuthApiController {

    private final AuthService auth;
    private final UserService users;

    public AuthApiController(AuthService auth, UserService users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest data, HttpServletRequest request) {
        return auth.login(data, request.getRemoteAddr());
    }

    @PostMapping("/refresh")
    public LoginResponse refresh(@Valid @RequestBody RefreshTokenRequest data, HttpServletRequest request) {
        return auth.refresh(data, request.getRemoteAddr());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshTokenRequest data) {
        auth.logout(data);
    }

    /** Única forma de criar usuários via API (não há autocadastro). Restrito a ADMIN. */
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Access.ADMIN_ONLY)
    public void createUser(@Valid @RequestBody CreateUserRequest data) {
        auth.createUserByAdmin(data);
    }

    /** Troca a própria senha (exige a atual) e encerra as demais sessões do usuário. */
    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(
            @Valid @RequestBody ChangePasswordRequest data, @AuthenticationPrincipal AppUserDetails user) {
        users.changeOwnPassword(user.getId(), data.currentPassword(), data.newPassword());
    }
}
