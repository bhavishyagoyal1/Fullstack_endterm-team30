# Database component

The application uses an embedded **H2 file database by default**, so the demo works
without installing a database server.

## Default configuration

| Setting | Value |
|---|---|
| JDBC URL | `jdbc:h2:file:./data/munimai;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH` |
| User | `sa` |
| Password | *(empty)* |
| Flyway migrations | `database/migration/h2` copied to `classpath:db/migration/h2` by Maven |
| H2 console | `http://localhost:8080/h2-console` |

Start the backend from the `backend/` directory so the database file is created at
`backend/data/munimai.mv.db`. Override with `MUNIMAI_DB_URL` if you prefer another path.

## Schema overview

- `contacts` — shopkeeper's customers/suppliers.
- `inbound_messages` — normalized WhatsApp/fixture webhook messages, unique by `external_id`.
- `transcripts` — text produced by the text input or Whisper/fixture adapter.
- `pending_confirmations` — ambiguous values/names that must be confirmed before writing.
- `ledger_entries` — append-only money ledger. Reversals are new compensating rows that
  reference `reverses_entry_id`; the original row keeps its value and is marked `REVERSED`.
- `audit_events` — append-only evidence of webhook receipt, dedupe, transcription,
  extraction, confirmation, posting, rejection and reversal.
- `app_users` — dashboard users with hashed passwords and roles.

## PostgreSQL / MySQL

Reference schemas are in `schema/postgresql-schema.sql` and `schema/mysql-schema.sql`.
For a server database:

1. Create the database/schema.
2. Run the matching schema script.
3. Run `seed/contacts.sql`.
4. Add the JDBC driver dependency to `backend/pom.xml`.
5. Set `MUNIMAI_DB_URL`, `MUNIMAI_DB_USERNAME`, `MUNIMAI_DB_PASSWORD`.
6. Disable Flyway's H2 migrations or replace them with the server migration folder.

## Reset the demo database

Stop the backend, delete `backend/data/`, and restart. On Windows:

```powershell
Remove-Item -Recurse -Force backend\data
```
