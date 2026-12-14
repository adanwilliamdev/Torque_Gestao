package com.torquegestao.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Com o perfil {@code prod}, a aplicação se recusa a iniciar com configurações de desenvolvimento
 * (segredo JWT padrão, senha de admin fraca conhecida, dados fictícios).
 */
@Configuration
@Profile("prod")
public class ProductionSafetyCheck {

    public ProductionSafetyCheck(AppProperties props) {
        verify(props);
    }

    public static void verify(AppProperties props) {
        List<String> problems = new ArrayList<>();
        if (AppProperties.DEFAULT_JWT_SECRET.equals(props.getJwt().getSecret())) {
            problems.add("JWT_SECRET está com o valor padrão de desenvolvimento");
        }
        if (AppProperties.DEFAULT_ADMIN_PASSWORD.equals(props.getSeed().getAdminPassword())) {
            problems.add("SEED_ADMIN_PASSWORD usa uma senha fraca conhecida");
        }
        if (props.getSeed().isDemoData()) {
            problems.add("SEED_DEMO_DATA=true não é permitido em produção");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Configuração insegura para produção: " + String.join("; ", problems));
        }
    }
}
