package com.torquegestao.service;

import com.torquegestao.repository.RefreshTokenRepository;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Apaga refresh tokens vencidos há mais de um dia; sem isso a tabela só cresce. O DELETE é
 * idempotente, então várias instâncias rodando juntas não causam problema.
 */
@Component
public class RefreshTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);
    static final Duration GRACE = Duration.ofDays(1);

    private final RefreshTokenRepository refreshTokens;
    private final TransactionTemplate tx;

    public RefreshTokenCleanupJob(RefreshTokenRepository refreshTokens, TransactionTemplate tx) {
        this.refreshTokens = refreshTokens;
        this.tx = tx;
    }

    @Scheduled(
            fixedDelayString = "${app.refresh-token-cleanup-interval:PT6H}",
            initialDelayString = "PT2M")
    public void purgeExpiredTokens() {
        try {
            Integer removed = tx.execute(status -> refreshTokens.deleteExpiredBefore(Instant.now().minus(GRACE)));
            if (removed != null && removed > 0) {
                log.info("{} refresh token(s) vencido(s) removido(s)", removed);
            }
        } catch (RuntimeException ex) {
            log.warn("Falha ao limpar refresh tokens vencidos: {}", ex.getMessage());
        }
    }
}
