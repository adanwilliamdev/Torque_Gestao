package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.torquegestao.service.AuditService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AuditChangesTest {

    @Test
    void camposIguaisNaoGeramDiferencaEBigDecimalIgnoraEscala() {
        var c = AuditService.changes()
                .field("nome", "A", "A")
                .field("preço", new BigDecimal("10.0"), new BigDecimal("10.00"));
        assertTrue(c.isEmpty());
    }

    @Test
    void registraAntesEDepois() throws Exception {
        var c = AuditService.changes()
                .field("preço de venda", new BigDecimal("10.00"), new BigDecimal("12.50"))
                .field("fabricante", null, "Bosch");
        assertFalse(c.isEmpty());
        assertEquals("preço de venda: 10 → 12.5; fabricante: (vazio) → Bosch", render(c));
    }

    @Test
    void dadoPessoalNaoVazaParaOLog() throws Exception {
        var c = AuditService.changes().maskedField("cpf", "111.111.111-11", "222.222.222-22");
        assertEquals("cpf: alterado", render(c));
    }

    private static String render(AuditService.Changes c) throws Exception {
        var render = AuditService.Changes.class.getDeclaredMethod("render");
        render.setAccessible(true);
        return (String) render.invoke(c);
    }
}
