package com.torquegestao;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.torquegestao.domain.Role;
import com.torquegestao.domain.User;
import com.torquegestao.repository.UserRepository;
import com.torquegestao.security.AppUserDetails;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Gestão de contas: API de usuários, troca de senha e telas web correspondentes. */
class UserManagementIT extends AbstractIntegrationTest {

    private static final String PASSWORD = "senha123";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    // ------------------------------------------------------------------ helpers

    private User createUser(Role role) {
        User u = new User();
        u.setName("Usuário " + role);
        u.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@teste.com");
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRole(role);
        u.setActive(true);
        return users.saveAndFlush(u);
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private ResultActions loginAttempt(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password))));
    }

    private ResultActions call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder,
            String token, Object body) throws Exception {
        builder.header("Authorization", "Bearer " + token);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(builder);
    }

    private static AppUserDetails principal(User u) {
        return new AppUserDetails(u);
    }

    // ------------------------------------------------------------------ troca da própria senha

    @Test
    void trocarSenhaEncerraSessoesEValeNoProximoLogin() throws Exception {
        User u = createUser(Role.RECEPTIONIST);
        JsonNode session = login(u.getEmail(), PASSWORD);
        String token = session.get("token").asText();
        String refresh = session.get("refreshToken").asText();

        call(post("/api/auth/change-password"), token,
                Map.of("currentPassword", PASSWORD, "newPassword", "novaSenha9"))
                .andExpect(status().isNoContent());

        // refresh token antigo foi revogado
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", refresh))))
                .andExpect(status().isBadRequest());
        loginAttempt(u.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        login(u.getEmail(), "novaSenha9");
    }

    @Test
    void trocarSenhaComSenhaAtualErradaRetorna400() throws Exception {
        User u = createUser(Role.RECEPTIONIST);
        String token = login(u.getEmail(), PASSWORD).get("token").asText();

        call(post("/api/auth/change-password"), token,
                Map.of("currentPassword", "errada123", "newPassword", "novaSenha9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Senha atual incorreta")));
    }

    @Test
    void novaSenhaSemNumeroRetorna400ESenhaCurtaRetorna422() throws Exception {
        User u = createUser(Role.RECEPTIONIST);
        String token = login(u.getEmail(), PASSWORD).get("token").asText();

        call(post("/api/auth/change-password"), token,
                Map.of("currentPassword", PASSWORD, "newPassword", "somenteletras"))
                .andExpect(status().isBadRequest());
        call(post("/api/auth/change-password"), token,
                Map.of("currentPassword", PASSWORD, "newPassword", "a1"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void trocarSenhaExigeAutenticacao() throws Exception {
        mvc.perform(post("/api/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("currentPassword", "x", "newPassword", "novaSenha9"))))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ API de usuários (ADMIN)

    @Test
    void somenteAdminListaUsuarios() throws Exception {
        String admin = login(createUser(Role.ADMIN).getEmail(), PASSWORD).get("token").asText();
        String recep = login(createUser(Role.RECEPTIONIST).getEmail(), PASSWORD).get("token").asText();

        call(get("/api/users"), admin, null).andExpect(status().isOk()).andExpect(jsonPath("$[0].email").isNotEmpty());
        call(get("/api/users"), recep, null).andExpect(status().isForbidden());
    }

    @Test
    void adminRedefineSenhaDeOutroUsuario() throws Exception {
        String admin = login(createUser(Role.ADMIN).getEmail(), PASSWORD).get("token").asText();
        User alvo = createUser(Role.MANAGER);

        call(post("/api/users/" + alvo.getId() + "/reset-password"), admin, Map.of("newPassword", "redefinida7"))
                .andExpect(status().isNoContent());

        loginAttempt(alvo.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        login(alvo.getEmail(), "redefinida7");
    }

    @Test
    void desativarContaDerrubaTokenESessoes() throws Exception {
        String admin = login(createUser(Role.ADMIN).getEmail(), PASSWORD).get("token").asText();
        User alvo = createUser(Role.RECEPTIONIST);
        JsonNode session = login(alvo.getEmail(), PASSWORD);

        call(patch("/api/users/" + alvo.getId() + "/status"), admin, Map.of("active", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive", is(false)));

        // access token (checado no banco a cada requisição), login e refresh: todos recusados
        call(get("/api/clients"), session.get("token").asText(), null).andExpect(status().isUnauthorized());
        loginAttempt(alvo.getEmail(), PASSWORD).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("refreshToken", session.get("refreshToken").asText()))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminNaoDesativaNemRebaixaASiMesmo() throws Exception {
        User self = createUser(Role.ADMIN);
        String admin = login(self.getEmail(), PASSWORD).get("token").asText();

        call(patch("/api/users/" + self.getId() + "/status"), admin, Map.of("active", false))
                .andExpect(status().isBadRequest());
        call(patch("/api/users/" + self.getId()), admin, Map.of("name", "Eu", "role", "MANAGER"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminAlteraNomeEPerfilDeOutroUsuario() throws Exception {
        String admin = login(createUser(Role.ADMIN).getEmail(), PASSWORD).get("token").asText();
        User alvo = createUser(Role.RECEPTIONIST);

        call(patch("/api/users/" + alvo.getId()), admin, Map.of("name", "Nome Novo", "role", "MANAGER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Nome Novo")))
                .andExpect(jsonPath("$.role", is("MANAGER")));
    }

    @Test
    void criacaoPelaApiAgoraExigeSenhaComLetrasENumeros() throws Exception {
        String admin = login(createUser(Role.ADMIN).getEmail(), PASSWORD).get("token").asText();
        Map<String, String> fraca = Map.of("name", "Novo", "email", "n-" + UUID.randomUUID() + "@teste.com",
                "password", "somenteletras", "role", "MANAGER");
        call(post("/api/auth/users"), admin, fraca).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ cabeçalhos de segurança (web)

    @Test
    void paginasWebTrazCabecalhosDeSeguranca() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", containsString("camera=()")))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    // ------------------------------------------------------------------ telas web

    @Test
    void telasDeUsuariosRenderizamParaAdminEFicamBloqueadasParaOutros() throws Exception {
        User adminUser = createUser(Role.ADMIN);
        User alvo = createUser(Role.RECEPTIONIST);
        var admin = user(principal(adminUser));

        for (String path : new String[] {"/users", "/users/new", "/users/" + alvo.getId() + "/edit",
                "/users/" + alvo.getId() + "/password", "/account/password", "/service-orders/receivables"}) {
            mvc.perform(get(path).with(admin))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith("text/html"));
        }
        mvc.perform(get("/users").with(user(principal(createUser(Role.MANAGER)))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/users").with(user(principal(createUser(Role.MECHANIC)))))
                .andExpect(status().isForbidden());
    }

    @Test
    void criarUsuarioPelaTelaRedirecionaParaALista() throws Exception {
        var admin = user(principal(createUser(Role.ADMIN)));
        String email = "web-" + UUID.randomUUID() + "@teste.com";

        mvc.perform(post("/users").with(admin).with(csrf())
                        .param("name", "Usuário Web").param("email", email)
                        .param("role", "RECEPTIONIST").param("password", "senhaWeb1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/users"));
        org.junit.jupiter.api.Assertions.assertTrue(users.findByEmail(email).isPresent());
    }

    @Test
    void criarUsuarioComSenhaFracaVoltaComMensagem() throws Exception {
        var admin = user(principal(createUser(Role.ADMIN)));

        mvc.perform(post("/users").with(admin).with(csrf())
                        .param("name", "Fraco").param("email", "f-" + UUID.randomUUID() + "@teste.com")
                        .param("role", "RECEPTIONIST").param("password", "somenteletras"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("letras e números")));
    }

    @Test
    void trocarSenhaPelaTelaFunciona() throws Exception {
        User u = createUser(Role.RECEPTIONIST);
        var me = user(principal(u));

        mvc.perform(post("/account/password").with(me).with(csrf())
                        .param("currentPassword", PASSWORD).param("newPassword", "outraSenha5")
                        .param("confirmPassword", "outraSenha5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        login(u.getEmail(), "outraSenha5");
    }

    @Test
    void trocarSenhaPelaTelaComConfirmacaoDiferenteVoltaComErro() throws Exception {
        var me = user(principal(createUser(Role.RECEPTIONIST)));

        mvc.perform(post("/account/password").with(me).with(csrf())
                        .param("currentPassword", PASSWORD).param("newPassword", "outraSenha5")
                        .param("confirmPassword", "diferente5"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("A confirmação não confere")));
    }
}
