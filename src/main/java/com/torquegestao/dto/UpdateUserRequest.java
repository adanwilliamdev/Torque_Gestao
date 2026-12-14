package com.torquegestao.dto;

import com.torquegestao.domain.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @NotBlank(message = "Nome é obrigatório") @Size(max = 255, message = "Nome muito longo") String name,
        @NotNull(message = "Perfil é obrigatório") Role role) {
}
