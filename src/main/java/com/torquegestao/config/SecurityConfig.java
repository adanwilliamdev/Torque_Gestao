package com.torquegestao.config;

import com.torquegestao.repository.UserRepository;
import com.torquegestao.security.ApiErrorWriter;
import com.torquegestao.security.JwtAuthenticationFilter;
import com.torquegestao.security.JwtService;
import com.torquegestao.security.LoginRateLimitFilter;
import com.torquegestao.security.SessionUserRefreshFilter;
import com.torquegestao.service.LoginAttemptService;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Duas cadeias de segurança:
 * <ul>
 *   <li>{@code /api/**}: stateless, JWT Bearer, erros em JSON;</li>
 *   <li>demais rotas (interface web): sessão + formulário de login + CSRF.</li>
 * </ul>
 * O controle por papel é feito com {@code @PreAuthorize} nos controllers (ver {@code Access}).
 *
 * <p><strong>Nota sobre CORS:</strong> o bean {@link #corsConfigurationSource(AppProperties)}
 * declara o tipo concreto {@link UrlBasedCorsConfigurationSource} (e não a interface
 * {@code CorsConfigurationSource}) de propósito. O Spring MVC registra automaticamente um
 * {@code mvcHandlerMappingIntrospector}, que também implementa {@code CorsConfigurationSource};
 * se o parâmetro aqui fosse a interface, o Spring encontraria <em>dois</em> beans candidatos e
 * falharia na inicialização. Tipar pelo concreto elimina a ambiguidade, pois o introspector do
 * MVC não é um {@code UrlBasedCorsConfigurationSource}.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Política de conteúdo da interface web. Scripts só de origem própria (sem inline nem eval): é
     * isso que contém um eventual XSS. {@code style-src} ainda aceita estilos inline porque os
     * templates usam {@code style=""} (alturas das barras do dashboard, cores dos avatares); as
     * fontes vêm do Google Fonts.
     */
    static final String CONTENT_SECURITY_POLICY = String.join("; ",
            "default-src 'self'",
            "script-src 'self'",
            "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
            "font-src 'self' https://fonts.gstatic.com",
            "img-src 'self' data:",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    /**
     * Fonte de CORS para a API. Retorna o tipo concreto {@link UrlBasedCorsConfigurationSource}
     * para evitar conflito com o {@code mvcHandlerMappingIntrospector} do Spring MVC, que também
     * implementa a interface {@code CorsConfigurationSource}.
     */
    @Bean
    UrlBasedCorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(props.corsOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    @Order(1)
    SecurityFilterChain apiChain(
            HttpSecurity http,
            JwtService jwtService,
            UserRepository users,
            ApiErrorWriter errorWriter,
            UrlBasedCorsConfigurationSource cors)
            throws Exception {
        http.securityMatcher("/api/**")
                .csrf(AbstractHttpConfigurer::disable)
                // UrlBasedCorsConfigurationSource é um CorsConfigurationSource: aceito pelo
                // configurationSource(...) sem conversão explícita.
                .cors(c -> c.configurationSource(cors))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.OPTIONS, "/api/**").permitAll()
                        .requestMatchers(
                                "/api/health",
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout",
                                "/api/swagger-ui",
                                "/api/swagger-ui/**",
                                "/api/openapi.json",
                                "/api/openapi.json/**")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(errorWriter)
                        .accessDeniedHandler(errorWriter))
                .addFilterBefore(
                        new JwtAuthenticationFilter(jwtService, users),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain webChain(
            HttpSecurity http, UserRepository users, LoginAttemptService loginAttempts)
            throws Exception {
        // Mesmo comportamento do antigo defaultSuccessUrl("/", true) / failureUrl("/login?error"),
        // mas contando falhas e sucessos por conta para o bloqueio temporário.
        var onSuccess = new SavedRequestAwareAuthenticationSuccessHandler();
        onSuccess.setDefaultTargetUrl("/");
        onSuccess.setAlwaysUseDefaultTargetUrl(true);
        var onFailure = new SimpleUrlAuthenticationFailureHandler("/login?error");

        http.authorizeHttpRequests(a -> a
                        .requestMatchers(
                                "/login", "/css/**", "/js/**", "/images/**", "/favicon.ico",
                                "/webjars/**", "/error")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .formLogin(f -> f
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler((request, response, authentication) -> {
                            loginAttempts.recordSuccess(request.getParameter("email"));
                            onSuccess.onAuthenticationSuccess(request, response, authentication);
                        })
                        .failureHandler((request, response, exception) -> {
                            loginAttempts.recordFailure(request.getParameter("email"));
                            onFailure.onAuthenticationFailure(request, response, exception);
                        })
                        .permitAll())
                .logout(l -> l.logoutUrl("/logout").logoutSuccessUrl("/login?logout"))
                .headers(h -> h
                        .frameOptions(f -> f.deny())
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Referrer-Policy", "strict-origin-when-cross-origin"))
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Permissions-Policy", "camera=(), microphone=(), geolocation=()")))
                .addFilterBefore(
                        new LoginRateLimitFilter(loginAttempts),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new SessionUserRefreshFilter(users), AuthorizationFilter.class);
        return http.build();
    }
}