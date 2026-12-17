# Resend API and SDK Reference

Source of truth: https://resend.com/docs/api-reference/introduction and
https://resend.com/docs/llms.txt

## Authentication

```http
Authorization: Bearer re_xxxxxxxx
Content-Type: application/json
```

Base URL: `https://api.resend.com`

Missing or wrong `User-Agent` can cause Cloudflare 403 (error 1010) on some raw HTTP clients —
prefer the official SDK which sets headers correctly.

## Send email (`POST /emails`)

Required conceptually: `from`, `to`, `subject`, plus content (`html` / `text` / `template`).

| Field                     | Notes                                                                                       |
|---------------------------|---------------------------------------------------------------------------------------------|
| `from`                    | `Name <user@verified-domain>`                                                               |
| `to`                      | string or array, max 50                                                                     |
| `cc` / `bcc` / `reply_to` | optional; arrays allowed                                                                    |
| `html` / `text`           | body; empty `text` can opt out of auto plain-text                                           |
| `react`                   | Node SDK only                                                                               |
| `template`                | `{ id, variables }` — cannot combine with html/text/react                                   |
| `headers`                 | custom SMTP-ish headers                                                                     |
| `attachments`             | content (Base64/buffer), `filename`, optional `path`, `content_type`, `content_id` for cid: |
| `tags`                    | `{ name, value }` ASCII; ≤256 chars                                                         |
| `scheduled_at`            | natural language or ISO-8601                                                                |
| `topic_id`                | topic preference gating for contacts                                                        |

Idempotency header: `Idempotency-Key` (optional, recommended for retries).

Success response:

```json
{ "id": "49a3999c-0ce1-4ea6-ab68-afcd6dc2e794" }
```

### Java

```java
CreateEmailOptions params = CreateEmailOptions.builder()
    .from("Acme <onboarding@example.com>")
    .to("user@example.com")
    .subject("hello world")
    .html("<p>it works!</p>")
    .build();

RequestOptions options = RequestOptions.builder()
    .setIdempotencyKey("welcome-user/123")
    .build();

CreateEmailResponse data = resend.emails().send(params, options);
```

### cURL

```bash
curl -X POST 'https://api.resend.com/emails' \
  -H "Authorization: Bearer $RESEND_API_KEY" \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: welcome-user/123' \
  -d '{
    "from": "Acme <onboarding@example.com>",
    "to": ["user@example.com"],
    "subject": "hello world",
    "html": "<p>it works!</p>"
  }'
```

## Batch (`POST /emails/batch`)

- Up to **100** emails per request.
- One `Idempotency-Key` for the entire batch (e.g. `team-quota/123`).
- Each item follows the same shape as a single send.

## Templates

1. Create template → publish.
2. Send with `template.id` (or alias) and `variables`.
3. Reserved variable names: `FIRST_NAME`, `LAST_NAME`, `EMAIL`, `UNSUBSCRIBE_URL`.
4. Variable keys: ASCII + underscore, ≤50 chars; string values ≤2000 chars.
5. Payload `from` / `subject` / `reply_to` override template defaults when provided.

## Other email operations

| Operation            | Purpose                                             |
|----------------------|-----------------------------------------------------|
| List / retrieve sent | Dashboard parity via API                            |
| Update / cancel      | Scheduled emails only                               |
| List attachments     | Sent or received email attachments                  |
| Receiving retrieve   | Inbound message body/headers after `email.received` |

## Domains and keys

- Create domain → add DNS → verify before production From addresses.
- Regions available for sending — pick closest/compliance-appropriate region in dashboard.
- API keys: create/list/delete; rotate by creating new key then deleting old.

## Contacts, segments, topics, broadcasts

Use for marketing / preference management:

- **Contacts** + **contact properties**
- **Segments** (Audiences → Segments migration exists in docs)
- **Topics** for subscription preferences
- **Broadcasts** create → send to segment/audience
- **Suppressions** protect reputation after hard bounce/complaint

## Idempotency responses

| Status                               | Meaning                                             |
|--------------------------------------|-----------------------------------------------------|
| 200 + same id                        | Replay of successful identical request within 24h   |
| 400 `invalid_idempotency_key`        | Key length/format invalid                           |
| 409 `invalid_idempotent_request`     | Same key, different payload — change key or payload |
| 409 `concurrent_idempotent_requests` | In-flight duplicate — safe to retry later           |

## Errors and limits

- Consult https://resend.com/docs/api-reference/errors for code catalog.
- Account quotas / rate limits: https://resend.com/docs/api-reference/rate-limit
- Common 403 causes: domain mismatch, `resend.dev` recipient restrictions, domain claimed elsewhere.

## SMTP fallback

When only SMTP is available: use Resend SMTP credentials and optional
`Resend-Idempotency-Key` header. Prefer REST/SDK for new Farinix code.
