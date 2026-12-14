package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.torquegestao.exception.BusinessException;
import com.torquegestao.service.PasswordPolicy;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void aceitaSenhaComLetrasENumeros() {
        assertDoesNotThrow(() -> PasswordPolicy.validate("senha123"));
        assertDoesNotThrow(() -> PasswordPolicy.validate("Ação2026ok"));
    }

    @Test
    void recusaSenhaCurta() {
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("abc123"));
    }

    @Test
    void recusaSenhaNula() {
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate(null));
    }

    @Test
    void recusaSenhaSemNumeroOuSemLetra() {
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("somenteletras"));
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate("123456789"));
    }

    @Test
    void recusaSenhaMaiorQueOLimiteDoBcrypt() {
        // 40 caracteres de 2 bytes = 80 bytes (> 72), embora tenha só 40 caracteres.
        String longa = "é".repeat(38) + "a1";
        assertThrows(BusinessException.class, () -> PasswordPolicy.validate(longa));
    }
}
