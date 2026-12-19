package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.torquegestao.config.AppProperties;
import com.torquegestao.security.LoginRateLimitFilter;
import com.torquegestao.service.CacheService;
import com.torquegestao.service.LoginAttemptService;
import com.torquegestao.service.LoginAttemptService.Verdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** Redis fora do ar (todas as chamadas falham): a proteção do login tem que continuar valendo. */
class LoginProtectionTest {

    private CacheService cache;
    private AppProperties props;
    private LoginAttemptService attempts;

    @BeforeEach
    void setUp() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenThrow(new RedisConnectionFailureException("redis fora"));
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("redis fora"));
        when(redis.delete(anyString())).thenThrow(new RedisConnectionFailureException("redis fora"));
        cache = new CacheService(redis);
        props = new AppProperties();
        props.setLoginRateLimitAttempts(10);
        props.setLoginIpRateLimitAttempts(30);
        props.setLoginLockoutMaxFailures(5);
        props.setLoginLockoutSeconds(900);
        attempts = new LoginAttemptService(cache, props);
    }

    @Test
    void semRedisOContadorEmMemoriaAindaLimita() {
        assertFalse(cache.hitRateLimit("k", 3, 60));
        assertFalse(cache.hitRateLimit("k", 3, 60));
        assertFalse(cache.hitRateLimit("k", 3, 60));
        assertTrue(cache.hitRateLimit("k", 3, 60));
        assertEquals(4, cache.count("k"));
        cache.reset("k");
        assertEquals(0, cache.count("k"));
    }

    @Test
    void limitePorIpBarraPasswordSprayingEmEmailsDiferentes() {
        // 30 tentativas, cada uma com um e-mail diferente: nenhuma passa de 1 por par IP+e-mail
        for (int i = 0; i < 30; i++) {
            assertEquals(Verdict.ALLOWED, attempts.check("10.0.0.1", "user" + i + "@x.com"));
        }
        assertEquals(Verdict.RATE_LIMITED, attempts.check("10.0.0.1", "outro@x.com"));
        // outro IP não é afetado
        assertEquals(Verdict.ALLOWED, attempts.check("10.0.0.2", "outro@x.com"));
    }

    @Test
    void limitePorIpMaisEmailContinuaValendo() {
        for (int i = 0; i < 10; i++) {
            assertEquals(Verdict.ALLOWED, attempts.check("10.0.0.1", "a@x.com"));
        }
        assertEquals(Verdict.RATE_LIMITED, attempts.check("10.0.0.1", "A@x.com "));
    }

    @Test
    void contaFicaBloqueadaDepoisDeNSenhasErradasDeQualquerIp() {
        for (int i = 0; i < 4; i++) {
            attempts.recordFailure("alvo@x.com");
        }
        assertEquals(Verdict.ALLOWED, attempts.check("1.1.1.1", "alvo@x.com"));
        attempts.recordFailure("ALVO@x.com");
        assertEquals(Verdict.LOCKED, attempts.check("2.2.2.2", "alvo@x.com"));
        assertEquals(Verdict.ALLOWED, attempts.check("2.2.2.2", "outra@x.com"));
    }

    @Test
    void emailInexistenteTambemBloqueiaParaNaoRevelarCadastro() {
        for (int i = 0; i < 5; i++) {
            attempts.recordFailure("nao-existe@x.com");
        }
        assertEquals(Verdict.LOCKED, attempts.check("3.3.3.3", "nao-existe@x.com"));
    }

    @Test
    void loginBemSucedidoZeraAsFalhas() {
        for (int i = 0; i < 4; i++) {
            attempts.recordFailure("ok@x.com");
        }
        attempts.recordSuccess("ok@x.com");
        attempts.recordFailure("ok@x.com");
        assertEquals(Verdict.ALLOWED, attempts.check("4.4.4.4", "ok@x.com"));
    }

    @Test
    void filtroRedirecionaParaRateELocked() throws Exception {
        var filter = new LoginRateLimitFilter(attempts);

        for (int i = 0; i < 5; i++) {
            attempts.recordFailure("lock@x.com");
        }
        assertEquals("/login?locked", post(filter, "lock@x.com").getRedirectedUrl());

        for (int i = 0; i < 10; i++) {
            post(filter, "rate@x.com");
        }
        assertEquals("/login?rate", post(filter, "rate@x.com").getRedirectedUrl());

        // GET /login não passa pelo filtro
        var get = new MockHttpServletRequest("GET", "/login");
        get.setServletPath("/login");
        var res = new MockHttpServletResponse();
        filter.doFilter(get, res, new MockFilterChain());
        assertEquals(200, res.getStatus());
    }

    private MockHttpServletResponse post(LoginRateLimitFilter filter, String email) throws Exception {
        var req = new MockHttpServletRequest("POST", "/login");
        req.setServletPath("/login");
        req.setRemoteAddr("9.9.9.9");
        req.setParameter("email", email);
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res;
    }
}
