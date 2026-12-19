package com.torquegestao.service;

import com.torquegestao.config.AppProperties;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Proteção do login contra força bruta, compartilhada pela interface web e pela API.
 *
 * <ul>
 *   <li><strong>Por IP + e-mail:</strong> limita repetição de tentativas contra uma mesma conta;</li>
 *   <li><strong>Só por IP:</strong> barra o <em>password spraying</em> (uma senha comum testada em
 *       muitos e-mails diferentes a partir do mesmo IP);</li>
 *   <li><strong>Bloqueio temporário da conta:</strong> depois de N senhas erradas para o mesmo e-mail,
 *       novas tentativas são recusadas por um tempo, venha o IP que vier (cobre ataque distribuído).</li>
 * </ul>
 *
 * <p>O bloqueio vale para qualquer e-mail informado, exista a conta ou não, para não revelar quais
 * e-mails estão cadastrados. Os contadores usam Redis e, sem ele, memória (ver {@link CacheService}).
 */
@Service
public class LoginAttemptService {

    public enum Verdict {
        ALLOWED,
        /** Limite de tentativas por janela excedido (IP ou IP + e-mail). */
        RATE_LIMITED,
        /** Conta temporariamente bloqueada por excesso de senhas erradas. */
        LOCKED
    }

    private static final int MAX_EMAIL_KEY_LENGTH = 254;

    private final CacheService cache;
    private final AppProperties props;

    public LoginAttemptService(CacheService cache, AppProperties props) {
        this.cache = cache;
        this.props = props;
    }

    /** Conta a tentativa nos limites por IP e por IP + e-mail e informa se ela pode prosseguir. */
    public Verdict check(String ip, String email) {
        String address = ip == null || ip.isBlank() ? "unknown" : ip;
        String mail = normalize(email);
        int window = props.getLoginRateLimitWindowSeconds();

        // Sem curto-circuito: as duas tentativas precisam ser contadas.
        boolean ipLimited = cache.hitRateLimit("rl:login:ip:" + address, props.getLoginIpRateLimitAttempts(), window);
        boolean pairLimited = cache.hitRateLimit(
                "rl:login:" + address + ":" + mail, props.getLoginRateLimitAttempts(), window);
        if (ipLimited || pairLimited) {
            return Verdict.RATE_LIMITED;
        }
        return cache.count(lockKey(mail)) > 0 ? Verdict.LOCKED : Verdict.ALLOWED;
    }

    /** Registra uma senha errada; ao atingir o limite, bloqueia a conta pelo tempo configurado. */
    public void recordFailure(String email) {
        String mail = normalize(email);
        int lockoutSeconds = props.getLoginLockoutSeconds();
        long failures = cache.increment(failKey(mail), lockoutSeconds);
        if (failures >= props.getLoginLockoutMaxFailures()) {
            // Só cria o bloqueio se ele ainda não existe: reincidir não prolonga o prazo.
            if (cache.count(lockKey(mail)) == 0) {
                cache.increment(lockKey(mail), lockoutSeconds);
            }
        }
    }

    /** Login bem-sucedido: zera a contagem de falhas da conta. */
    public void recordSuccess(String email) {
        cache.reset(failKey(normalize(email)));
    }

    static String normalize(String email) {
        if (email == null) {
            return "";
        }
        String mail = email.trim().toLowerCase(Locale.ROOT);
        return mail.length() > MAX_EMAIL_KEY_LENGTH ? mail.substring(0, MAX_EMAIL_KEY_LENGTH) : mail;
    }

    private static String failKey(String mail) {
        return "lg:fail:" + mail;
    }

    private static String lockKey(String mail) {
        return "lg:lock:" + mail;
    }
}
