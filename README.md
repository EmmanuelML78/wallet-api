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
- A relay publishes those events to **Amazon EventBridge** (tested end to end against LocalStack, routed to SQS); several replicas can run it at once without sending an event twice.
- Those events feed a second service, [activity-service](https://github.com/EmmanuelML78/activity-service) (Spring WebFlux, SQS, DynamoDB), which serves each user their activity feed, live over Server-Sent Events.
- **Distributed tracing** with OpenTelemetry: one trace follows a deposit from the HTTP request, through the outbox and EventBridge, into activity-service (viewable in Jaeger).
- **Prometheus metrics** that answer "is the relay stuck?": the outbox backlog and the age of its oldest event, served on a separate management port that clients never reach.
- Consistent [RFC 9457 Problem Details](https://www.rfc-editor.org/rfc/rfc9457) errors with a stable `code`.
- Stateless JWT security (RS256, public key published as a JWKS), OpenAPI docs, Flyway migrations, multi-stage Docker image, Kubernetes manifests and CI.

---

## Quick path

You need **JDK 25** and **Docker**.

```bash
# 1. Start PostgreSQL
docker compose up -d

# 2. Run the API (the "local" profile signs tokens with a key generated at startup)
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Open **http://localhost:8080/swagger-ui.html**.

Other ways to run it:

```bash
# Everything in containers (API + PostgreSQL)
docker compose --profile app up -d --build

# Publish events to EventBridge on LocalStack (bus "wallet-events" routed to SQS queue "wallet-activity")
docker compose --profile aws up -d
OUTBOX_RELAY_ENABLED=true AWS_ENDPOINT_URL=http://localhost:4566 AWS_REGION=us-east-1   AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# ...make a deposit, then read the event:
docker exec wallet-api-localstack awslocal sqs receive-message   --queue-url http://localhost:4566/000000000000/wallet-activity
# ...or, instead of reading the queue by hand, run activity-service against the same
# LocalStack (see its README) and watch the event arrive in the user's feed.

# Traces in Jaeger (http://localhost:16686) and metrics in Prometheus (http://localhost:9090):
# start both and add the "tracing" profile. Prometheus scrapes the management port, 8090.
docker compose --profile aws --profile observability up -d
OUTBOX_RELAY_ENABLED=true AWS_ENDPOINT_URL=http://localhost:4566 AWS_REGION=us-east-1   AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test ./mvnw spring-boot:run -Dspring-boot.run.profiles=local,tracing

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
        RELAY["Outbox relay"]
    end

    DB[(PostgreSQL)]
    EB[[Amazon EventBridge]]

    REST --> PIN
    JPA -. implements .-> POUT
    SEC -. implements .-> POUT
    JPA --> DB
    RELAY -- "reads outbox_events" --> DB
    RELAY -- "PutEvents" --> EB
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
└── shared/                    ← cross-cutting: base error, transactions, outbox + relay, security, error handling
```

The two features never import each other (checked by ArchUnit). The wallet only
knows the caller's user id, taken from the JWT subject.

### Who consumes the events

wallet-api publishes events without knowing who reads them. Today the consumer is
[activity-service](https://github.com/EmmanuelML78/activity-service), a separate
reactive service that builds each user's activity feed:

```mermaid
flowchart LR
    subgraph WA["wallet-api (this repo)"]
        UC["Deposit / transfer"] --> OB[(outbox_events)]
        OB --> RL["Outbox relay"]
    end
    RL -- PutEvents --> EB[[EventBridge bus<br/>wallet-events]]
    EB -- "rule: source = wallet-api" --> Q[[SQS queue<br/>wallet-activity]]
    Q --> AS["activity-service<br/>WebFlux"]
    AS --> DDB[(DynamoDB<br/>wallet-activity)]
    U(("User")) -- "GET /api/activity<br/>SSE stream" --> AS
```

The two services share **no code and no database**. They agree only on two
contracts: the JSON of the events (documented in the outbox decision below) and
the JWT that wallet-api issues, which activity-service validates to know whose
feed to return. A new consumer only needs a new EventBridge rule; wallet-api
does not change.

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
or neither does. A separate relay reads pending rows and publishes them, which
makes delivery **at-least-once**: each event carries an `eventId` so consumers can
drop duplicates. A replayed idempotent request records no new event. The JSON
payload is built from explicit message records, not the domain classes, because
it is a public contract; amounts are strings with two decimals. Events carry the
owner ids (`ownerId`, or `sourceOwnerId` and `targetOwnerId` for a transfer) so a
consumer can authorize reads by the JWT subject instead of trusting a wallet id
in the URL.

**Outbox relay with `SELECT ... FOR UPDATE SKIP LOCKED`.** A scheduled relay
locks a batch of pending rows, sends them to EventBridge with `PutEvents` (at
most 10 entries per call) and stamps `published_at` on the accepted ones, all in
one transaction. `SKIP LOCKED` lets every replica run the relay: rows locked by
one relay are skipped by the others instead of waited for, so there is no leader
election and no event is sent twice by two relays. `PutEvents` can partially
fail, so only the entries EventBridge accepted are marked; the rest are retried
on the next run. Trade-offs: the network call happens while the rows are locked
(fine for small batches); a crash after publishing but before the commit sends
the batch again (hence at-least-once and `eventId`); relays running in parallel
can deliver events out of order, so consumers must not rely on ordering; and an
event EventBridge rejects forever is retried forever (a retry counter with a
dead-letter state would be the next step). The relay is off by default
(`OUTBOX_RELAY_ENABLED`), so the API runs with nothing but PostgreSQL; events
simply wait in the outbox.

**Distributed tracing across the event pipeline.** HTTP requests are traced
with Micrometer Tracing over OpenTelemetry and exported by OTLP. An HTTP header
cannot follow a deposit through the outbox, EventBridge and SQS, so the trace
travels **in the event**: the outbox stores the request's W3C `traceparent` in the
payload (the attribute name the CloudEvents tracing extension uses), and
activity-service continues that trace when it consumes the event. One trace in
Jaeger then shows the request and, about a second later, the consumer that
recorded it in the user's feed. Two choices keep it useful: the scheduled relay
is not traced, because a trace per second would bury the real requests; and
nothing is exported unless an OTLP endpoint is set (the `tracing` profile sets
it), so the app never logs export errors when no collector is running. Sampling
is 10 % by default (100 % in the `tracing` profile). A next step would be
spans for the relay's `PutEvents` calls linked to each event's trace.

**Metrics: alert on the age, not the count.** Prometheus scrapes
`/actuator/prometheus`, which adds two gauges to Spring's HTTP, JVM and database
pool metrics. `wallet_outbox_pending` is how many events wait to be published,
and `wallet_outbox_oldest_pending_age_seconds` is how long the oldest one has
waited. A few pending events are normal between relay runs; an age that keeps
growing means the relay is stuck or the broker keeps rejecting an event (the
"retried forever" case above), so that is the one to alert on, for example
`wallet_outbox_oldest_pending_age_seconds > 60`. Both are read from the database at
scrape time, so they are right across replicas and also while the relay is off.
Stopping LocalStack shows it: the age climbs by a second per second, and drops
to zero once the relay drains the outbox. The metrics are served on a **separate
management port (8090)** with the health probes: Prometheus and Kubernetes reach
it inside the cluster, while the Service exposes only 8080, so internal numbers
never reach clients. The OpenTelemetry starter would also push metrics over OTLP;
that is turned off, because Prometheus pulls them.

**LocalStack pinned to 4.14.0.** Since March 2026, new LocalStack images require
an account token. Tests and `compose.yaml` pin 4.14.0, the last image that runs
without one, so the project stays free to run. It no longer gets updates, which is
acceptable for a test emulator; the production code only talks to the standard
AWS SDK and does not depend on it.

**Ledger with `balance_after`.** Each balance change writes an append-only entry
with the resulting balance, so the history explains the current balance. A full
double-entry ledger (every movement as balanced debit and credit accounts) would
be the next step for accounting-grade reporting; it is out of scope here.

**`BigDecimal`, two decimals, no rounding.** Money is never a `double`, and
amounts with more precision than the currency allows are rejected instead of
silently rounded.

**Asymmetric JWT: only wallet-api can sign.** Tokens are signed with an RSA
private key (RS256) through Spring Security's OAuth2 support, with no hand-written
JWT parsing. The public half is published at `/.well-known/jwks.json`, and
activity-service verifies tokens with it. With a shared HMAC secret, any service
that can *verify* a token can also *mint* one, so a leak in any consumer would
compromise them all. With RS256 the private key lives in one place.
- Each token carries a key id (`kid`): the key's RFC 7638 thumbprint, so a new key
  always gets a new id. A consumer that sees an unknown `kid` refetches the JWKS,
  which is how a rotated key is picked up without restarting anything. This was
  checked end to end: after wallet-api restarted with a new key, activity-service
  accepted the new tokens and rejected the old ones.
- The decoder accepts RS256 only, so the old HS256 tokens, or a token that names
  another algorithm, are rejected.
- This is still not an identity provider: there are no refresh tokens or roles, on
  purpose. Keycloak or a managed IdP would be the next step past this project's
  scope.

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
| Integration  | Full HTTP flows, security, RS256 tokens verified through the JWKS, Problem Details | Spring Boot test, RestClient, Testcontainers |
| Concurrency  | 20 simultaneous transfers; 20 retries with the same key (one event per transfer) | Testcontainers PostgreSQL |
| Outbox       | Event rows and JSON payload; no event on failure or replay | Testcontainers PostgreSQL     |
| Relay        | Two relays at once send each event once; rejected events stay pending; broker failure marks nothing | Testcontainers PostgreSQL |
| EventBridge  | Deposit → outbox → relay → EventBridge → SQS; `PutEvents` batching and partial failures | Testcontainers LocalStack, fake client |
| Tracing      | Events recorded inside a trace carry its `traceparent`; relay runs are not traced | Micrometer Tracing test support |
| Metrics      | Outbox gauges in the Prometheus scrape; served on the management port only; no OTLP push | Testcontainers PostgreSQL |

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
| `JWT_PRIVATE_KEY`  | none (required)                      | RSA private key, PKCS#8 PEM (`openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048`); the app refuses to start without it |
| `JWT_GENERATE_KEY` | `false`                              | `true` signs with a key generated at startup: local runs only, tokens die on restart |
| `OUTBOX_RELAY_ENABLED` | `false`                          | Publish outbox events to EventBridge |
| `EVENT_BUS_NAME` | `wallet-events`                        | Target EventBridge bus              |
| `AWS_REGION`, `AWS_ENDPOINT_URL` | SDK defaults           | Set the endpoint only for an emulator such as LocalStack |
| `MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT` | none (no export) | OTLP collector for traces, e.g. `http://jaeger:4318/v1/traces` |
| `MANAGEMENT_TRACING_SAMPLING_PROBABILITY` | `0.1`             | Share of requests that are traced |
| `MANAGEMENT_PORT` | `8090`                                | Actuator: health probes and `/actuator/prometheus`. Must differ from the server port, or metrics become public |

AWS credentials come from the SDK's default chain (environment, profile, or the
pod's IAM role on EKS); they are never part of the application config.

Health probes: `/actuator/health/liveness` and `/actuator/health/readiness`, on the
management port (8090).

## Deployment

- **Docker:** multi-stage build, JRE-only runtime image, non-root user, layered jar for fast rebuilds (`docker build -t wallet-api:local .`).
- **Kubernetes:** Deployment + Service for the API and PostgreSQL, with probes and resource limits. See [k8s/README.md](k8s/README.md).
- **CI:** GitHub Actions runs `./mvnw verify` (including Testcontainers) and builds the image.

## Tech stack

Java 25 · Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation, Actuator) ·
PostgreSQL 18 · Flyway · AWS SDK v2 (EventBridge) · OpenTelemetry (Micrometer
Tracing, OTLP) · Jaeger · Prometheus · springdoc-openapi · JUnit 5 ·
AssertJ · ArchUnit · Awaitility · Testcontainers (PostgreSQL, LocalStack) · Docker ·
Kubernetes · GitHub Actions

## License

[MIT](LICENSE)
