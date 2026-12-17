---
name: resend
description: >-
  Resend email API for developers — transactional send, batch, templates, domains,
  webhooks (Svix), contacts/segments/broadcasts, suppressions, and Java/Spring Boot
  integration. Use when implementing or reviewing email sending, Resend SDK usage,
  API keys, domain verification, inbound receiving, webhook handlers, or deliverability.
metadata:
  version: "1.0.0"
  domain: email
  triggers: Resend, resend-java, com.resend, emails.send, Idempotency-Key, Svix webhook, email.delivered, email.bounced, Broadcasts, RESEND_API_KEY, transactional email, inbound email
  role: specialist
  scope: implementation
  output-format: code
---

# Resend Skill

Guidance for integrating [Resend](https://resend.com/docs/introduction) — the email API for
developers — into applications, with emphasis on the official Java SDK and Spring Boot patterns
used in this monorepo.

Official docs index: https://resend.com/docs/llms.txt  
Full docs dump: https://resend.com/docs/llms-full.txt

## When to use this skill

Use this skill when work includes any of:

- Sending transactional or batch emails via Resend API / SDK
- Domain verification, API keys, or sender address setup
- Webhooks for delivery, bounce, complaint, open/click, or inbound receive
- Templates, tags, scheduling, attachments, or idempotency keys
- Contacts, segments, topics, broadcasts, or suppressions
- Multi-tenant SaaS sending (tenant domains)
- Testing email flows safely (`delivered@resend.dev`, Resend test addresses)

## Prerequisites (every integration)

1. **Verified domain** — add DNS records in Resend; send from that domain (not arbitrary From).
2. **API key** — create in dashboard; store as env/secret (`RESEND_API_KEY`), never commit.
3. Choose **transactional** vs **marketing (Broadcasts)** —
   see [email types](https://resend.com/docs/email-types).

| Kind          | Use for                                                                  | Primary API                    |
|---------------|--------------------------------------------------------------------------|--------------------------------|
| Transactional | Order confirmations, password reset, account notices (1:1, event-driven) | `POST /emails`, batch          |
| Marketing     | Newsletters, promos (1:many; unsubscribe required)                       | Broadcasts + contacts/segments |

## Prefer SDK over raw HTTP

Prefer official SDKs over hand-rolled REST calls. Prefer API over SMTP unless a legacy tool only
supports SMTP.

| Stack   | Artifact / package               |
|---------|----------------------------------|
| Java    | `com.resend:resend-java`         |
| Node.js | `resend`                         |
| Python  | `resend`                         |
| Go      | `github.com/resend/resend-go`    |
| Others  | See https://resend.com/docs/sdks |

Java quickstart: https://resend.com/docs/send-with-java

```java
Resend resend = new Resend(System.getenv("RESEND_API_KEY"));

CreateEmailOptions params = CreateEmailOptions.builder()
    .from("Acme <onboarding@yourdomain.com>")
    .to("user@example.com")
    .subject("Welcome")
    .html("<p>Hello</p>")
    .build();

CreateEmailResponse data = resend.emails().send(params);
// data.getId()
```

## Core send rules

- **`from`**: Must use a verified domain. Friendly name: `Name <email@domain.com>`.
- **`to`**: String or array; max **50** recipients per email.
- Provide **`html` and/or `text`** (or a published **template**). Do not mix `template` with
  `html`/`text`/`react` in one payload.
- **Attachments**: max **40MB** per email (after Base64). Prefer remote `path` or Base64 content.
- **Tags**: ASCII key/value metadata for filtering/analytics (max 256 chars each).
- **Schedule**: natural language (`in 1 min`) or ISO-8601 via `scheduledAt`.
- **Idempotency**: send `Idempotency-Key` (or SDK option) on `POST /emails` and
  `POST /emails/batch` — unique per logical send, max 256 chars, retained **24 hours**.
  Format tip: `{event}/{entityId}` (e.g. `invoice-ready/42`).

```java
RequestOptions options = RequestOptions.builder()
    .setIdempotencyKey("invoice-ready/42")
    .build();
resend.emails().send(params, options);
```

Batch: up to **100** emails per `POST /emails/batch` call; one idempotency key for the whole batch.

## Spring Boot / Farinix conventions

This app is a Vaadin fullstack monolith: keep Resend behind a **service** (e.g. `EmailService` /
`ResendEmailClient`), not in views. Mirror the existing webhook exception pattern
(`XenditWebhookController`): a dedicated secured controller for Resend webhooks only.

1. Add Maven dependency `com.resend:resend-java` (pin a concrete version; avoid `LATEST` in prod).
2. Config: `resend.api-key` / `RESEND_API_KEY`, optional `resend.from`, webhook secret.
3. Bean: singleton `Resend` client from the API key.
4. Service methods wrap send/batch; map `ResendException` to domain-safe errors; never log full
   API keys or PII bodies in production logs.
5. Webhook endpoint: verify Svix signature on **raw body**; CSRF ignore only that path (same
   pattern as Xendit).
6. Multi-tenant: prefer subdomain sending per outlet/business when tenants bring their own
   domain — see Resend multi-tenant guide.

Details: [references/spring-boot.md](references/spring-boot.md)

## Webhooks (required for production delivery awareness)

Resend signs webhooks with **Svix** headers: `svix-id`, `svix-timestamp`, `svix-signature`.

- Always verify with the webhook signing secret before processing.
- Use the **raw request body** (do not re-serialize JSON).
- Return 2xx quickly; persist events and process async if heavy.
- Important email events: `email.sent`, `email.delivered`, `email.delivery_delayed`,
  `email.bounced`, `email.complained`, `email.failed`, `email.opened`, `email.clicked`,
  `email.suppressed`, `email.scheduled`, `email.received` (inbound).

Details: [references/webhooks.md](references/webhooks.md)

## Domains, deliverability, and safety

- Verify SPF/DKIM (and preferably DMARC) before production volume.
- Prefer a **subdomain** for sending (e.g. `mail.example.com`) to isolate reputation.
- Warm up new domains/IPs gradually for bulk send.
- Honor suppressions and unsubscribes; marketing mail must allow unsubscribe.
- Never send secrets/PII that must not be stored — Resend retains email content per product
  settings; minimize sensitive payloads.
- Test addresses: use Resend docs’ safe test recipients (e.g. `delivered@resend.dev`) — do not
  blast real users from `resend.dev` (restricted).

## API surface (cheat sheet)

| Area                         | Typical ops                                                       |
|------------------------------|-------------------------------------------------------------------|
| Emails                       | send, batch, list, retrieve, update/cancel scheduled, attachments |
| Domains                      | create, verify, update, list, claim                               |
| API keys                     | create, list, delete                                              |
| Webhooks                     | create, list, update, delete                                      |
| Templates                    | create, publish, update, send via `template.id` + variables       |
| Contacts / segments / topics | audience management for Broadcasts                                |
| Broadcasts                   | create, send marketing campaigns                                  |
| Suppressions                 | add/remove bounced/complained addresses                           |
| Receiving                    | inbound via `email.received` + retrieve content/attachments       |

Auth: `Authorization: Bearer re_...` against `https://api.resend.com`.

API details: [references/api-and-sdk.md](references/api-and-sdk.md)

## Implementation checklist

1. Domain verified; From address matches that domain.
2. API key in env/secrets; restricted permission if Resend supports scoped keys.
3. SDK client as Spring bean; send path behind a transactional/application service.
4. Idempotency keys on all user-triggered or retryable sends.
5. Webhook endpoint verifies Svix; handles bounce/complaint → local suppression if needed.
6. Unit tests mock Resend client; no real network in CI.
7. Document env vars in `.env.example` (`RESEND_API_KEY`, webhook secret) — never real secrets.

## Common mistakes

- Sending from unverified or mismatched domain → 403 domain errors.
- Using `resend.dev` for arbitrary external recipients.
- Re-stringifying webhook JSON before Svix verify → signature failure.
- Retrying failed sends without idempotency → duplicate emails.
- Putting Resend calls in Vaadin views or mixing marketing Broadcasts with transactional APIs
  without consent/unsubscribe.
- Committing API keys or logging full email HTML with secrets.

## Additional resources

- [references/api-and-sdk.md](references/api-and-sdk.md) — send params, batch, templates, errors
- [references/webhooks.md](references/webhooks.md) — events, Svix verify, Spring handler sketch
- [references/spring-boot.md](references/spring-boot.md) — beans, config, Farinix placement
- Official: https://resend.com/docs/introduction
- Java examples: https://github.com/resend/resend-java-example
