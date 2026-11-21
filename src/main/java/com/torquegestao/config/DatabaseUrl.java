package com.torquegestao.config;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Converte a URL de conexão no formato dos provedores ({@code postgres://user:senha@host:5432/db?sslmode=require},
 * usada por Render, Neon, Supabase, Railway...) para o formato JDBC. Classe pura, sem dependência do Spring.
 */
public record DatabaseUrl(String jdbcUrl, String username, String password) {

    public static DatabaseUrl parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("DATABASE_URL vazia");
        }
        String value = raw.trim();
        if (value.startsWith("jdbc:")) {
            return new DatabaseUrl(value, null, null);
        }
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException ex) {
            // Não repete a URL na mensagem: ela contém a senha.
            throw new IllegalArgumentException(
                    "DATABASE_URL inválida (caracteres especiais na senha precisam estar codificados com %XX)");
        }
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw new IllegalArgumentException("DATABASE_URL deve começar com postgres://, postgresql:// ou jdbc:");
        }
        if (uri.getHost() == null) {
            throw new IllegalArgumentException("DATABASE_URL sem host");
        }
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        String jdbc = "jdbc:postgresql://" + uri.getHost() + ":" + port + path + query;

        String user = null;
        String pass = null;
        String info = uri.getUserInfo(); // já decodificado
        if (info != null) {
            int colon = info.indexOf(':');
            user = colon < 0 ? info : info.substring(0, colon);
            pass = colon < 0 ? null : info.substring(colon + 1);
        }
        return new DatabaseUrl(jdbc, user, pass);
    }
}
