# Backend — Spring Boot ingestion + ledger service

The backend is a single Maven module (`backend/pom.xml`) built on **Spring Boot 3.3.4**
and **Java 17**. It owns the webhook pipeline, intent extraction, confirmation workflow,
append-only ledger, contacts, dashboard and audit APIs.

The authentication component lives physically in `../authentication/src/main/java` and
is compiled into this module by `build-helper-maven-plugin`. Runtime resources are copied
from `../database/migration` and `../frontend/public` at build time, so neither has to be
duplicated.

## Run

```powershell
cd backend
mvn clean package
java -jar target/munim-ai.jar
```

> On Windows paths containing non-ASCII characters, prefer the packaged jar.
> `mvn spring-boot:run` may fail to resolve the main class in that case.

Open <http://localhost:8080> and sign in as `owner` / `munimai123`.

Always run Maven from `backend/` (or use `-f backend/pom.xml` from the repository root).
The default H2 URL is relative, so starting elsewhere would create a `data/` folder in
that directory — and the repository root must stay exactly five entries.

```powershell
mvn clean test        # 4 MockMvc integration tests
mvn clean package     # => target/munim-ai.jar
java -jar target/munim-ai.jar
```

## Packages

| Package | Responsibility |
|---|---|
| `com.munimai.common` | `ApiError`, exception types, `GlobalExceptionHandler`, `TextNormalizer` |
| `com.munimai.contact` | `Contact` entity, repository, fuzzy `ContactService`, CRUD API |
| `com.munimai.ledger` | `LedgerEntry`, posting, balances, reversal, `/api/ledger` |
| `com.munimai.inbound` | `InboundMessage`/`Transcript` entities and processing pipeline |
| `com.munimai.inbound.adapter` | Fixture and Meta WhatsApp payload adapters |
| `com.munimai.inbound.web` | Webhook controller, allowlist, signature verification, payload parsing |
| `com.munimai.intent` | Rule-based parser, structured-LLM adapter, comparison service |
| `com.munimai.media` | `WhisperAdapter` plus fixture and HTTP implementations |
| `com.munimai.confirmation` | `PendingConfirmation` lifecycle and confirm/reject API |
| `com.munimai.audit` | `AuditEvent` write model and read APIs |
| `com.munimai.dashboard` | Aggregated home-screen response |

## Processing pipeline

`WhatsAppWebhookController` → `WebhookMessageParser` → `SenderAllowlist` →
`InboundMessageProcessingService`:

1. **Dedupe** on `inbound_messages.external_id`. A replay returns the original
   `status`, `confirmationToken` and `ledgerEntryId` with `duplicate = true`; nothing
   is written again.
2. **Transcribe** audio through the configured `WhisperAdapter`.
3. **Extract** a `ParsedIntent` by running the deterministic parser and the structured
   LLM adapter, then merging them. Amount/direction disagreements and multiple
   candidates become confirmation reasons.
4. **Resolve** the contact by normalized name, token overlap and edit distance.
   A bare `Ramesh` matches both seeded Rameshes and forces confirmation.
5. **Post** to the ledger when the intent is unambiguous and above the confidence
   threshold; otherwise create a `PendingConfirmation` and return its token.

All steps append `AuditEvent` rows so the dashboard can reconstruct the full trail.

## Ledger rules

- `DEBIT` — shop gave money / the contact owes the shop.
- `CREDIT` — shop received money.
- Balance = `Σ DEBIT − Σ CREDIT` across **all** rows.
- Entries are never edited or deleted.
- Reversal appends a `REVERSAL` row with the opposite direction, links it through
  `reversesEntryId`, and marks the original `REVERSED`. Because both rows remain in the
  sum, the pair nets to zero while the history stays intact.

## Testing

`src/test/java/com/munimai/MunimAiFlowIntegrationTest.java` boots the full context with
the `test` profile (in-memory H2, Flyway, fixture Whisper/LLM) and covers:

1. Duplicate webhook replay keeps exactly one ledger entry and records
   `DUPLICATE_IGNORED`.
2. Ambiguous amount → confirmation → posting → reversal with compensating entry and
   audit events; a second confirm returns `409`.
3. Audio fixture transcript posts a `CREDIT` with `engine = fixture-whisper`.
4. Non-allowlisted sender gets `403 DENIED` and writes nothing.

Test configuration lives in `src/test/resources/application-test.yml`.

## Configuration

All production settings are environment-overridable in
`src/main/resources/application.yml`. The important groups:

| Prefix | Purpose |
|---|---|
| `munimai.auth.*` | JWT secret, issuer, TTL, bootstrap owner |
| `munimai.webhook.*` | verify token, Meta app secret, allowed senders |
| `munimai.intent.*` | confidence threshold, confirmation TTL |
| `munimai.ai.whisper.*` | fixture vs HTTP Whisper provider, base URL, model, API key |

See the root [`README.md`](../README.md#configuration) for the full variable table.

## Schema changes

Flyway migrations are applied from `classpath:db/migration`, copied from
`../database/migration/h2`. Add a **new** numbered file (`V3__…sql`) rather than editing
an applied migration, and keep the reference PostgreSQL/MySQL DDL in
`../database/schema/` aligned. Hibernate runs with `ddl-auto=validate`, so an entity
change without a migration fails fast at startup.
