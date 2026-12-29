# PROVIDER_RECONCILIATION_REPORT.md

What happens between a reservation and a settled number, including the cases where the provider never
says what it used. This is the policy the code now implements.

---

## 1. The three states, and why there are three

Before this round, a failed attempt was refunded in full. That is wrong in one direction: a timeout
after the request reached the provider is not proof that nothing was charged, and refunding it would
hand back money the provider may have taken. Inventing a charge instead would be wrong in the other
direction. So there are three outcomes, and each one is a fact the app can defend:

| State | When | What the ledger does |
|---|---|---|
| Confirmed zero | The request never left the phone, or the provider refused it before doing work: HTTP 400, 401, 403, 404, 405, 413, 422, 429 | Refund in full, `source: none`, `status: refunded` |
| Confirmed usage | The response carries a token count (OpenAI `usage`, Gemini `usageMetadata`) | Settle at the provider's number, `source: provider`, `status: confirmed` |
| Unknown | A 2xx with no count, a partial stream, a 408, any 5xx, a socket timeout or drop after the request was written | Settle at the estimate, `source: unconfirmed`, `status: pending`, and a `pending` line in the ledger |

The line between "sent" and "not sent" is the moment the request body is written and flushed to the
connection. Everything before it is a confirmed zero; everything after it is unknown until the provider
says otherwise.

## 2. What "pending" means in practice

- The credits are held against the day, at the estimate, so the balance does not pretend the request
  was free.
- The request stays in `pendingCount()` and in the ledger as `status: pending` until something resolves
  it.
- `Credits.resolve(id, credits, cents, source)` applies a provider number once. If the real number is
  lower, the difference comes back; if higher, the difference is charged. A second resolution of the
  same id is refused, so a replay cannot move the balance twice.
- A request still open after a crash is settled at its estimate on the next start and marked
  `unconfirmed` with a `recovered` line, so it is visible as an estimate rather than as a fact.

Nothing pending is ever shown as billing. The `source` and `status` fields are in the record, and the
screen line says "estimated" wherever the number came from an estimate.

## 3. Providers that report nothing

Some OpenAI-compatible endpoints return no `usage` object at all, and the Gemini streaming path here
does not read one either. For those, every successful call lands in the third state: charged at its
estimate, marked pending. That is deliberate. The alternative, treating a provider that says nothing as
free, is exactly the assumption that produces a bill nobody can explain.

The way out is not a guess: it is a second source. When a provider's dashboard or a later call reports
the real number, `resolve` applies it. Until then the ledger is honest about what it does not know.

## 4. Estimates, and how far off they can be

The estimate is prompt characters divided by four, plus 400 tokens of room for the answer, at one
credit per thousand tokens rounded up. That is a rough token count, not a tokeniser, so it can be wrong
in both directions: a page of Arabic or code can cost more tokens per character than English prose.

What that means for the balance: an estimate that is too low can let a day end slightly over its
allowance, because the charge is the truth and the balance follows it. An estimate that is too high
holds a little more than it should until the settlement gives it back. Neither can produce a negative
balance, and neither is ever presented as a bill.

## 5. What is still uncertain, stated plainly

- The mapping from HTTP status to "confirmed zero" is a policy, not a guarantee. A provider that bills
  for a 429 would break it. The statuses chosen are the ones where the request was refused before any
  work.
- A request that times out and is later retried by the app is a second request with its own id, so it
  reserves and settles on its own. If the provider billed the first one, the first stays pending at its
  estimate, which is the closest the app can get to the truth without the provider's number.
- Voice sessions are not in this ledger. They are charged as sessions under the provider's published
  limits, as decided.


## 6. Streaming, and what changed in round 2

A streamed answer used to be an estimate by construction, because the request never asked for usage and
the reader never looked for it. Now:

- Every stream is sent with `stream_options: {"include_usage": true}`, which is how an
  OpenAI-compatible endpoint is asked to report the numbers.
- Any stream chunk that carries a usage object is read, including the final chunk that has no choices at
  all, which is where OpenAI-compatible providers put it.
- Gemini's own `usageMetadata.totalTokenCount` is read the same way, so a direct Gemini shape settles
  too.
- If the provider ignores the option and reports nothing, the request stays pending at its estimate. A
  missing number is never read as zero.

## 7. Pending may stay pending forever, and that is deliberate

There is no provider API in this app that returns the bill for a past request. So a pending entry can
stay pending indefinitely:

- It is never silently refunded, and never silently confirmed.
- It is visible: `pendingCount()`, a `pending` line in the ledger, and the status field on the record.
- `resolve(id, credits, cents, source)` exists for the day a number arrives, whether from a future
  reconciliation feed, a provider dashboard the owner reads, or a manual correction. A second resolution
  of the same id is refused.

That is the honest position: the app knows what it does not know, and says so in the record rather than
guessing in either direction.


## 8. What counts as free, and what happens to a paid model in the chain

- Free is an exact model id on the Gemini Developer API endpoint, taken from Google's pricing page (the
  table and the date are in KNOWN_LIMITATIONS.md). Nothing else is free: not a name containing "flash",
  not the same id through another endpoint, not a variant with a suffix.
- A paid model at the front of the chain is skipped and the next eligible free model runs, so one paid
  entry cannot end a chat answer. `Routing` decides this and `Model.send` applies it; `plan()` and
  `triage()` pick the first eligible model the same way.
- Only when nothing in the chain may run does the request stop, with one sentence that says paid is off
  and offers the two ways forward.
- The estimate is reserved in cents for a paid model from a conservative table, so no paid model ever
  runs as a zero-cent request.


## 9. Round 4: the declared tier decides the price, and voice is gated on it

- A request costs nothing only when the owner has declared the project Free, the id is allowlisted and
  the endpoint is Google's Developer API. Declared Paid prices everything at paid rates; declared
  Unknown is priced as paid and blocked while paid requests are off.
- Money is kept in micro-dollars, so a small request carries a fraction of a cent instead of being
  rounded up. The ledger records `microUsd` per line, and the settings line prints dollars and cents.
- A model with no price in the table is refused rather than run at zero.
- Live is allowed only on a declared Free tier, checked on start and on resume, and an open session is
  closed when the tier, key, provider or endpoint changes.
