package com.torquegestao.dto;

import jakarta.validation.constraints.NotNull;

public record UserStatusRequest(@NotNull(message = "Informe se a conta deve ficar ativa") Boolean active) {
}
