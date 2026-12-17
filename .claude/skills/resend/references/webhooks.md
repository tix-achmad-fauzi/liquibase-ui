# Resend Webhooks

Docs: https://resend.com/docs/webhooks/introduction  
Verify: https://resend.com/docs/webhooks/verify-webhooks-requests  
Events: https://resend.com/docs/webhooks/event-types

## Why verify

Attackers can POST fake events. Resend signs each delivery with a per-endpoint secret (Svix).
Also mitigates naive replay handling — still treat `svix-id` as an idempotency key in your DB.

## Headers

| Header           | Role                        |
|------------------|-----------------------------|
| `svix-id`        | Unique message id           |
| `svix-timestamp` | Unix timestamp              |
| `svix-signature` | Signature(s), e.g. `v1,...` |

Signing secret appears on the webhook detail page and in create/retrieve/list webhook API
responses. Store as `RESEND_WEBHOOK_SECRET` (or similar).

## Critical rule: raw body

Verify against the **exact raw bytes/string** of the HTTP body. Parsing to JSON then
`objectMapper.writeValueAsString(...)` will break the signature.

In Spring: read `byte[]` / `InputStream` once, verify, then deserialize.

## Verification options

1. Resend SDK `webhooks.verify(...)` where available (Node example in official docs).
2. Svix libraries: https://docs.svix.com/receiving/verifying-payloads/how  
   Java: use Svix Java SDK `Webhook(secret).verify(payload, headers)`.

On failure → HTTP 400 and do not process.

## Event types (email)

| Event                            | Meaning                                              |
|----------------------------------|------------------------------------------------------|
| `email.sent`                     | API accepted; delivery attempt will follow           |
| `email.scheduled`                | Scheduled for later                                  |
| `email.delivered`                | Accepted by recipient MTA                            |
| `email.delivery_delayed`         | Temporary delay                                      |
| `email.bounced`                  | Permanent reject                                     |
| `email.complained`               | Marked spam                                          |
| `email.failed`                   | Send failed (invalid recipient, quota, domain, etc.) |
| `email.opened` / `email.clicked` | Engagement (tracking must be enabled)                |
| `email.suppressed`               | Blocked by suppression list                          |
| `email.received`                 | Inbound email received                               |

Also: `domain.*`, `contact.*`, `suppression.added` / `suppression.removed`.

## Handler design (Spring Boot)

Align with Farinix’s existing deliberate webhook exception (Xendit):

1. Controller under `com.imobil.farinix.api` (e.g. `ResendWebhookController`).
2. `SecurityConfig`: `permitAll` + CSRF ignore **only** for that POST path.
3. Verify signature first; reject invalid.
4. Persist `svix-id` (unique) for at-least-once dedupe.
5. ACK quickly (2xx); enqueue async work for heavy side effects.
6. Map bounce/complaint → stop further sends / sync local suppression.

### Sketch

```java

@RestController
@RequestMapping("/api/webhooks/resend")
public class ResendWebhookController {

  @PostMapping
  public ResponseEntity<Void> handle(
      @RequestHeader("svix-id") String svixId,
      @RequestHeader("svix-timestamp") String timestamp,
      @RequestHeader("svix-signature") String signature,
      @RequestBody byte[] rawBody) {
    webhookService.verifyAndHandle(rawBody, svixId, timestamp, signature);
    return ResponseEntity.ok().build();
  }
}
```

## Inbound receiving

Subscribe to `email.received`, then fetch full content/attachments via Receiving APIs if the
webhook payload is metadata-only. Support custom receiving domains and optional forward/reply
flows per Resend receiving docs.

## Retries and replays

Resend retries failed deliveries; your handler must be idempotent. Use dashboard/API replay tools
when debugging. See https://resend.com/docs/webhooks/retries-and-replays.
