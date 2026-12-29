# CREDIT_LEDGER_TEST_REPORT.md

Every automated check that covers the credit ledger, what it proves, and the counts. Run with
`bash test.sh` on the machine that builds the app; no phone and no emulator involved.

Result: **477 assertions, 0 failures.** 23 test files, 458 Java checks, plus 19 structural checks in
`test.sh` itself.

---

## 1. Counts by file

| File | Checks |
|---|---|
| ConvoTest | 11 |
| GuardTest | 38 |
| RepeatTest | 17 |
| OnceTest | 9 |
| TailTest | 8 |
| SensitiveTest | 14 |
| AppMatchTest | 11 |
| UrlsTest | 13 |
| RetryTest | 8 |
| HeardTest | 17 |
| AliasesTest | 12 |
| PolicyTest | 28 |
| OrderTest | 14 |
| GenerationTest | 9 |
| OutcomeTest | 18 |
| ObservationTest | 11 |
| TargetTest | 10 |
| UsageTest | 11 |
| PricesTest | 11 |
| **CreditsTest** | **100** |
| RoutingTest | 11 |
| DefaultsTest | 10 |
| CreditGateTest | 9 |
| EndpointsTest | 16 |
| SnapshotTest | 12 |
| **Java total** | **458** |
| Structural (`test.sh`) | 19 |
| **Total** | **477** |

## 2. CreditsTest: what each group proves

**Reservation and settlement (7).** A reservation is accepted when there is room; the estimate is held
while the request runs; settling under it gives the difference back; settling over it is charged in
full; the spend is the provider's number; the ledger records the source; one reserve and one settle
line per request.

**Refund (3).** A refund is accepted, costs nothing, and is written down.

**Duplicates and orphans (5).** A second settlement for one id is refused and does not charge; a
settlement with no reservation is refused and written down; a reservation with no id is refused; a
duplicate reservation is refused and holds no second estimate; an id that was settled cannot be
reserved again.

**Crash recovery (5).** A young reservation is left alone; a stale one is recovered; it is charged at
its estimate; the ledger marks it `unconfirmed`; nothing is left open.

**The day (5).** The spend is on today; the same day does not reset; the next Cairo day opens the full
allowance and writes `day_closed`; a phone that was off for days still resets exactly once.

**The clock (6).** A clock moved backwards gives nothing back and is written as `clock_backwards`;
coming forward again does not reset; an earlier date without the clock moving back is refused too.

**The cap and the paid switch (8).** Paid is off by default; a paid request is refused while it is off;
inside the cap is accepted; one that would pass the cap is refused; the paid spend is counted; a free
model costs nothing and leaves the balance alone; at the cap a paid request is still refused with
credits left.

**The allowance as a setting (4).** It can be set; a request inside it runs; one that would pass it is
refused; the refusal names the shortfall and nothing is reserved.

**The screen line (3).** Credits left today, the reset time, and the paid spend against the cap, in one
shape.

**The third state (10).** An unknown outcome settles at the estimate rather than refunding; it is
charged; it is marked pending; the ledger says `pending` and names the provider; resolving applies the
provider's number; the balance follows; nothing is left pending; a second resolution is refused and
moves nothing.

**Threads (10).**
- Two threads settling one request id: exactly one is accepted, and the charge happens once.
- Twenty threads competing for 100 credits at 10 each: exactly ten are accepted, the balance is never
  negative, it lands at zero, and the ledger's accepted reserve lines equal the ten.
- A settlement and a refund racing for one id: exactly one is accepted, and the balance reflects one
  outcome only.

**Restart and replay (6).** A request interrupted by a shutdown is recovered once on the next start and
charged at its estimate; recovering again does nothing; the balance does not move twice; a replay of
the ledger reproduces the same day, the same spend and the same paid spend; a torn line is skipped, not
counted.

**Settings (6).** A negative allowance becomes zero; an absurd one is capped at 100,000; a negative cap
becomes zero; an absurd cap is capped; clearing the preferences does not hand back the day's spend and
does not open a new day.

**Time, beyond the basics (5).** The day turns over across the Cairo DST changeover and the closed day
is written once; a first read just after midnight is that day and the Cairo date; after a reboot with
the clock moved backwards, nothing is given back.

## 3. The four structural checks in test.sh

1. `Model.java` reserves before it calls a model.
2. `Decider.java` reserves before it calls a model.
3. There is no third file that opens a model connection without reserving; if one appears, the suite
   fails.
4. No file other than `Credits.java` does arithmetic on a balance field; `CreditStore.java` is allowed
   only to restore it from the file it wrote, and is checked for `+=` and `++` on those fields.

## 4. What these tests do not cover

- The file system itself: `CreditStore` writes the ledger and the snapshot, but the tests use an
  in-memory ledger, because `test.sh` runs without Android. The file paths are exercised on the device
  tomorrow, and the torn-write path is proven by the replay tests rather than by cutting a real file.
- Two processes writing at once. The app is one process; the class is synchronised; that is stated as a
  limitation rather than claimed as a guarantee.
- Real provider responses. The three-state decision is proven by construction and by unit tests on the
  ledger, not by a real 503 from a real key. That is the device half.


## 5. Round 2 additions

**Recovery and replay (4 new).** A recovery followed by a replay charges the request once, not twice.
This is the bug the old code had: replaying a 70-credit recovered request against commit 3956a18
returned 140, because both the `settle` line and the `recovered` marker were counted. A `recovered`
marker on its own now adds nothing, and the test asserts both.

**Pending across a restart (5 new).** A request settled at its estimate is still pending after the
process is rebuilt from the same state, a replay of the ledger rebuilds the pending list with the
amounts it was settled at, and a resolution after a restart moves the balance once rather than
computing the difference from zero.

**Usage parsing (`UsageTest`, 11).** OpenAI `usage` with and without a total, Gemini `usageMetadata`, a
stream chunk that carries usage and no choices, a response with no usage, an empty one, a null one,
malformed text, and a zero total. A zero is never read as a billable number.

**Prices (`PricesTest`, 11).** A shipped free model is free, a namespaced one is free, a `:free` one is
free, a paid one is not, an unknown one is treated as paid, a free model reserves no cents, a paid one
reserves at least a cent, zero tokens reserve nothing, a pro model costs more than a lite one, and an
unknown paid model uses the highest default.

## 6. The nine structural checks

1. The only files that can open a connection are Model, Decider, Relay and Web; a new one fails the run.
2. The model endpoint appears in exactly Model and Decider.
3. Model has one endpoint call site and reserves.
4. Decider has one endpoint call site and reserves.
5. Model calls the endpoint in exactly two places, both through a reservation.
6. Model reserves before it calls.
7. Decider reserves before it calls.
8. Only `Credits` does arithmetic on a balance.
9. `CreditStore` only restores the balance, and does no arithmetic on it.

## 7. Round 5: recovery, the real load, and the money migration

Counts on the committed tree: 29 test files, 622 Java checks, 23 structural checks, 645 assertions, 0
failures, `test.sh` exit 0.

New files:

| File | Checks | What it proves |
|---|---|---|
| `CreditFilesTest` | 54 | The real load: reserve, persist, restart, recover, settle; a duplicate settlement after a recovery moves nothing; a late provider number corrects once; a pending request survives two restarts; a torn final line keeps a reservation or a charge and never zero; a malformed middle line refuses everything; an unreadable snapshot with a readable ledger rebuilds from the ledger; no files is a first install; an old-format pair converts and the converted text is handed back to be written |
| `MigrateTest` | 35 | 140 cents becomes 1,400,000 micro-dollars; the money inside held and pending entries is converted; the old snapshot is refused before conversion; converting twice changes nothing; a half-converted pair finishes without doubling; a line whose money cannot be read refuses; the word "cents" inside a reason is not the field |
| `OutboundTest` | 27 | A card number, an identity number and a code never appear in the payload, in ASCII, Arabic-Indic or Persian digits; ordinary numbers survive; every message is scrubbed, not only the last; a quote in the text does not break the body; images and audio are carried next to scrubbed text; a picture is withheld when the screen holds a number |
| `KeyChangeTest` | 24 | A changed key voids the declaration and closes a session; an unchanged key does neither; spaces are not a change; a change with nothing declared still closes the session; a first key and a cleared key are changes; the same rule for the provider and the endpoint |

Grown: `SnapshotTest` (the format is versioned, an old-format file is refused, held and pending come
back, and a snapshot that understates what it holds cannot free the difference) and `SensitiveTest`
(three digit sets, a mixed number read as one number, ordinary Arabic text left alone).

New structural checks (10 new, 23 in total): every file that reaches the model endpoint builds its
payload through `Outbound`; no other file builds a message list; both picture paths ask
`Outbound.allowImage`; `CreditStore` asks `CreditFiles` to load and to write the snapshot; the old money
format is converted before it is read; a file is copied before it is converted; `Prefs` asks `KeyChange`;
and an open session is closed when a change requires it.

What these tests still do not cover: the Android file reads, the copy and the rename inside
`CreditStore`; a real socket closing when a key changes; and anything on a device. `DEVICE_TEST_REPORT.md`
remains NOT RUN.

## 8. Round 6: crash consistency

Counts on the committed tree: 33 test files, 792 Java checks, 24 structural checks, 816 assertions, 0
failures, `test.sh` exit 0.

New files:

| File | Checks | What it proves |
|---|---|---|
| `ReplayTest` | 101 | After a reservation, a settlement, an unknown usage, a resolution, a refund, a recovery, a day change with a reservation open, a month change and a clock moved backwards, the replay of the ledger's own lines gives the same day, spend, hold, paid spend, paid hold, month, last seen time, open reservations, pending requests and settled ids as the live state; a settled or refunded id is still refused after a restart; a replay is repeatable and does not charge twice |
| `CrashTest` | 31 | A torn record then an append then a reload; a crash between the ledger record and the snapshot save; a reservation and a settlement truncated at every byte position, never refused as a tear, never negative, and a reservation cut off after its id is still accounted for; an amount cut off holds what is left instead of charging nothing; a cut-off refund charges nothing; repeated replay and repeated recovery count once |
| `LedgerTest` | 21 | Two records on one line, a field written twice, an amount as text, a fraction or negative, a missing amount, time, day, kind or request id, an unquoted field name and an unknown kind are each refused; a malformed record in the middle refuses the whole ledger with its line number; the same record at the end is treated as a tear |
| `DurableTest` | 17 | A healthy append is written and synced; a failed write and a failed sync are each reported as not written and leave the ledger as it was; a torn tail is backed up, repaired and followed by the new record; corruption refuses the append and writes nothing |

Changed: `CreditFilesTest` now expects the ledger to be the source on every load (one assertion, on his
instruction), and both test ledgers implement the new `boolean append`.

New structural checks: the store asks `CreditFiles` and `Durable` for the load and the append, the old
money format is converted before it is read, a file is copied before it is rewritten, and the append
path syncs.

What these tests still do not cover: the Android file operations themselves, a real power loss, and
anything on a device. `DEVICE_TEST_REPORT.md` remains NOT RUN.

## 9. Round 7: the six bugs, the holds, and the whole path

Counts on the committed tree: 36 test files, 836 Java checks, 24 structural checks, 860 assertions in
the suite's own output, plus the internal assertions of the two exhaustive tests below. `test.sh` exit 0,
`TESTS PASSED`.

New files:

| File | Checks | What it proves |
|---|---|---|
| `HoldTest` | 44 | A correction below the estimate is a negative delta and the ledger still loads; a complete record with no line ending is not appended onto; a number cut in half is not a smaller number; recovery never turns a hold into a charge; a torn settlement with an incomplete amount or id creates no charge; recovery uses the reservation's own amount and not the defaults; a held day refuses everything and is released at midnight; a held month refuses paid work and is released at the month reset; the two releases are independent; a hold survives a restart; a late number is applied once to its own day |
| `TruncationTest` | 80 checks over about 3,000 byte positions | Every one of twenty record kinds, cut at every byte, then loaded, recovered, appended and reloaded, with the exact spent, held and paid totals asserted at each position |
| `RandomTest` | 4,236 assertions | Twelve random sequences of fifty operations with a restart every seven steps; after every step the replay equals the live state on the day, spend, hold, paid spend, paid hold, open reservations and pending requests; no request is charged twice; no refunded request is charged |

Fixed by the audit, each with a test: `settle` and `refund` subtracting from a day's hold that had
already been reset; the first day never being written to the ledger; a torn hold being dropped.

What these tests still do not cover: the Android file operations, a real power loss, and anything on a
device. `DEVICE_TEST_REPORT.md` remains NOT RUN.

## 10. Round 8: the rollover and the period

Counts on the committed tree: 37 test files, 880 Java checks, 24 structural checks, 904 assertions in the
suite's own output. `test.sh` exit 0, `TESTS PASSED`.

New file `PeriodTest`, 24 checks:

| Group | What it proves |
|---|---|
| The month rollover | December has paid spend; the rollover runs; the ledger is cut after zero, one and two of its records, including exactly between `day_closed` and `month_closed`; each cut loads, restarts, and gives January zero paid spend, a whole allowance and the full five-dollar budget, with December's charge still in the ledger and a second load changing nothing |
| The reservation's period | Reserve 15 on 29 December, recover on the 30th, resolve at 5: the 30th is charged nothing, the 30th keeps its whole allowance, December's money carries the charge and the correction, the reloaded state equals the live state on spend, paid spend, hold and day, the 29th's history survives, and a second resolution is refused |
| Across a month | A December reservation recovered and corrected in January charges nothing in January, live and reloaded agree |

Both were failing before the fix in this round: the rollover case loaded with `paid 100000` in January,
and the period case charged 15 credits to the 30th.

What these tests still do not cover: the Android file operations, a real power loss, and anything on a
device. `DEVICE_TEST_REPORT.md` remains NOT RUN.
