# PHASE1_VALIDATION_REPORT.md

Phase 1 is the credit ledger. This report says what was validated, how, and what the result was. It is
the code half only: the device half is in DEVICE_TEST_REPORT.md and has not run yet.

Source: `abdomohamed911/freeslide` main at 3956a18 (Phase 1 landed at b672171, validation on top).
Build: `build.sh` green, `build/freeslide-1.41.0-debug.apk`, 194,268 bytes, exit 0.
No release was made, no Phase 2 work started, and no existing test was changed or removed.

---

## 1. The five safeguards, and where each one lives now

| His rule | How it is kept | Proven by |
|---|---|---|
| The append-only ledger is the source of truth | Every state change is one line appended to `files/credits/ledger.jsonl`. The snapshot is written after every line and is thrown away if it is torn; the balance is then replayed from the ledger. | `Credits.replay`, the torn-snapshot path, and the replay tests |
| No duplicate reservations or settlements | A request id reserves once and settles once. A second reserve, a second settle, a settle with no reservation, and a second resolution of a pending request are each refused and written down. | The duplicate, double-settle and no-reservation tests, plus the two threads racing for one id |
| Models and tools cannot modify a balance | There is no setter in `Credits` at all, only `reserve`, `settle`, `settleUnknown`, `resolve`, `refund`, and each needs a request id that already exists. `Model.send` and `Decider` are the only callers, and a structural check in `test.sh` fails the build if any other file opens a model connection or does arithmetic on a balance. | Two structural checks in `test.sh`, both green |
| Interrupted streams and unknown usage go to pending reconciliation | Three states instead of two: confirmed zero (refund), confirmed usage (settle at the provider's number), unknown (settle at the estimate, marked `pending`, resolvable once). | The three-state tests, and PROVIDER_RECONCILIATION_REPORT.md |
| Clock manipulation cannot create a daily allowance | The Cairo day is computed on every read; the last time the app looked at the clock is kept; a time earlier than that, or a date earlier than the stored day, opens no day and is written as `clock_backwards` or `day_refused`. | Six time cases, including the DST changeover and a reboot followed by a clock moved backwards |

## 2. What changed in this round

- **Three usage states** in `Model.send`: `Attempt.sent` is set the moment the request is written, and
  `Attempt.zeroUsage` for the refusals that prove nothing was billed. The decision is one block: token
  count, then confirmed zero, then pending.
- **`Credits.settleUnknown` and `Credits.resolve`**: a pending request can be corrected once when the
  provider's number turns up, and never twice.
- **Reservations survive a restart**: they are part of the saved state and are rebuilt by a ledger
  replay, so a request that was running when the app was killed is settled at its estimate rather than
  forgotten. This was a real gap found by the shutdown test, not a hypothetical.
- **Ledger records for audit**: transaction id, request id, kind, credits, cents, time, day key, model,
  provider, reservation, status, token count. No prompt text, no keys.
- **Torn-write detection**: the snapshot ends with a sentinel; without it the snapshot is discarded and
  the balance is replayed from the ledger, which is deterministic and takes each line once.
- **Settings clamped**: allowance and cap between 0 and 100,000, paid off by default, cap 500 cents.
  Losing the preferences cannot open a day or hand back the day's spend.

## 3. Test result

| | Count |
|---|---|
| Test files | 23 |
| Java checks | 458 |
| Structural checks in `test.sh` | 19 |
| Total assertions | 477 |
| Failures | 0 |

`CreditsTest` alone is 100 checks, up from 53, and 14 of those are threaded. `UsageTest` (11) and
`PricesTest` (11) are new with round 2.

Build: green. Version number unchanged at 1.41.0 / 50, because this is not a release.

## 4. Files changed in this round

| File | Change |
|---|---|
| `app/src/main/java/com/freeslide/Credits.java` | +287 lines: three-state settlement, `resolve`, pending tracking, audit fields on every ledger line, reservations in the saved state, ledger replay, settings clamps |
| `app/src/main/java/com/freeslide/CreditStore.java` | +73 lines: sentinel on the snapshot, rebuild from the ledger when it is missing, torn or unreadable, and the held reservations in the saved state |
| `app/src/main/java/com/freeslide/Model.java` | +30 lines: `sent` and `zeroUsage` on the attempt, and the three-way settlement decision |
| `test/CreditsTest.java` | +214 lines: the pending, threading, replay, settings and time cases |

## 5. What this report does not claim

- Nothing here was seen on a phone. The device half is tomorrow, on the cloud phone, with a key that
  has an allowance again.
- No credits appear anywhere in the UI yet. That was scoped out of Phase 1 and stays out until Phase 2
  or a small UI phase he approves.
- The threading tests prove the class's own boundaries in one process. They do not prove the file
  system under two processes at once, because the app has one process; that is stated in
  KNOWN_LIMITATIONS.md.


---

## 6. Round 2: the ten required fixes

| # | What he asked for | What was wrong | What it is now | The test that pins it |
|---|---|---|---|---|
| 1 | Idempotent replay and recovery | The replay counted both the `settle` line and the `recovered` marker, so a recovered request was charged twice. Proven on the old code: replaying a 70-credit recovered request returned 140. | `recovered` is a marker and adds nothing; the `settle` line beside it is the charge. | `a replay after a recovery still charges it once` (70, not 140), plus `a marker alone adds nothing` |
| 2 | Streaming usage | The stream never asked for usage and never read it, so every streamed answer was an estimate. | `stream_options.include_usage` is sent on every stream, and any chunk that carries a usage object is read, including chunks with no choices. | `UsageTest` (11 checks: OpenAI, Gemini, stream chunk, empty, malformed, zero) |
| 3 | Complete ledger coverage | Three paths called the endpoint directly: `plan()`, `triage()` and `test()`. | All three go through a reservation: `plan` and `triage` through a new `oneShot` helper, `test` through `send`. Voice stays sessions under the provider's Live limits, as approved. | `Model.java calls the endpoint in exactly two places` and the call-site audit in `test.sh` |
| 4 | Decider refund safety | It refunded in a `finally` for any failure, including after the request was sent. | Same three states as the task path: refund only for a pre-send failure or a 4xx refusal, pending otherwise. | The Decider path is covered by the call-site audit and by the three-state tests on the shared rules |
| 5 | Pending persistence | Pending ids lived only in memory, so a restart forgot them, and a resolution after a restart computed the wrong difference. | Pending entries are saved with the amount they were settled at, rebuilt by a replay, and resolvable after a restart. | `it is still pending after a restart`, `a replay rebuilds the pending list`, `it can be resolved after the restart`, `the resolution moved the balance once` |
| 6 | Call-site audit | The check only looked for the word "reserve" in a file. | `test.sh` now names every file allowed to open a connection (Model, Decider, Relay, Web), requires the model endpoint in exactly Model and Decider, one call site each, and exactly two endpoint calls in Model. A new path fails the suite. | The four audit checks, all green |
| 7 | Reports committed and corrected | They were only in the message. | The five documents are committed in `docs/` and the numbers in them are this round's. | `git show --stat` on the commit |
| 8 | Refund rule restated | Same as 4, for both callers. | 400, 401, 403, 404, 405, 413, 422, 429 and a request that never left the phone: refund. 408, 5xx, timeouts after the write, a 2xx with no count, a partial stream: pending. | The three-state tests and the reconciliation report |
| 9 | Paid enforcement | Every request reserved zero cents, so a paid model would have run for free. | `Prices` classifies models: the shipped free-tier ones and anything marked free cost nothing; everything else reserves estimated cents from a conservative table, and with paid off it is refused before it runs. | `PricesTest` (11 checks) |
| 10 | Fail closed | With no context the app got a throwaway balance, and an unreadable snapshot started a fresh one. | `CreditStore.get()` returns null when there is no trustworthy ledger, and `Model`/`Decider` refuse the request with a plain sentence. A genuine first install (no files at all) still starts normally. | Code path plus the device round; there is no unit test that can build an Android store |


---

## 7. Round 3: the five fixes

| # | What he asked for | What it is now | The test that pins it |
|---|---|---|---|
| 1 | Verify `gemini-3.8-flash` free status and add it | Checked on Google's own pricing page on 29 December 2026: input and output "Free of charge" on the Free Tier, paid $0.75/$3.75 per million through 31 Dec 2026. All seven verified ids are in `Prices.FREE_IDS`, including `gemini-3.8-flash`. Carbon and Neon are excluded because the page says they have no free tier. | `DefaultsTest` (the answer model is free and is the one he named), `PricesTest` (each id free; carbon and neon not) |
| 2 | Paid model in the chain must not fail the request | `Routing` picks the first model that may run; `Model.send` filters the chain, logs how many paid models it skipped, and only stops when nothing may run, with one sentence. `plan()` and `triage()` use the same rule. | `RoutingTest`: paid first then free, several paid before a free, none eligible, and with paid on nothing is blocked |
| 3 | Default model coverage | The defaults live in `Defaults.java`, free of Android, and a test walks every one of them. | `DefaultsTest`, 10 checks |
| 4 | Exact ids, never substrings | `Prices.isFree(model, endpoint)` strips only `models/`, requires an exact id, and requires the Developer API endpoint. | `PricesTest`, 31 checks including provider prefixes, suffixes, preview, carbon, neon, empty and null |
| 5 | Fail-closed regression test | `CreditGate.canRun` is a tested decision: no context refuses, files that exist but cannot be read refuse, a genuine first install runs. `CreditStore` uses it. | `CreditGateTest`, 9 checks |

The classification settled on for each default model, with the source:

| Model | Classification | Source |
|---|---|---|
| `gemini-3.8-flash` (ANSWER_MODEL) | Free on the Developer API | Google pricing page, Free Tier row: input "Free of charge", output "Free of charge" |
| `gemini-3.6-flash` | Free on the Developer API | same page |
| `gemini-3.5-flash-lite` (MODEL) | Free on the Developer API | same page |
| `gemini-3.1-flash-lite` | Free on the Developer API | same page |
| `gemini-helium` | Free on the Developer API | same page |
| `gemini-4-hydrogen` | Free on the Developer API | same page |
| `gemini-2.5-flash-lite` | Free on the Developer API, in the allowlist, not in the shipped chain | same page |
| `gemini-carbon`, `gemini-neon` | Not free: the page says no Free tier | same page |
| anything else | Paid: refused while paid is off, reserved in cents when on | policy in `Prices` |


---

## 8. Round 4: billing tier, Live gate, fail-closed load, exact endpoint, privacy

**1. Billing tier, declared not guessed.** `Prices.Tier` is FREE, PAID or UNKNOWN, default UNKNOWN, and
it is the owner's declaration about his Google project. The app never verifies it and the screen says
so. It is reset to UNKNOWN whenever the key, the provider or the endpoint changes, and that reset also
closes an open voice session. The tier is shown at the top of the settings screen with the credits line,
and tapping it cycles Free, Paid, Unknown.

- FREE: the allowlisted ids on Google's endpoint cost nothing.
- PAID: every model is priced at paid rates, allowlisted ones included.
- UNKNOWN: priced as paid, and blocked while paid requests are off.

**2. Prices per model, input and output, with dates.** In micro-dollars so a fraction of a cent is
carried instead of being rounded up per request. Verified on Google's pricing page on 29 December 2026:
3.8 Flash and 3.6 Flash are 0.75 in / 3.75 out per million through 31 December 2026 and 1.50 / 7.50 from
1 January 2027; 3.5 Flash-Lite 0.30 / 2.50; 3.1 Flash-Lite 0.25 / 1.50; 2.5 Flash-Lite 0.10 / 0.40;
Helium and Hydrogen 1.50 / 7.50. A model with no known price is refused whenever charges are possible.

**3. Live is blocked unless the declared tier is Free**, in one place: `Live.startOnce` before anything
opens, and again in `resume`. `Prices.liveAllowed` is the single predicate. A tier, key, provider or
endpoint change calls `Live.closeForPolicyChange`, which stops an open session. No Live cost
reconciliation in this phase, as instructed.

**4. Fail closed inside the load itself.** `Snapshot.parse` is a plain function that refuses an empty
snapshot, a missing sentinel, a truncated one, one with no day, and one with a negative allowance. When
it refuses, the ledger is replayed; when that fails too, `CreditGate` refuses and the app sends nothing.
A genuine first install still starts.

**5. Exact endpoint.** `Endpoints.isGoogleDeveloperApi` parses the URL: https only, host exactly
`generativelanguage.googleapis.com`, no user-info, no port other than the default or 443. No contains,
prefix or suffix matching anywhere the app decides an endpoint is Google's.

**6. Privacy.** Before a key is used, the settings screen states Google's current data-use terms for the
Free and Paid tiers, in Google's own words: free tier prompts and responses are used to improve its
products and reviewers may read them; paid tier content is not, except unpaid quota in the EEA,
Switzerland and the UK; and a project with billing linked is a Paid Service even when the price list
shows a free tier. `Sensitive.scrub` removes card numbers, Egyptian identity numbers and one-time codes
from the screen text before it is sent, and a screenshot or a Live frame is withheld entirely when the
screen holds one of those. Tested in `SensitiveTest`.
