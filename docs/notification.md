# Notification

The Notification bounded context owns delivery requests and recipient-facing inbox state. Supported channel identifiers are EMAIL, SMS, IN_APP and PUSH. Requests are persisted with a unique idempotency key and published through the transactional outbox.

## Delivery lifecycle

- New requests start as PENDING.
- A scheduled worker claims due rows with a pessimistic database lock and moves them to SENDING in a short transaction. This prevents two application instances from claiming the same row.
- A successful channel adapter moves the row to SENT.
- Failures move the row to FAILED with exponential retry delay (30 seconds, doubling up to 6 hours). The default maximum is eight attempts.
- A claim left in SENDING for more than five minutes is recovered for retry. Terminal FAILED rows have no next-attempt timestamp and are not claimed again.
- The worker polls every five seconds by default; batch size is 20.

A provider call can succeed immediately before the process crashes or the database update fails. For transports without provider-side idempotency (notably SMTP), an occasional duplicate email is therefore possible; delivery is at-least-once, not exactly-once.

## Channel support

### In-app

IN_APP notifications become visible in the recipient's inbox after the delivery worker processes the request. The inbox is scoped to the authenticated OIDC subject and supports server-side pagination, unread filtering, marking one item read, and marking all delivered items read:

- GET /api/v1/me/notifications?page=0&size=20&unreadOnly=false
- PATCH /api/v1/me/notifications/{id}/read
- PATCH /api/v1/me/notifications/read-all

The unread count includes delivered SENT records only. A recipient can only read or mark their own notifications.

Administrators can inspect delivery state through `GET /api/v1/admin/lists/notifications`. A terminal failure (FAILED with no scheduled next-attempt time) can be manually requeued through `POST /api/v1/admin/lists/notifications/{id}/retry`. This action is ADMIN-only, preserves the prior attempt count and last error for operational context, and rejects notifications that are already scheduled for automatic retry or are not in a terminal FAILED state. The worker then claims the requeued record through its normal database-locked polling path.

### Email (SMTP)

SMTP delivery resolves the recipient email from the active user profile; an email address is never accepted from the notification payload. The JSON payload must contain non-empty `subject` and `body` text fields. Example:

```json
{
  "subject": "تکلیف جدید",
  "body": "برای درس ریاضی یک تکلیف جدید ثبت شده است."
}
```

Configure SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD, SMTP_AUTH, SMTP_STARTTLS and NOTIFICATION_EMAIL_FROM in the backend process environment. SMTP is intentionally disabled until a provider is configured. Set SMTP_HEALTH_ENABLED=true when SMTP is configured to include it in application health checks. Do not commit credentials. The app launched directly from the host does not automatically load .env; export these variables into its process environment.

### SMS and push

SMS and PUSH are accepted as channel identifiers for forward compatibility, but no provider adapter is configured yet. They remain FAILED with bounded retries and are not represented as delivered. A provider-specific adapter, credentials, sender identity and consent policy are required before enabling either channel.

## Message intake and idempotency

The application consumes `notification.requested` from the durable RabbitMQ queue. The consumer validates event headers and payload against the notification row created in the same transaction as the outbox event. It records the broker event ID in `PROCESSED_MESSAGES`; the primary key makes redelivery idempotent. Invalid messages are rejected without requeue and routed to the durable dead-letter queue. Transient database failures can be retried by RabbitMQ.

The consumer confirms durable intake only. Delivery is performed by the database-backed worker, not by the RabbitMQ listener, so provider latency does not hold a broker acknowledgement open.

## Security and privacy

Recipient identity is the OIDC subject. Email addresses are resolved from active profiles inside the backend. Payloads must not contain credentials, payment-card data, or unnecessary personal information. Provider credentials belong in secret management. The personal inbox always scopes queries by the authenticated subject; administrative status views remain ADMIN-only. Creating homework from the teacher course page writes an IN_APP notification for each learner enrolled in a classroom assigned to that course. The notification and its outbox event share the homework transaction, and a deterministic per-homework/per-learner idempotency key prevents duplicate requests.

## Operational follow-up

Provider dashboards, bounce/complaint webhooks, SMS adapter, push adapter, template catalog and delivery metrics are not yet implemented. SMTP delivery should be validated with a real provider and verified sender domain before production use. Configure monitoring for FAILED counts, queue depth, delivery latency and stale SENDING claims.
