package com.torquegestao.config;

import jakarta.annotation.PostConstruct;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configurações da aplicação (prefixo {@code app.*}). */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** Segredo padrão, apenas para desenvolvimento local. */
    public static final String DEFAULT_JWT_SECRET = "torque-dev-jwt-secret-apenas-para-desenvolvimento-local";
    /** Senha fraca conhecida: gera um aviso no log. */
    public static final String DEFAULT_ADMIN_PASSWORD = "admin123";

    private String timezone = "America/Sao_Paulo";
    private Jwt jwt = new Jwt();
    private String corsAllowedOrigins = "http://localhost:8080";
    private int loginRateLimitAttempts = 10;
    private int loginRateLimitWindowSeconds = 60;
    /** Limite de tentativas de login por IP (qualquer e-mail), na mesma janela: barra password spraying. */
    private int loginIpRateLimitAttempts = 30;
    /** Falhas de senha para um mesmo e-mail que disparam o bloqueio temporário da conta. */
    private int loginLockoutMaxFailures = 5;
    /** Duração do bloqueio temporário (e janela de contagem das falhas), em segundos. */
    private int loginLockoutSeconds = 900;
    private int refreshRateLimitAttempts = 30;
    private int dashboardCacheTtlSeconds = 30;
    private Seed seed = new Seed();

    @Getter
    @Setter
    public static class Jwt {
        private String secret = DEFAULT_JWT_SECRET;
        private long expirationMs = 900_000L; // 15 min; renovação via refresh token
        private int refreshTokenDays = 7;
    }

    @Getter
    @Setter
    public static class Seed {
        private boolean enabled = true;
        private String adminEmail = "admin@torquegestao.com";
        /** Vazio = gera uma senha aleatória e a exibe uma única vez no log. */
        private String adminPassword = "";
        /** Popula dados fictícios (clientes, veículos, peças, OS, orçamentos, pagamentos). Desligado por padrão. */
        private boolean demoData = false;
        /** Senha das contas fictícias (recepção, gerência, mecânicos). Vazio = aleatória, exibida uma vez no log. */
        private String demoPassword = "";
    }

    @PostConstruct
    void validate() {
        if (jwt.getSecret().getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET precisa ter pelo menos 32 bytes");
        }
    }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public List<String> corsOrigins() {
        return Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public long accessTokenTtlSeconds() {
        return jwt.getExpirationMs() / 1000;
    }
}
