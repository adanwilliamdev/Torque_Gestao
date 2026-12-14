package com.torquegestao.web.form;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResetPasswordForm {

    @NotBlank(message = "Nova senha é obrigatória")
    private String newPassword;

    @NotBlank(message = "Confirme a nova senha")
    private String confirmPassword;
}
