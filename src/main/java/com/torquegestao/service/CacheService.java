package com.torquegestao.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Redis: cache do dashboard e contadores de segurança (rate limit e bloqueio de login).
 *
 * <p>O cache do dashboard é "fail-open": sem Redis, a aplicação segue funcionando, apenas sem cache.
 *
 * <p>Os contadores de segurança <strong>não</strong> ficam desprotegidos quando o Redis cai: eles
 * passam a ser contados em memória (Caffeine), por instância da aplicação. Assim o login mantém a
 * proteção contra força bruta mesmo sem Redis; com várias instâncias, cada uma limita por conta
 * própria enquanto o Redis estiver indisponível.
 */
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);

    /** Teto de chaves por janela no fallback em memória: evita crescimento ilimitado sob ataque. */
    private static final long LOCAL_MAX_KEYS = 100_000;

    /**
     * INCR + EXPIRE em uma única operação atômica no Redis. Feitos em duas chamadas, uma queda entre
     * elas deixaria a chave sem TTL e o bloqueio valeria para sempre. O TTL também é refeito se, por
     * algum motivo, a chave existir sem expiração.
     */
    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 or redis.call('TTL', KEYS[1]) < 0 then
              redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;

    /** Um cache por tamanho de janela (em segundos); cada entrada expira a janela após ser criada. */
    private final ConcurrentHashMap<Integer, Cache<String, AtomicLong>> localCounters = new ConcurrentHashMap<>();

    public CacheService(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String get(String key) {
        try {
            return redis.opsForValue().get(key);
        } catch (RuntimeException ex) {
            log.warn("Redis indisponível (get {}): {}", key, ex.getMessage());
            return null;
        }
    }

    public void set(String key, String value, int ttlSeconds) {
        try {
            redis.opsForValue().set(key, value, Duration.ofSeconds(ttlSeconds));
        } catch (RuntimeException ex) {
            log.warn("Redis indisponível (set {}): {}", key, ex.getMessage());
        }
    }

    public void delete(String key) {
        try {
            redis.delete(key);
        } catch (RuntimeException ex) {
            log.warn("Redis indisponível (delete {}): {}", key, ex.getMessage());
        }
    }

    /** Conta uma tentativa e devolve {@code true} se o limite da janela já foi excedido. */
    public boolean hitRateLimit(String key, int limit, int windowSeconds) {
        return increment(key, windowSeconds) > limit;
    }

    /**
     * Soma 1 ao contador da chave (janela fixa, que começa na primeira contagem) e devolve o novo
     * valor. Usa o Redis e, se ele estiver fora do ar, o contador em memória.
     */
    public long increment(String key, int windowSeconds) {
        try {
            Long count = redis.execute(RATE_LIMIT_SCRIPT, List.of(key), String.valueOf(windowSeconds));
            if (count != null) {
                return count;
            }
        } catch (RuntimeException ex) {
            log.warn("Redis indisponível, contando em memória ({}): {}", key, ex.getMessage());
        }
        return localCounter(key, windowSeconds).incrementAndGet();
    }

    /** Valor atual do contador (0 se não existe ou já expirou), sem alterá-lo. */
    public long count(String key) {
        try {
            String value = redis.opsForValue().get(key);
            if (value != null) {
                return Long.parseLong(value);
            }
        } catch (RuntimeException ex) {
            log.warn("Redis indisponível, lendo contador em memória ({}): {}", key, ex.getMessage());
        }
        return localCounters.values().stream()
                .map(cache -> cache.getIfPresent(key))
                .filter(java.util.Objects::nonNull)
                .mapToLong(AtomicLong::get)
                .max()
                .orElse(0L);
    }

    /** Zera o contador (no Redis e na memória). */
    public void reset(String key) {
        delete(key);
        localCounters.values().forEach(cache -> cache.invalidate(key));
    }

    private AtomicLong localCounter(String key, int windowSeconds) {
        return localCounters
                .computeIfAbsent(windowSeconds, seconds -> Caffeine.newBuilder()
                        .expireAfterWrite(Duration.ofSeconds(seconds))
                        .maximumSize(LOCAL_MAX_KEYS)
                        .build())
                .get(key, k -> new AtomicLong());
    }

    public boolean ping() {
        try {
            var factory = redis.getConnectionFactory();
            if (factory == null) {
                return false;
            }
            try (var connection = factory.getConnection()) {
                return "PONG".equalsIgnoreCase(connection.ping());
            }
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
