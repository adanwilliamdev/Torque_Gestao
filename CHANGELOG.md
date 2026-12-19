# Changelog

## Não lançado

### Segurança
- **Rate limit sem Redis:** os contadores de login e refresh passam a contar em memória (Caffeine)
  quando o Redis está fora do ar ou não foi configurado, em vez de liberar tudo (fail-open).
- **Password spraying:** novo limite só por IP (`LOGIN_IP_RATE_LIMIT_ATTEMPTS`, padrão 30 por janela)
  além do limite por IP + e-mail.
- **Bloqueio temporário por conta:** após `LOGIN_LOCKOUT_MAX_FAILURES` (5) senhas erradas para o mesmo
  e-mail, o login é recusado por `LOGIN_LOCKOUT_SECONDS` (900), de qualquer IP. Vale também para
  e-mails inexistentes, para não revelar quais contas existem. Web (`/login?locked`) e API (429).
- **Content-Security-Policy** na interface web: `script-src 'self'` (sem inline/eval), `object-src 'none'`,
  `frame-ancestors 'none'`, `form-action 'self'`. O script de tema e o botão Imprimir saíram do HTML
  para `theme-init.js` e `print.js`.
- **docker-compose:** Postgres e Redis publicados só em `127.0.0.1`; Redis com senha (`REDIS_PASSWORD`,
  padrão de desenvolvimento `torque-redis-dev`, também o novo padrão do `application.yml`).
- **Auditoria:** tabela `audit_log` (migração V3) com autor, ação e antes → depois para usuários
  (criação, nome/perfil, ativação, troca/redefinição de senha), peças (preços, código, estoque mínimo)
  e clientes. Dados pessoais do cliente (CPF, telefone, e-mail, endereço) registram só "alterado".
  Consulta em `GET /api/audit` (ADMIN).

## 3.1.0

### Novidades
- **Gestão de usuários** (ADMIN): API `GET/PATCH /api/users`, `PATCH /api/users/{id}/status`,
  `POST /api/users/{id}/reset-password` e tela `/users` (criar, editar nome/perfil, ativar/desativar,
  redefinir senha).
- **Troca da própria senha**: `POST /api/auth/change-password` e tela `/account/password`
  (ícone de chave no rodapé do menu). Antes não havia como trocar a senha inicial gerada no seed.
- **Contas a receber**: `GET /api/service-orders/receivables`, tela `/service-orders/receivables`
  e aviso no dashboard com o total em aberto (OS finalizadas ainda não quitadas).
- **Impressão da OS**: `/service-orders/{id}/print` (botão "Imprimir OS" no faturamento), pronta
  para imprimir ou salvar em PDF pelo navegador.
- **Vínculo mecânico ↔ conta** na tela de Mecânicos (campo "Conta de acesso"). Sem esse vínculo,
  um usuário MECHANIC criado pela interface não enxergava nenhuma OS.
- `docker compose --profile app up --build` sobe também a aplicação em container.

### Segurança
- Política única de senha (8+ caracteres, letras e números, máx. 72 bytes) na criação, troca e
  redefinição. Antes o mínimo era 6.
- Desativar conta, trocar ou redefinir senha **revoga todos os refresh tokens** do usuário.
- Proteções contra lockout: ninguém desativa/rebaixa a si mesmo e o sistema sempre mantém ao menos
  um ADMIN ativo.
- Rate limit em `/api/auth/refresh` (`REFRESH_RATE_LIMIT_ATTEMPTS`).
- Limpeza agendada de refresh tokens vencidos (`REFRESH_TOKEN_CLEANUP_INTERVAL`).
- Perfil `prod`: recusa iniciar com segredo JWT padrão, senha de admin fraca ou dados de demo;
  cookie de sessão `Secure`, Swagger desligado e erros sem detalhes.
- Cabeçalhos `Referrer-Policy` e `Permissions-Policy` na interface web; cookie de sessão
  `SameSite=Lax`.
- `FORWARD_HEADERS_STRATEGY` configurável para o rate limit enxergar o IP real atrás de proxy.
- Desligamento gracioso (`server.shutdown: graceful`).

### Outros
- Dependabot para Maven, GitHub Actions e Docker.
- Removido `RegisterRequest` (DTO sem uso desde o fim do autocadastro).

### Compatibilidade
- `POST /api/auth/users` agora exige senha com 8+ caracteres, letras e números (antes: 6+).
  Contas existentes não são afetadas.
- `DashboardStats` ganhou `receivableAmount` e `receivableOrders` (campos novos, aditivo).
