# Frontend — dependency-free khata dashboard

The UI is plain **HTML + CSS + JavaScript**: no bundler, no npm install, no framework.
Maven copies `frontend/public/` into the backend jar's `static/` folder, so the Spring
Boot app serves the dashboard at <http://localhost:8080/> with the same origin as the API.

```
frontend/
├── README.md
└── public/
    ├── index.html      # login view, five tab panels, modal + toast roots
    ├── styles.css      # warm ledger theme, cards, tables, pills, timeline
    ├── app.js          # state, fetch wrapper, rendering, actions
    └── favicon.svg
```

## Views

| Tab | What it shows |
|---|---|
| **Overview** | Receivable/payable totals, contact & pending counts, top contacts, pending items, recent ledger |
| **Contacts** | Searchable balance table; opens a per-contact khata modal with full history |
| **Confirmations** | Every `PENDING` confirmation with transcript, candidates, editable contact/amount/direction/category/note, confirm & reject |
| **Audit** | Last 100 inbound messages; detail modal shows transcript, confirmation status, linked ledger rows and the event timeline |
| **Webhook Lab** | One-click recipes, JSON payload editor, **Send to webhook**, **Replay duplicate**, raw response |

## Runtime behaviour

- `app.js` is an IIFE. All state is in memory plus `localStorage` for the JWT and user.
- The `api()` helper attaches `Authorization: Bearer …`, JSON-encodes bodies, parses
  `ApiError` payloads and signs the user out on `401`.
- On boot, a stored token is validated with `GET /api/auth/me`; failure returns to login.
- After any mutating action (webhook, confirm, reject, reverse) the dashboard reloads all
  lists so counts and balances stay consistent.
- All dynamic text is HTML-escaped through `esc()` before insertion.
- `data-*` attributes drive delegated click handling; no inline handlers except the modal
  backdrop's `event.stopPropagation()`.
- Money is rendered as `₹` + `en-IN` grouping; negative balances are prefixed `−₹`.
- Timestamps use `en-IN` formatting and show `—` when absent.

## API contract used

| Call | When |
|---|---|
| `POST /api/auth/login`, `GET /api/auth/me` | sign in / restore session |
| `GET /api/dashboard` | overview stats, contacts, pending, recent entries |
| `GET /api/contacts` | contacts tab + confirmation contact picker |
| `GET /api/contacts/{id}/ledger` | contact khata modal |
| `POST /api/ledger/{id}/reverse` | reverse button on a posted original |
| `GET /api/confirmations?status=PENDING` | confirmations tab + badge |
| `POST /api/confirmations/{token}/confirm` | confirm & post |
| `POST /api/confirmations/{token}/reject` | reject without posting |
| `GET /api/audit/messages`, `GET /api/audit/messages/{id}` | audit list + detail modal |
| `POST /api/webhooks/whatsapp` | Webhook Lab send/replay |

The webhook call is intentionally anonymous (`anonymous: true`) to mirror a provider
callback; every other call carries the bearer token.

## Webhook Lab recipes

| Recipe | Payload | Expected |
|---|---|---|
| Auto-post | `Ramesh Kumar ko 500 diye diesel ke liye` | `POSTED`, one new entry |
| Ambiguous amount | `Ramesh Kumar ko 500 diye, diesel 1200 ka bill` | `PENDING_CONFIRMATION` |
| Ambiguous name | `Ramesh ko 250 liye` | confirmation with two Ramesh candidates |
| Audio fixture | transcript `Sunita Devi ne 750 diye` | `POSTED` `CREDIT`, engine `fixture-whisper` |

`Replay duplicate` re-sends the exact payload and `messageId` from the last send so the
backend dedupe path can be demonstrated; the toast reports the original message id.

## Editing

- Keep IDs and `data-*` hooks in `index.html` aligned with `app.js`.
- If you add a static file, also add its path to the public list in
  `authentication/src/main/java/com/munimai/authentication/config/SecurityConfig.java`.
- No build step: edit the files, restart the backend (or re-run `mvn package`) to copy
  them into `target/classes/static`.
- The CSS is organised by section (tokens, shell, cards, tables, modal, timeline,
  responsive) in `styles.css`.
