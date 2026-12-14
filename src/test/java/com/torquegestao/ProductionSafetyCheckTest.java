package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.torquegestao.config.AppProperties;
import com.torquegestao.config.ProductionSafetyCheck;
import org.junit.jupiter.api.Test;

class ProductionSafetyCheckTest {

    private static AppProperties safe() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("segredo-forte-de-producao-com-mais-de-32-bytes");
        return props;
    }

    @Test
    void configuracaoSeguraPassa() {
        assertDoesNotThrow(() -> ProductionSafetyCheck.verify(safe()));
    }

    @Test
    void segredoJwtPadraoEhRecusado() {
        AppProperties props = safe();
        props.getJwt().setSecret(AppProperties.DEFAULT_JWT_SECRET);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> ProductionSafetyCheck.verify(props));
        assertTrue(ex.getMessage().contains("JWT_SECRET"));
    }

    @Test
    void senhaFracaDoAdminEDadosDemoSaoRecusados() {
        AppProperties props = safe();
        props.getSeed().setAdminPassword(AppProperties.DEFAULT_ADMIN_PASSWORD);
        props.getSeed().setDemoData(true);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> ProductionSafetyCheck.verify(props));
        assertTrue(ex.getMessage().contains("SEED_ADMIN_PASSWORD"));
        assertTrue(ex.getMessage().contains("SEED_DEMO_DATA"));
    }
}
