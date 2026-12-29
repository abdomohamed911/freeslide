# PHASE1_VALIDATION_REPORT.md

Phase 1 is the credit ledger. This report says what was validated, how, and what the result was. It is
the code half only: the device half is in DEVICE_TEST_REPORT.md and has not run yet.

Source: `abdomohamed911/freeslide` main. Round 5 is on top of 3bec9fa.
Round 8 build: `build.sh` exit 0, `build/freeslide-1.41.0-debug.apk`, 214,748 bytes,
sha256 44657bb82d2c1952da5c2498976b5f4cb1f9f4ddeaf65a7e70d4e3acf3ea7792.
Round 7 build: 214,748 bytes, sha256 e6794dbd...
Round 6 build: 210,652 bytes, sha256 07396a8c...
Round 5 build: 206,556 bytes, sha256 3508114d...
Round 1 source: main at 3956a18 (Phase 1 landed at b672171, validation on top).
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

## 9. Round 5: recovery, key policy, wider privacy, the real load, the money migration

Seven items, all of them code and tests. No Phase 2, no device validation, no rewrite, and no existing
test deleted or weakened: two fixtures were moved to the new file format because the format is what
changed, and both keep the assertion they always made.

**1. A restart restores what was reserved, not only what was spent.** This was a real bug, and the
report before this one did not catch it. The snapshot wrote `held` and `pending` and `Snapshot.parse`
threw both away, so after a restart the balance said 40 credits were reserved and nothing was holding
them: the reservation could not be settled, the money it had set aside stayed set aside for ever, and a
pending request could no longer be corrected. `Snapshot.parse` now reads both lists, `Credits` rebuilds
its open reservations and its pending set from them, and the reservations win when they disagree with
the saved totals, because a snapshot that understates what it holds would free credits it has already
promised. Tested end to end: reserve, persist, restart, recover, settle. A duplicate settlement after a
recovery moves nothing, and a late provider number corrects a recovered request exactly once.

**2. A saved key only voids the declaration when it really changed.** `setApiKey` used to reset the tier
and close a call unconditionally, so saving the settings screen with the same key threw away a
declaration the owner had made. `KeyChange` is now a plain function that says what a change does: an
unchanged key (after trimming) does nothing at all, and a changed key voids the declaration and closes
an open voice session at once, even when no declaration was left to void, because the open socket is
still authenticated with the old key. The same rule now covers the provider and the endpoint, which had
the same defect. Tested for a changed key, an unchanged key, a key that differs only by spaces, a first
key, a cleared key, and the provider and endpoint cases.

**3. Privacy, wider and in one place.** The scrubber now reads three digit sets: ASCII, Arabic-Indic
(U+0660-U+0669) and Persian (U+06F0-U+06F9), and reads a mixed number as one number. The enforcement
point is new: `Outbound` is the only thing that turns messages into the bytes that are sent, and both
`Model` and `Decider` build their bodies through it. That closes the gaps the previous round left open:
the chat history, the plan prompt, the triage prompt, tool results and the second opinion were going out
unscrubbed, because the scrub happened where the screen text was collected rather than where the payload
leaves. Screenshots and Live frames are decided by `Outbound.allowImage`, and a Live tool result is
scrubbed before it is sent back to the model. The tests assert the property directly: the sensitive value
is not in the payload `Outbound` builds, which is the payload the app sends. Structural checks in
`test.sh` fail the build if a file that reaches the model endpoint does not build its payload through
`Outbound`, or if any other file builds a message list.

What this cannot do is unchanged and now written down in KNOWN_LIMITATIONS.md: it finds numbers. It
cannot see a name, an address, a medical result, a password in words, a photograph of a document, or
anything visible only in pixels, and audio is not inspected at all.

**4. The load and the recovery that are tested are the ones the phone runs.** The reading, the replay,
the conversion and the refusal decision moved out of `CreditStore` (which needs Android) into
`CreditFiles`, as plain Java. `CreditStore` now only touches files: it reads them, asks `CreditFiles`,
keeps a copy of anything it is about to convert, and writes what it is told. The tests drive
`CreditFiles.load`, not a helper beside it, and the snapshot the tests read back is the one the phone
writes. Invalid ledger history refuses every request, with the line number in the journal. A torn final
line is handled conservatively: if it names a reservation, the reservation is kept and recovered at its
estimate, marked unconfirmed; if it names a charge, the charge is counted and marked pending; if it
repeats a request the readable part of the ledger already recorded, it is not counted a second time.
Nothing in that path ever turns a charge into zero.

**5. The money unit change is a migration, not a break.** The persisted format is versioned: format 2
says `"v":2` and keeps money in `paidMicro` and `microUsd`. Format 1 kept cents in `paid` and `cents`,
and it is converted on the first load, not read. One cent is 10,000 micro-dollars, so every old value is
multiplied once, including the money inside the reservations and the pending list. The converted files
are written only after a copy of the original is on disk (`state.json.v1.bak`, `ledger.jsonl.v1.bak`),
and the new text goes in through a rename, so a crash leaves one complete version or the other. If the
copy or the conversion fails, nothing is written and every request is refused, which keeps the
originals. The conversion is idempotent twice over: a format-2 snapshot says so, and a converted ledger
line has no `cents` field left. An interrupted migration finishes on the next start without doubling
anything, and a line whose money field cannot be read refuses the ledger rather than converting a charge
to zero.

**6. Validation.** `test.sh` exit 0, `TESTS PASSED`: 29 test files, 622 Java checks, 23 structural
checks, 645 assertions, 0 failures. `build.sh` exit 0, APK 206,556 bytes, sha256 above. New test files:
`OutboundTest`, `MigrateTest`, `CreditFilesTest`, `KeyChangeTest`. `SnapshotTest` and `SensitiveTest`
grew; no assertion was removed from either.

**7. What is still not run.** The device round. Every item in DEVICE_TEST_REPORT.md is NOT RUN, and the
key-change session close is proven by the code path and a structural check, not by a call on a phone.

## 10. Round 6: the ledger is the truth on every load, a torn record is repaired, and a write that did not happen stops the request

Seven items. No Phase 2, no device validation, Java and `build.sh`, architecture and provider behaviour
unchanged, and every existing test kept.

**1. The ledger is reconciled on every load.** The load used to trust a complete snapshot and read the
ledger only when the snapshot was unusable, so a crash between the ledger record and the snapshot save
left a transaction the app never saw again: the snapshot said 10 credits and the ledger said 15. Now
every record is validated and the whole ledger is replayed on every load, the replayed balance is the
one that is used, and the snapshot is a cross-check that is rewritten whenever it disagrees. The crash
case is a test: a stale snapshot plus a ledger one charge ahead loads at the ledger's number, reports why
in the journal, and the next load finds nothing left to rewrite.

**2. A torn final record is repaired before anything is appended.** Every append inspects the final
record first. A complete ledger gets a plain append. A ledger whose last record is incomplete is copied
to `ledger.jsonl.torn-<time>.bak`, the transaction it describes is written again as a complete record,
and the new record follows it - so a new transaction is never concatenated onto half of an old one.
Corruption anywhere before the last record is refused, not repaired, and nothing is written.

**3. A reservation whose amount is unknown is never zero.** `Snapshot.parse` refuses a held or pending
entry whose amount cannot be read, instead of counting it as nothing, and a torn record whose amount
itself was cut off is repaired at the documented conservative estimate: the whole remaining daily
allowance and the whole remaining monthly budget are held, so every unsafe request is blocked until the
day turns over. Nothing is invented as a charge and nothing is invented as a refund - a reservation
stays a reservation, which recovery settles at its estimate and marks unconfirmed.

**4. Every record is checked, strictly.** A scanner reads each record's members and refuses two records
run together on one line, a field written twice, an amount that is a string or a fraction or negative, a
missing amount, a missing time or day, a transaction with no request id, a field name that is not
quoted, and a kind this app does not write. A refused record in the middle refuses the whole ledger with
its line number; the same record at the end is treated as a tear.

**5. The crash tests he named**, all plain Java through the real loader: a torn record then an append
then a reload; a crash between the ledger write and the snapshot save; a reservation and a settlement
truncated at every byte position; duplicate fields and merged records; repeated replay and repeated
recovery. The truncation loops assert, at every position, that the ledger is never refused for a tear,
that no balance goes negative, and that a reservation cut off after its id is still accounted for.

**6. The replay now matches the live state, and finding that out fixed two real bugs.** `at` was read
with the integer parser, so epoch milliseconds overflowed to zero and `lastSeenMs` and `monthKey` came
back wrong after a restart; it is read as a long now. The first clock read returned before the month was
set, so on a fresh balance the month rollover would never have been seen; it sets the month now. The day
change writes a `day_opened` record, so a replay knows which day the balance is on without waiting for
the next request, and the replay only moves the day forward, exactly as the live path refuses a date
that is earlier. Settled and refunded ids are written down (bounded to 500), so a duplicate is still
refused after a restart. A reservation left open across midnight stays open but is no longer part of
today's hold, and the replay counts it the same way. `ReplayTest` compares the live state with the
replay of its own lines after each operation: the day, the spend, the hold, the paid spend, the paid
hold, the month, the last seen time, the open reservations, the pending requests and the settled ids.

**7. A write that did not happen stops the request.** `append` flushes and syncs before it reports
success, and a sync failure counts as a failure: a record in the page cache is not a record. The append
answers true only when the record is durably on the disk, `reserve` takes the reservation back out of
the live state and returns `NOT_RECORDED` when it is not, and every caller treats that as a refusal, so
no request runs. `DurableTest` injects the write failure and the sync failure separately, and checks the
state is left as it was.

**Result.** `test.sh` exit 0, `TESTS PASSED`: 33 test files, 792 Java checks, 24 structural checks, 816
assertions, 0 failures. `build.sh` exit 0, APK 210,652 bytes, sha256 above. New test files:
`ReplayTest`, `LedgerTest`, `CrashTest`, `DurableTest`. `CreditFilesTest` changed one assertion because
the behaviour it described changed on his instruction: the load is a ledger load now, not a snapshot
load, and the checks that the reservations and the pending list come back are kept.

**Still not run.** The device round. Every item in DEVICE_TEST_REPORT.md is NOT RUN.

## 11. Round 7: the six reproduced bugs, the hold rules, and an audit of the whole ledger path

Six bugs he reproduced, each fixed with a test, then the path audited end to end. Java only, same
architecture, no provider, billing or privacy change beyond the hold rules, no Phase 2.

**1. A correction below the estimate made the whole ledger unreadable.** `resolve` writes the
difference, which is negative when the provider used less, and validation rejected every negative
amount, so one such record refused the entire ledger and nothing ran. A signed amount is now allowed on
a `resolve` record and on nothing else.

**2. A complete final record with no line ending got a plain append**, which ran two records together.
The append now rewrites the ledger with a line ending between them.

**3. A number cut in half was read as a smaller number** (15 became 1). A number now counts only when
it is followed by a comma or a closing brace, so a cut amount is unknown rather than smaller.

**4. A hold was turned into a charge by recovery**, taking the whole remaining allowance. Recovery no
longer touches a hold at all: a hold blocks work, adds nothing to the spent totals, and is released
only by the reset that covers it.

**5. A torn settlement or resolution with an incomplete amount or id created a charge.** It now creates
none: the record becomes a hold, the original reservation is left exactly as it was, a partial id is
never matched to a request, and nothing is charged twice.

**6. Recovery used the default allowance and cap.** The estimate that produced the old charge is gone
with the estimate itself; recovery settles a reservation at its own recorded amount and takes nothing
from the defaults, and the owner's settings are applied by the store before recovery runs.

**The hold rules, as he wrote them.** A hold is a record: it survives a restart, it blocks the work it
covers, and it adds nothing to any spent total. Unknown daily amount: every request is blocked until the
next Cairo midnight. Unknown paid amount: paid requests are blocked until the monthly reset, and free
requests continue once no daily hold applies. Both unknown: both holds. One known: the known one is
kept and only the unknown one is held. A daily reset does not release a monthly hold, and a monthly
reset settles nothing and charges nothing. A confirmed number that arrives later resolves the request
exactly once, against the day and the month it was made in, and a correction that lands after that day
or month has closed is written down without moving today's allowance or this month's budget.

**What the audit found beyond the six.** Three more, each now a test:
- `settle` and `refund` took a reservation's credits off *today's* hold even when the reservation was
  made yesterday and today's hold had already been reset, which made the balance in memory disagree
  with the replay. They now subtract only what this day and this month are still holding.
- The first clock read set the day in memory and wrote nothing, so a replay of a fresh ledger did not
  know which day the balance was on. The first day is written as a `day_opened` record.
- A torn `hold` record was dropped, which would have released work nobody had accounted for. A torn
  hold is kept, and the work it covers stays blocked.

**Acceptance, run.** `TruncationTest` takes every kind of record the app writes - twenty of them,
including the refusals, the rollovers and the holds - and cuts each one at every byte position. For
every cut it loads, recovers, appends and reloads, and asserts the exact spent, held and paid totals:
a cut record is either fully accounted for or held, never partially counted. `RandomTest` runs twelve
random sequences of fifty operations each, with a restart every seven steps, and after every single
step asserts that the replay of the ledger equals the live state on the day, the spend, the hold, the
paid spend, the paid hold, the open reservations and the pending requests; at the end it asserts no
request was charged twice and no refunded request was charged at all. `HoldTest` covers the six bugs and
each hold rule, including the two releases separately and a late number applied once to its own day.

**Result.** `test.sh` exit 0, `TESTS PASSED`: 36 test files, 836 Java checks, 24 structural checks, 860
assertions in the suite's own output, plus 80 checks inside `TruncationTest` (about three thousand byte
positions) and 4,236 assertions inside `RandomTest`, all green. `build.sh` exit 0, APK 214,748 bytes,
sha256 above.

**Still not run.** The device round. Every item in DEVICE_TEST_REPORT.md is NOT RUN.

## 12. Round 8: the month rollover and the reservation's own accounting period

Two bugs, both reproduced first with a failing test, then fixed. No Phase 2, no refactor, nothing
unrelated.

**1. A crash during the month rollover charged December's spending to January.** The paid total was
accumulated and then reset by the `month_closed` marker, so a crash after `day_closed` but before
`month_closed` left the ledger on 1 January with no marker, and every December charge counted against
January's five dollars. Reproduced before the fix: a ledger cut after zero, one and two of the rollover's
records all loaded with `paid 100000` in January.

The fix is not a better order of records; it is attribution. Every charge now belongs to the month of the
record that incurred it, and the month's total is the sum of the charges whose month is the month the
balance is in. The `month_closed` record stays as an audit marker and no longer decides anything, so a
crash between any two records the rollover writes recovers to the right state, and running the rollover
twice changes nothing. December's records are untouched and still in the ledger.

Tested by cutting the ledger after every single record the rollover wrote, including exactly between
`day_closed` and `month_closed`: each cut is loaded, a restart is run on it, and January's paid spend,
January's allowance, the full January budget and December's preserved history are all asserted.

**2. A reservation recovered the next day was charged to the next day.** `settle` added the charge to
whatever day it happened on, so a request made on 29 December and recovered on the 30th took 15 credits
out of the 30th, and the later correction at 5 could not put them back because the correction belongs to
the 29th. Reproduced before the fix: `recovery does not charge the 30th: spent 15`.

Every settlement and correction is now attributed to the Cairo day and month of the reservation itself,
which is what the pending entry already carried. A request from a closed day or a closed month is still
written down - the record says which day it belongs to - but it does not move today's available credits or
this month's paid spending. The money is still the month's: a December request recovered on 30 December
counts against December's budget, and one recovered in January does not count against January's.

Tested across a day boundary and across a month boundary, with the live state, the reloaded state and the
replay compared field by field, the pending and held lists checked, a second resolution refused, and the
closed day's history asserted.

**Result.** `test.sh` exit 0, `TESTS PASSED`: 37 test files, 880 Java checks, 24 structural checks, 904
assertions in the suite's own output, plus the internal assertions of `TruncationTest` and `RandomTest`,
all green. `build.sh` exit 0, APK 214,748 bytes, sha256 above. The limitation about a recovered request
being charged on the recovery day is removed from KNOWN_LIMITATIONS.md because it is fixed.

**Still not run.** The device round. Every item in DEVICE_TEST_REPORT.md is NOT RUN.
