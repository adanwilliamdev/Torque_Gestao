package com.torquegestao.security;

import com.torquegestao.service.LoginAttemptService;
import com.torquegestao.service.LoginAttemptService.Verdict;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protege o formulário de login: limite por IP, por IP + e-mail e bloqueio temporário da conta
 * (ver {@link LoginAttemptService}). Funciona com ou sem Redis.
 */
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private final LoginAttemptService attempts;

    public LoginRateLimitFilter(LoginAttemptService attempts) {
        this.attempts = attempts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod())
                && "/login".equals(request.getServletPath()));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Verdict verdict = attempts.check(request.getRemoteAddr(), request.getParameter("email"));
        if (verdict == Verdict.RATE_LIMITED) {
            response.sendRedirect(request.getContextPath() + "/login?rate");
            return;
        }
        if (verdict == Verdict.LOCKED) {
            response.sendRedirect(request.getContextPath() + "/login?locked");
            return;
        }
        chain.doFilter(request, response);
    }
}
