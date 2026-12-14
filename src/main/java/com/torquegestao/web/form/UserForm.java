package com.torquegestao.web.form;

import com.torquegestao.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** E-mail e senha só valem na criação; na edição o controller os ignora. */
@Getter
@Setter
public class UserForm {

    @NotBlank(message = "Nome é obrigatório")
    @Size(max = 255, message = "Nome muito longo")
    private String name;

    @Email(message = "Email inválido")
    private String email;

    @NotNull(message = "Perfil é obrigatório")
    private Role role;

    private String password;
}
