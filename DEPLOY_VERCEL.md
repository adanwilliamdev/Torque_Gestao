# Deploy com Vercel

## Como funciona

A Vercel é serverless e **não executa Java/Spring Boot**. Por isso o deploy tem duas partes:

```
Usuário ──► Vercel ──┬─ /css/*, /js/*  → servidos direto da CDN (public/)
                     └─ todo o resto   → rewrite (proxy) → backend Spring Boot (Render/Railway/Fly)
                                                              └─ PostgreSQL (+ Redis opcional)
```

O visitante usa só o domínio da Vercel. Como tudo passa pelo mesmo domínio, **não há CORS** nem cookie de terceiros.

## 1. Backend (Spring Boot)

Hospede a imagem do `Dockerfile` em Render, Railway ou Fly.io, com um PostgreSQL. Variáveis:

| Variável | Valor |
|---|---|
| `ENVIRONMENT` | `production` |
| `DATABASE_URL` | URL `postgres://...` do provedor (convertida sozinha para JDBC). Alternativa: `DB_URL` em formato JDBC |
| `JWT_SECRET` | 32+ caracteres aleatórios (`openssl rand -base64 48`) |
| `SEED_ADMIN_PASSWORD` | senha forte do admin inicial (obrigatória em produção) |
| `SESSION_COOKIE_SECURE` | `true` |
| `SWAGGER_ENABLED` | `false` (recomendado em produção) |
| `SPRING_DATA_REDIS_URL` | opcional, ex.: `rediss://default:senha@host:6379` (Upstash). Sem Redis o app funciona, sem cache nem rate limit de login |
| `DB_POOL_SIZE` | opcional, padrão `5` |

Confirme que `https://SEU-BACKEND/api/health` responde `{"status":"ok",...}`.

## 2. Vercel

1. **Edite o destino** em `vercel.json` (`rewrites[0].destination`) para a URL do seu backend. O valor atual é `https://torque-gestao.onrender.com`.
2. Importe o repositório na Vercel. Não é preciso configurar nada: `vercel.json` já define `framework: null`, o comando de build (`node scripts/vercel-build.mjs`, que copia `src/main/resources/static` para `public/`) e o diretório de saída.
3. Deploy. Depois, se quiser, aponte seu domínio próprio para o projeto.

## 3. Checklist após o deploy

- [ ] `https://SEU-APP.vercel.app/login` abre com CSS e JS carregando (aba Network: `/css/app.css` vem da Vercel).
- [ ] O login redireciona para `https://SEU-APP.vercel.app/` e **não** para o domínio do backend. Se redirecionar para o backend, o proxy do seu provedor está sobrescrevendo `X-Forwarded-Host`: me avise para ajustarmos.
- [ ] Navegar entre telas mantém a sessão.
- [ ] `https://SEU-APP.vercel.app/api/health` retorna 200.

## Limitações

- **Plano gratuito do backend hiberna** (ex.: Render): o primeiro acesso após inatividade leva dezenas de segundos, e a rotina de expiração de orçamentos (`BudgetExpirationJob`) só roda com o serviço acordado.
- **Sessão do site fica em memória** do backend: um redeploy/reinício desloga os usuários. Para várias instâncias seria preciso Spring Session + Redis.
- Se alterar `src/main/resources/static`, um novo deploy da Vercel é necessário para atualizar a CDN (cache de 1 h).
