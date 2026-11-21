package com.torquegestao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.torquegestao.config.DatabaseUrl;
import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

    @Test
    void converteUrlDoProvedorParaJdbc() {
        DatabaseUrl r = DatabaseUrl.parse("postgres://app:s3cret@db.example.com:5433/torque?sslmode=require");
        assertThat(r.jdbcUrl()).isEqualTo("jdbc:postgresql://db.example.com:5433/torque?sslmode=require");
        assertThat(r.username()).isEqualTo("app");
        assertThat(r.password()).isEqualTo("s3cret");
    }

    @Test
    void usaPortaPadraoEDecodificaSenha() {
        DatabaseUrl r = DatabaseUrl.parse("postgresql://u:p%40ss%3Aword@host/db");
        assertThat(r.jdbcUrl()).isEqualTo("jdbc:postgresql://host:5432/db");
        assertThat(r.password()).isEqualTo("p@ss:word");
    }

    @Test
    void mantemUrlJdbcIntacta() {
        DatabaseUrl r = DatabaseUrl.parse("jdbc:postgresql://localhost:5432/torque");
        assertThat(r.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost:5432/torque");
        assertThat(r.username()).isNull();
    }

    @Test
    void rejeitaEsquemaInvalidoSemVazarSegredo() {
        assertThatThrownBy(() -> DatabaseUrl.parse("mysql://u:segredo@h/db"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("segredo");
    }
}
