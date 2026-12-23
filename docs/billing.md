# Billing
Billing owns invoice records and lifecycle. It never stores card numbers, bank credentials, or payment secrets.

## Invoice lifecycle
- DRAFT: internally created; not payable.
- ISSUED: formally issued.
- PAID: settlement confirmed by a trusted payment integration.
- VOID: cancelled before settlement.

Paid invoices cannot be voided. Domain transitions are enforced by the entity and idempotent where safe.

## Data ownership
The module owns BILLING_INVOICES, its migration, repository and specifications. Learner ownership is based on the OIDC subject, never a caller-supplied learner identifier. Amounts use decimal precision and an explicit three-letter currency code.

## Payment integration boundary
Checkout is intentionally not simulated. Before enabling payments, implement a selected provider adapter, signed webhook verification, idempotency keys, reconciliation and transactional outbox events. An invoice is never considered paid merely because a browser submits a success response.
