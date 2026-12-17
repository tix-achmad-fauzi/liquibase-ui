# Resend + Spring Boot (Farinix)

Java quickstart: https://resend.com/docs/send-with-java  
Spring Boot sample: see Resend Java examples repo (`resend-java-example`).

## Dependency

```xml

<dependency>
  <groupId>com.resend</groupId>
  <artifactId>resend-java</artifactId>
  <version><!-- pin concrete version --></version>
</dependency>
```

Do not use Maven `LATEST` in production builds. Optionally add Svix Java client if webhook
verify is not wrapped by `resend-java` for your version.

## Configuration

`.env.example` / `application.yml` (never commit real secrets):

```yaml
resend:
  api-key: ${RESEND_API_KEY:}
  from: ${RESEND_FROM:Farinix <noreply@mail.example.com>}
  webhook-secret: ${RESEND_WEBHOOK_SECRET:}
```

Fail closed: if `api-key` blank in prod profile, refuse to send (clear startup or send-time error).

## Bean wiring

```java

@Configuration
public class ResendConfig {

  @Bean
  Resend resend(@Value("${resend.api-key}") String apiKey) {
    return new Resend(apiKey);
  }
}
```

## Service layer

Place orchestration in `com.imobil.farinix.service` (e.g. `EmailNotificationService`):

- Accept domain DTOs (recipient, subject, template vars, idempotency key) — not raw SDK types from
  UI.
- Build `CreateEmailOptions`; always pass `RequestOptions` with idempotency key for retries.
- Catch `ResendException`; translate to `IllegalStateException` / typed app exception; show
  user-safe messages in Vaadin via `Notification`.
- Do **not** call Resend from `@Route` views.

Suggested idempotency formats for this product:

| Event                  | Key pattern                          |
|------------------------|--------------------------------------|
| Temp password / invite | `account-invite/{username}`          |
| Invoice PDF ready      | `invoice-email/{invoiceId}`          |
| Subscription dunning   | `dunning/{subscriptionId}/{attempt}` |
| Shift report           | `shift-report/{shiftId}`             |

## Architecture fit

| Concern              | Package                                                                        |
|----------------------|--------------------------------------------------------------------------------|
| Send orchestration   | `service`                                                                      |
| Resend client config | `config`                                                                       |
| Webhook HTTP         | `api` (only deliberate REST besides Xendit)                                    |
| HTML templates       | Keep simple HTML/strings or Resend hosted templates — not Vaadin UI components |

Outbound email is not a general REST feature for clients; only Resend’s webhook inbound is HTTP.

## Security checklist

- [ ] API key and webhook secret only via env / secret store
- [ ] Webhook path permitAll + CSRF ignore narrowly
- [ ] Svix verification before any side effect
- [ ] Deduplicate on `svix-id`
- [ ] No API key in logs, PDFs, or audit payloads
- [ ] Platform vs outlet: pass `outletId` explicitly for tenant-branded From if multi-domain

## Testing

- Unit-test services with mocked `Resend` / thin wrapper interface (`ResendClient`).
- Prefer a wrapper interface so Mockito does not fight final SDK types.
- Integration tests: optional WireMock against `api.resend.com` shapes; never hit live Resend in CI.
- Manual: Resend dashboard “send test emails” and webhook CLI/replay.

## Multi-tenant note

For SaaS tenants sending from their own domains, follow Resend’s multi-tenant domain guide:
verify each tenant domain, store domain/from per business or outlet, and never cross From
addresses across tenants.
