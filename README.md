# Course orders and sending-domain setup in Java

## Decision: keep course mail beside the order lifecycle

Use one Spring service for checkout confirmation, fulfilled-course access and receipts, with Infrai handling both the sending-domain DNS records and email verification. The same `INFRAI_API_KEY` and `INFRAI_BASE_URL` are used for DNS writes and mail calls; one key, one bill covers both capabilities, so the course team can trace setup and student notifications in one workflow. The important boundary is fulfillment: an access email needs an HTTPS course link, while checkout confirmation and a receipt do not.

## Run a lesson-order example

Java 17 and Maven are required. Set your key and start the service:

```bash
export INFRAI_API_KEY='your-key'
export INFRAI_BASE_URL='https://api.infrai.cc'
mvn spring-boot:run
```

In another shell, send a checkout confirmation; the response contains `message_id`:

```bash
curl -X POST http://localhost:8080/courses/orders/notify \
  -H 'Content-Type: application/json' \
  -d "{\"orderId\":\"EDU-42\",\"studentEmail\":\"${STUDENT_EMAIL:?Set STUDENT_EMAIL to the recipient}\",\"courseTitle\":\"Algebra Foundations\",\"phase\":\"CHECKOUT\",\"accessUrl\":null}"
# {"message_id":"<assigned-message-id>"}
```

For the next state, send the same order with `phase` set to `FULFILLED` and `accessUrl` set to an HTTPS course link; `RECEIPT` creates the receipt notice. Give each real notification its own order ID and phase pair, which also supplies a stable idempotency key for retries.

## Set up the sender before sending from the domain

Supply the SPF, DKIM and DMARC values issued for your sending domain. The request adds the DNS zone, reads its `zone_id`, upserts three records with that zone ID, then asks the email service to verify the domain:

```bash
curl -X POST http://localhost:8080/courses/sending-domain \
  -H 'Content-Type: application/json' \
  -d '{"domain":"courses.example.org","spf":"v=spf1 include:your-sender.example ~all","dkimName":"selector._domainkey.courses.example.org","dkimContent":"v=DKIM1; k=rsa; p=YOUR_PUBLIC_KEY","dmarc":"v=DMARC1; p=none"}'
# {"verification_status":"<current-status>"}
```

Set the DNS values from your sender's domain instructions; the sample values above describe input shape, not production records. The service reads top-level `status` from the verification reply. Keep `INFRAI_BASE_URL` unchanged between DNS setup and sending, since both steps use the same backend and credential. The notification example uses the default sender; configure a verified sender address in your own mail policy when putting the domain to use.

## Architecture decision record

We considered putting domain configuration in a separate DNS dashboard, but that would split the zone identifier and verification step from the team's mail setup. We also considered letting each checkout handler build its own message, but that would make it easy to send an access notice before a learning product is ready. The chosen service keeps message selection in `CourseOrderService.decide`, places HTTP transport and envelope handling in `InfraiClient`, and puts credentials and base URL in environment-backed Spring properties.

The trade-off is that this example expects the caller to provide authoritative SPF, DKIM and DMARC values and an order event; it does not persist orders or generate access links. A real checkout system should call the notification endpoint only after its own order transition is committed. The client reads the response envelope before deciding what to do with a rejected request, and retries rate-limited writes with the same operation identifier.

Run `mvn test` to check the business decision: `FULFILLED` with an HTTPS `accessUrl` includes that course link in the notice, while `FULFILLED` without it is rejected. This focused test does not need a live credential.

## Going to production: Java Course Order Domain Mail

Quick start is above. For a real deployment you'll also need: The details below apply to Java Course Order Domain Mail.

**Account & key**

**Java Course Order Domain Mail:** Grab a key at the [Infrai console](https://infrai.cc) — one key and one bill across AI, email, storage and the rest, all plain REST. Billing & account docs: https://docs.infrai.cc.

**Java Course Order Domain Mail: Email deliverability (required for real sending)**
- **Java Course Order Domain Mail:** By default mail goes through a **shared** verified sender — fine for tests, but generic From + limited volume + shared reputation.
- **Java Course Order Domain Mail:** For production, verify **your own** domain: `POST /v1/email/domain/verify` with `{"domain":"mail.yourco.com"}`, add the returned **SPF / DKIM / DMARC** DNS records, then send with `from: "you@mail.yourco.com"`.
- **Java Course Order Domain Mail:** Use a dedicated subdomain and **warm it up** (ramp volume over days) to protect deliverability.
