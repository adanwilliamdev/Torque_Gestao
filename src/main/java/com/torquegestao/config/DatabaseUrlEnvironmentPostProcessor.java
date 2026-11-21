package com.torquegestao.config;

import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Aceita a variável {@code DATABASE_URL} (padrão de Render, Neon, Supabase, Railway) e a traduz para
 * {@code spring.datasource.*}. Valores explícitos têm prioridade: se {@code DB_URL} ou
 * {@code SPRING_DATASOURCE_URL} existirem, nada é alterado; {@code DB_USER}/{@code DB_PASSWORD}
 * também prevalecem sobre as credenciais embutidas na URL.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "databaseUrlFromEnv";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        String raw = env.getProperty("DATABASE_URL");
        if (raw == null || raw.isBlank()
                || has(env, "DB_URL") || has(env, "SPRING_DATASOURCE_URL")) {
            return;
        }
        DatabaseUrl parsed = DatabaseUrl.parse(raw);
        Map<String, Object> props = new HashMap<>();
        props.put("spring.datasource.url", parsed.jdbcUrl());
        if (parsed.username() != null && !has(env, "DB_USER")) {
            props.put("spring.datasource.username", parsed.username());
        }
        if (parsed.password() != null && !has(env, "DB_PASSWORD")) {
            props.put("spring.datasource.password", parsed.password());
        }
        env.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, props));
    }

    private static boolean has(ConfigurableEnvironment env, String key) {
        String v = env.getProperty(key);
        return v != null && !v.isBlank();
    }
}
