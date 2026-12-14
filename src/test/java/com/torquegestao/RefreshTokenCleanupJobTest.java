package com.torquegestao;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.torquegestao.repository.RefreshTokenRepository;
import com.torquegestao.service.RefreshTokenCleanupJob;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

class RefreshTokenCleanupJobTest {

    /** TransactionTemplate de mentira que apenas executa o callback. */
    private static TransactionTemplate passThrough() {
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<?>) inv.getArgument(0)).doInTransaction(null));
        return tx;
    }

    @Test
    void removeSoTokensVencidosHaMaisDeUmDia() {
        RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
        when(repo.deleteExpiredBefore(any())).thenReturn(3);

        Instant before = Instant.now();
        new RefreshTokenCleanupJob(repo, passThrough()).purgeExpiredTokens();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(repo).deleteExpiredBefore(cutoff.capture());
        // corte = agora - 1 dia (com folga para o relógio)
        assertTrue(cutoff.getValue().isBefore(before.minus(Duration.ofHours(23))));
        assertTrue(cutoff.getValue().isAfter(before.minus(Duration.ofHours(25))));
    }

    @Test
    void falhaNoBancoNaoPropagaParaOAgendador() {
        RefreshTokenRepository repo = mock(RefreshTokenRepository.class);
        when(repo.deleteExpiredBefore(any())).thenThrow(new IllegalStateException("banco fora"));

        assertDoesNotThrow(() -> new RefreshTokenCleanupJob(repo, passThrough()).purgeExpiredTokens());
    }
}
