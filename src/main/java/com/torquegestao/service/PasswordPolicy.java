package com.torquegestao.service;

import com.torquegestao.exception.BusinessException;
import java.nio.charset.StandardCharsets;

/**
 * Regra única de senha para criação, troca e redefinição de contas: 8+ caracteres, ao menos uma
 * letra e um número, e no máximo 72 bytes (limite do bcrypt, que ignoraria o excedente).
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new BusinessException("A senha deve ter pelo menos " + MIN_LENGTH + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new BusinessException("A senha deve ter no máximo " + MAX_BYTES + " bytes");
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            throw new BusinessException("A senha deve conter letras e números");
        }
    }
}
