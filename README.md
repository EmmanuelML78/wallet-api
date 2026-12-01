# Wallet API

A digital wallet REST API in **Java 25 + Spring Boot 4.2**, built with
**hexagonal architecture** and organized by feature. Users open a wallet, top it
up and send money to each other. Every movement is **idempotent**, recorded in a
**ledger**, and safe under **concurrent requests**.

![Java](https://img.shields.io/badge/Java-25_LTS-orange)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-336791)
![License](https://img.shields.io/badge/license-MIT-blue)

**Highlights**

- Domain and use cases in plain Java: no Spring or JPA imports, enforced by ArchUnit tests.
- Money never goes negative and is never lost, even with 20 simultaneous transfers (tested against real PostgreSQL).
- Retried requests with the same `Idempotency-Key` are replayed, never applied twice.
- Every deposit and transfer records a domain event in a **transactional outbox**, so no event is lost and none is emitted for a rolled-back change.
- Consistent [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) errors with a stable `code`.
- Stateless JWT security, OpenAPI docs, Flyway migrations, multi-stage Docker image, Kubernetes manifests and CI.

---

## Quick path

You need **JDK 25** and **Docker**.

```bash
# 1. Start PostgreSQL
docker compose up -d

# 2. Run the API (the "local" profile provides a development JWT secret)
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Open **http://localhost:8080/swagger-ui.html**.

Other ways to run it:

```bash
# Everything in containers (API + PostgreSQL)
docker compose --profile app up -d --build

# No local database at all: a throwaway PostgreSQL via Testcontainers
./mvnw spring-boot:test-run -Dspring-boot.run.profiles=local

# All tests: unit, architecture and integration (needs Docker running)
./mvnw verify
```

On Windows use `mvnw.cmd` instead of `./mvnw`.

## A tour of the API

```bash
# Register two users and get a token for each
curl -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"s3cretpass"}'
curl -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"bob@example.com","password":"s3cretpass"}'

ANA=$(curl -s -X POST localhost:8080/api/auth/token -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"s3cretpass"}' | jq -r .accessToken)
BOB=$(curl -s -X POST localhost:8080/api/auth/token -H 'Content-Type: application/json' \
  -d '{"email":"bob@example.com","password":"s3cretpass"}' | jq -r .accessToken)

# Each user opens a wallet (COP by default; USD is also supported)
curl -X POST localhost:8080/api/wallets -H "Authorization: Bearer $ANA"
BOB_WALLET=$(curl -s -X POST localhost:8080/api/wallets -H "Authorization: Bearer $BOB" | jq -r .id)

# Ana tops up her wallet. Send the same request again: you get 200 and the same deposit.
curl -X POST localhost:8080/api/wallets/me/deposits -H "Authorization: Bearer $ANA" \
  -H 'Idempotency-Key: deposit-001' -H 'Content-Type: application/json' -d '{"amount":150000}'

# Ana sends money to Bob
curl -X POST localhost:8080/api/transfers -H "Authorization: Bearer $ANA" \
  -H 'Idempotency-Key: transfer-001' -H 'Content-Type: application/json' \
  -d "{\"targetWalletId\":\"$BOB_WALLET\",\"amount\":50000}"

# Balance and movement history
curl localhost:8080/api/wallets/me -H "Authorization: Bearer $ANA"
curl 'localhost:8080/api/wallets/me/ledger?page=0&size=20' -H "Authorization: Bearer $ANA"
```

| Method | Path                       | What it does                                          |
|--------|----------------------------|-------------------------------------------------------|
| POST   | `/api/auth/register`       | Create an account                                     |
| POST   | `/api/auth/token`          | Exchange email + password for a bearer token (1 h)    |
| POST   | `/api/wallets`             | Open the caller's wallet (one per user)               |
| GET    | `/api/wallets/me`          | Wallet and current balance                            |
| POST   | `/api/wallets/me/deposits` | Top up (requires `Idempotency-Key`)                   |
| GET    | `/api/wallets/me/ledger`   | Paginated movements, newest first                     |
| POST   | `/api/transfers`           | Send money to another wallet (requires `Idempotency-Key`) |

### Business rules

- A user has at most one wallet; its currency is COP or USD and never changes.
- Amounts are positive with at most two decimals (`10.005` is rejected, not rounded).
- A wallet cannot send money to itself, or to a wallet in another currency.
- One transfer cannot exceed 10,000,000 COP or 2,500 USD.
- The balance can never go below zero.
- Reusing an `Idempotency-Key` with a different payload is rejected with `409`.

### Errors

Every error has the same shape:

```json
{
  "title": "Unprocessable Content",
  "status": 422,
  "detail": "Wallet 33e2f7f5-... has 100000.00 COP but 999999.00 COP was requested",
  "code": "insufficient_funds"
}
```

| Status | When                                                        | Example `code`                          |
|--------|-------------------------------------------------------------|-----------------------------------------|
| 400    | Malformed input                                             | `validation_failed`, `invalid_amount`   |
| 401    | Missing/invalid token or wrong credentials                  | `unauthenticated`, `invalid_credentials`|
| 404    | Wallet not found                                            | `wallet_not_found`                      |
| 409    | Duplicate resource, reused idempotency key, lost race       | `wallet_already_exists`, `concurrent_update` |
| 422    | Valid request that breaks a business rule                   | `insufficient_funds`, `transfer_limit_exceeded` |

---

## Architecture

Hexagonal architecture (ports and adapters), organized **by feature** ("screaming
architecture"): the top-level packages say what the system does, not which
framework it uses.

```mermaid
flowchart LR
    subgraph IN["Inbound adapters"]
        REST["REST controllers<br/>+ validation"]
    end

    subgraph CORE["Application core (plain Java)"]
        direction TB
        PIN(["Input ports<br/>TransferMoneyUseCase, ..."])
        SVC["Use case services<br/>TransferMoneyService, ..."]
        DOM["Domain model<br/>Wallet, Money, Transfer, LedgerEntry"]
        POUT(["Output ports<br/>WalletRepository, WalletEventOutbox, TokenIssuer, ..."])
        PIN --> SVC --> DOM
        SVC --> POUT
    end

    subgraph OUT["Outbound adapters"]
        JPA["JPA adapters<br/>+ outbox, Flyway"]
        SEC["BCrypt, JWT"]
    end

    DB[(PostgreSQL)]

    REST --> PIN
    JPA -. implements .-> POUT
    SEC -. implements .-> POUT
    JPA --> DB
```

Dependencies point **inwards**. The core declares the ports it needs; adapters
implement them. Spring only appears at the edges and in the wiring.

```
src/main/java/io/github/emmanuelml78/walletapi
├── wallet/                    ← feature: wallets, deposits, transfers, ledger
│   ├── domain/                  Wallet, Money, Transfer, events, rules and errors
│   ├── application/
│   │   ├── port/in/             use case interfaces + commands
│   │   ├── port/out/            repository and outbox interfaces
│   │   └── service/             use case implementations
│   └── infrastructure/
│       ├── web/                 REST controllers and DTOs
│       ├── persistence/         JPA entities, Spring Data, adapters
│       ├── outbox/              maps wallet events to outbox rows (JSON contract)
│       └── config/              wiring (composition root)
├── identity/                  ← feature: registration and tokens (same layout)
└── shared/                    ← cross-cutting: base error, transactions, outbox table, security, error handling
```

The two features never import each other (checked by ArchUnit). The wallet only
knows the caller's user id, taken from the JWT subject.

---

## Decisions and trade-offs

**Separate domain and JPA models.** `Wallet` (domain) and `WalletJpaEntity`
(persistence) are different classes with a small mapper. It costs some
duplication, but the domain stays free of persistence concerns such as
`@Version`, no-arg constructors or lazy loading, and the database schema can
change without touching business rules.

**Transactions as a decorator, not `@Transactional` in the core.** Use cases are
plain Java. When wiring them (`WalletConfiguration`), each write use case is
wrapped so it runs through `TransactionalExecutor`: one transaction per call. The
trade-off is a little more wiring code in exchange for a core that is testable
without Spring and honest about where transaction boundaries are.

**Optimistic locking for concurrency.** Each wallet row has a `version`. Two
transfers that read the same balance cannot both commit: the second `UPDATE ...
WHERE version = ?` matches zero rows and fails. The executor then **retries** the
whole use case (up to 5 times, with jitter), which re-reads the fresh balance and
either succeeds or fails cleanly with `insufficient_funds`. Pessimistic locks
(`SELECT ... FOR UPDATE`) would serialize requests up front; optimistic locking
is cheaper when conflicts are rare, which is the normal case for a wallet (many
users, few simultaneous writes to the same one). Under a burst on one wallet some
requests may exhaust their retries and get `409 concurrent_update`, which the
client can safely retry thanks to idempotency.

**Deadlock avoidance.** A→B and B→A at the same time would lock the two wallet
rows in opposite order. `hibernate.order_updates=true` makes updates follow
primary-key order, so locks are always taken in the same order.

**The database is the last line of defense.** Business rules live in the domain,
but PostgreSQL also enforces them: `CHECK (balance >= 0)`, positive amounts,
`UNIQUE (owner_id)` and `UNIQUE (wallet, idempotency_key)`. If two requests with
the same key race, the unique constraint stops the second insert; the retry then
finds the first transfer and replays it.

**Idempotency keys scoped to the wallet.** The key is unique per source wallet,
and the stored request is compared with the retry: same payload → replay
(`200`, `Idempotent-Replayed: true`); different payload → `409`.

**Transactional outbox for domain events.** Deposits and transfers produce
`MoneyDeposited` and `MoneyTransferred` events for other services. Writing the
change to PostgreSQL and then publishing to a broker would be a *dual write*: a
crash between the two loses the event, and publishing first can announce a
transfer that later rolls back. Instead, the use case stores the event in the
`outbox_events` table **in the same transaction** as the balances, so both commit
or neither does. A separate relay will read pending rows and publish them, which
makes delivery **at-least-once**: each event carries an `eventId` so consumers can
drop duplicates. A replayed idempotent request records no new event. The JSON
payload is built from explicit message records, not the domain classes, because
it is a public contract; amounts are strings with two decimals.

**Ledger with `balance_after`.** Each balance change writes an append-only entry
with the resulting balance, so the history explains the current balance. A full
double-entry ledger (every movement as balanced debit and credit accounts) would
be the next step for accounting-grade reporting; it is out of scope here.

**`BigDecimal`, two decimals, no rounding.** Money is never a `double`, and
amounts with more precision than the currency allows are rejected instead of
silently rounded.

**Simple JWT, not an identity provider.** Tokens are HS256-signed with a shared
secret through Spring Security's OAuth2 resource server (no hand-written JWT
parsing). It fits a single service; with several services, asymmetric keys or an
identity provider such as Keycloak would be the better choice. There are no
refresh tokens or roles, on purpose.

**Login does not reveal which emails exist.** Unknown email and wrong password
return the same error, and both paths run a BCrypt comparison so response times
are similar.

**Deposits are simulated.** In production, money would enter through a payment
provider's webhook. Here a deposit endpoint stands in for it, with the same
idempotency guarantees.

---

## Testing

| Level        | What                                              | Tools                               |
|--------------|---------------------------------------------------|-------------------------------------|
| Domain       | `Money`, `Wallet`, `Transfer`, value objects      | JUnit 5, AssertJ                    |
| Use cases    | Services with **in-memory adapters** (no mocks, no Spring) | JUnit 5                    |
| Architecture | Domain/application are framework-free; features are independent | ArchUnit              |
| Integration  | Full HTTP flows, security, Problem Details         | Spring Boot test, RestClient, Testcontainers |
| Concurrency  | 20 simultaneous transfers; 20 retries with the same key (one event per transfer) | Testcontainers PostgreSQL |
| Outbox       | Event rows and JSON payload; no event on failure or replay | Testcontainers PostgreSQL     |

```bash
./mvnw test     # fast: unit + architecture tests (no Docker)
./mvnw verify   # everything, including *IT integration tests (needs Docker)
```

## Configuration

| Variable      | Default                                   | Notes                               |
|---------------|-------------------------------------------|-------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/wallet` |                                     |
| `DB_USERNAME` | `wallet`                                  |                                     |
| `DB_PASSWORD` | `wallet`                                  |                                     |
| `JWT_SECRET`  | none (required)                           | At least 32 characters; the app refuses to start without it |

Health probes: `/actuator/health/liveness` and `/actuator/health/readiness`.

## Deployment

- **Docker:** multi-stage build, JRE-only runtime image, non-root user, layered jar for fast rebuilds (`docker build -t wallet-api:local .`).
- **Kubernetes:** Deployment + Service for the API and PostgreSQL, with probes and resource limits. See [k8s/README.md](k8s/README.md).
- **CI:** GitHub Actions runs `./mvnw verify` (including Testcontainers) and builds the image.

## Tech stack

Java 25 · Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation, Actuator) ·
PostgreSQL 18 · Flyway · springdoc-openapi · JUnit 5 · AssertJ · ArchUnit ·
Testcontainers · Docker · Kubernetes · GitHub Actions

## License

[MIT](LICENSE)
