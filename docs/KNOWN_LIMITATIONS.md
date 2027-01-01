# KNOWN_LIMITATIONS.md

The honest list for Phase 1. Everything here is either not built, not proven, or true by design.

---

## 1. Trust on a device the owner controls

The ledger lives on the phone, in the app's own storage. A device-local system cannot defend against
the device's owner:

- Someone who moves the phone's clock can shift when a day begins. The app refuses to open a day
  backwards and writes `clock_backwards`, but a determined owner can still arrange to be at a time that
  gives them a fresh allowance, or simply wait for one.
- Someone who edits or deletes the ledger file can change the balance, including deleting the file to
  start again. The app would then rebuild from whatever is left, and would not know what was removed.
- Someone who clears the app's data gets a fresh install and a fresh allowance.

None of these is defended against, and this document does not pretend otherwise. What the app does
defend against is the accidental cases: a crash mid-request, a torn write, a clock that drifts or is
changed by the network, a timezone change, and a model or tool trying to spend.


## The accessibility service does not survive a kill, and the app cannot turn it back on

If the phone kills Freeslide mid-task, the run comes back from its checkpoint, but Android has turned Freeslide's
accessibility service off, and no app may switch its own accessibility service back on: only the owner can, from
Settings. This is a platform rule, not a defect in this app, and it is why a recovered run used to start and then fail
with "screen control is off" and no explanation. The app now says it in the chat, in plain words, with the tap path
(Settings, Accessibility, Installed apps, Freeslide, on), and it keeps the goal so the task can be sent again once the
service is on. **DUZZ DEVICE TEST PASSED on 1.44.74, 1 January**: the message and the kept goal both appeared. Do not
"fix" this by trying to re-enable the service programmatically; that is not possible and any attempt is a lie to the
owner.

## 2. Not built yet

- **No credits anywhere in the UI.** The line exists (`Credits.describe()`), the recent ledger lines
  exist (`CreditStore.recentLines`), and nothing shows them. That was scoped out of Phase 1.
- **No paid provider.** The paid path (cap, cents, `paid_off`) is built and tested, but no provider in
  the app charges money yet, so the only real charges are free-tier ones. The cap is exercised with
  fixtures.
- **Voice is not in the ledger.** Live sessions are charged as sessions under the provider's published
  limits (5 a minute, 20 a day) through the existing `Quota`, as decided. They do not draw on credits.
  In plain terms: `Live.java` has no credit code at all — no reserve, no settle, no gate — so a voice
  session is the one model path that never touches the ledger. Nothing checks that the live model is on
  the free tier either: the id is a constant (`Live.MODEL`) with no price attached. This round did not
  change voice accounting; it is recorded here so it is not mistaken for covered work.
- **The reuse of a reading depends on Android reporting a change.** A screen that changes without an
  accessibility event is reused for up to five seconds (`Observe.REUSE_MS`) before it is read again. Five
  seconds is a chosen bound, not a measured one.
- **The thin-tree threshold is a first guess.** Fewer than five labelled elements means a picture is
  attached (`Observe.THIN_LABELS`). No run on a phone has tuned that number.
- **The safety groups are read off words.** The classifier sees the words on a control and the app it is
  in. A control labelled in a way its lists do not know is judged by where it is, and a harmless press in
  an app that is not on the sensitive list is navigation. The three refusals depend on those word lists
  covering how the phone actually writes them, in English and Egyptian Arabic.
- **Nothing in this round has run on a phone.**
- **No reconciliation with the provider's dashboard.** `resolve` can apply a number when one arrives;
  nothing yet fetches one automatically, because no provider in the app exposes it.
- **`Quota` still counts calls.** It is now an availability signal that feeds the router, not a second
  balance, but it is still there and still counts. Merging it properly is Phase 2 work.

## 3. Proven only in one process

- The threaded tests prove `Credits` under simultaneous calls inside one JVM. The app is a single
  process, and `CreditStore`'s file writes are synchronised, but two processes writing the same ledger
  at once is not tested and is not claimed.
- The file paths (`files/credits/ledger.jsonl`, `files/credits/state.json`) are exercised only on a
  device; the unit tests use an in-memory ledger. The torn-snapshot path is proven by replaying a
  deliberately broken line, not by cutting a real file mid-write.

## 4. Estimates

- The token estimate is characters over four, not a tokeniser. Arabic, code and long URLs cost more
  tokens per character than English prose, so an estimate can be low. A low estimate can let a day end
  slightly over its allowance, because the settled number is the truth.
- The 400-token room for an answer is a fixed allowance, not a measurement.
- A provider that reports no usage leaves every request pending at its estimate. That is deliberate, and
  it means the balance is an estimate for those providers until something resolves it.

## 5. The policy decisions inside the code

- Which HTTP statuses count as "confirmed zero" is a policy: 400, 401, 403, 404, 405, 413, 422, 429, and
  anything before the request was written. A provider that bills for a 429 would break that assumption.
- A pending request older than ten minutes is settled at its estimate on the next start. The ten minutes
  is a constant, not a measurement of the longest possible request.
- The day key is always Africa/Cairo, whatever the phone's timezone. That is intended, and it means the
  reset does not follow the owner when they travel.

## 6. What would make the next phase better
- A credits line on the settings screen and the bar, reading `describe()`, with the last ledger lines
  behind a tap.
- Reading the provider's usage from the streaming path, so streaming requests can settle at a real
  number instead of pending.
- Folding `Quota` into the router as its availability input, and deleting the second counter.


## 7. Added in round 2

- **A pending entry can stay pending forever.** No provider API here returns a past request's bill, so
  the app cannot resolve it on its own. It stays visible as pending and is never silently refunded or
  confirmed. `resolve()` exists for when a number arrives.
- **Streaming usage depends on the provider honouring `include_usage`.** If it does not, the stream
  settles at its estimate and stays pending. That is the intended behaviour, not a bug, but it means a
  provider that never reports usage leaves every request pending.
- **Prices are a policy table, not a feed.** `Prices` treats the shipped free-tier models as free and
  everything else as paid, at conservative cents per thousand tokens. A model that is actually free but
  not on the list would be refused while paid is off; that is the safe direction, and the list is one
  line to change.
- **The paid path has never charged a real cent.** No paid provider is configured. The cap, the refusal
  and the cents accounting are tested with fixtures.
- **`Live` voice is an open decision, not a settled policy.** It is outside the credit ledger today and
  counted as sessions under the provider's published Live limits, but whether it should draw on the
  daily allowance is his to decide.


## 8. Free status: what it is true of, and what the app cannot see

Verified on Google's Gemini Developer API pricing page, read on 29 December 2026:

| Model id | Free Tier input | Free Tier output | Paid tier, per 1M tokens |
|---|---|---|---|
| `gemini-3.8-flash` | Free of charge | Free of charge | $0.75 in / $3.75 out through 31 Dec 2026; $1.50 / $7.50 from 1 Jan 2027 |
| `gemini-3.6-flash` | Free of charge | Free of charge | paid |
| `gemini-3.5-flash-lite` | Free of charge | Free of charge | paid |
| `gemini-3.1-flash-lite` | Free of charge | Free of charge | paid |
| `gemini-2.5-flash-lite` | Free of charge | Free of charge | paid |
| `gemini-helium` | Free of charge | Free of charge | paid |
| `gemini-4-hydrogen` | Free of charge | Free of charge | paid |

The same page says Gemini Carbon and Gemini Neon are not available on the Free tier. Vertex AI is a
different price list and is not covered by any of this.

Three things follow, and the app can only do the first two:

1. **Free holds on the Developer API endpoint only.** `Prices.isFree` requires the endpoint to be
   `generativelanguage.googleapis.com`. Through OpenRouter, a proxy or Vertex, the same id is treated as
   paid.
2. **Free holds for an exact id.** `models/gemini-3.8-flash` is accepted; `google/gemini-3.8-flash`,
   `gemini-3.8-flash-thinking` and `gemini-3.8-flash-preview` are not free.
3. **The app cannot see whether his Google Cloud project has billing enabled.** Under Google's terms, a
   project with an active billing account is a Paid Service even when the price list shows a free tier.
   If his project has billing on, the "free" models are billed and the app's ledger will show them as
   free. **How he can check:** open Google AI Studio, pick the project, and look at the plan and billing
   state for that project (AI Studio shows the project and whether it is on the free tier); or open the
   Google Cloud console for the same project and check that no billing account is linked. If a billing
   account is linked, either unlink it or turn paid on in the app so the spend is counted and capped.


## 9. Round 4 limits, stated plainly

- **The billing tier is a declaration.** The app cannot see whether his project has billing linked, so
  it asks, defaults to Unknown, and treats Unknown as paid. If he declares Free and the project is
  actually billed, the ledger will show those requests as free.
- **Privacy filtering is a number filter.** `Sensitive.scrub` finds card numbers, Egyptian identity
  numbers and one-time codes. It cannot see a name, an address, a photograph of a document, a password
  written in words, or a secret in a language it does not pattern-match. Screenshots are withheld when a
  sensitive number is on screen, but a screen full of private text without such a number is still sent.
- **Encryption protects the files on the phone, nothing else.** Once a request leaves the phone, what
  happens to it is governed by Google's terms, which the settings screen now states.
- **Voice is off unless the tier is Free.** On a paid or unknown tier the voice button refuses with a
  sentence. There is no Live cost reconciliation in this phase.
- **A price the app does not know is refused, not guessed.** Only the seven allowlisted Gemini ids have
  prices in this build. Any other model is refused whenever charges are possible, even with paid on.
- **The price table is dated.** It was read on 29 December 2026 and carries the 1 January 2027 change for
  3.8 and 3.6 Flash. A later change by Google is not in the build until the table is updated.

## 10. Round 5 limits, stated plainly

- **The privacy filter reads numbers, and only numbers.** It now reads ASCII, Arabic-Indic and Persian
  digits, which covers a card number or an identity number typed on an Arabic keyboard. It still cannot
  see a name, an address, a medical result, a password written in words, a message from someone else, or
  anything the pattern does not describe.
- **Content visible only in pixels is not detected.** A picture cannot be read by the filter. The rule is
  a refusal, not an inspection: when the screen text holds a sensitive number, the screenshot and the
  Live frame are withheld. A screen full of private text with no number in it is still photographed and
  sent, and a photo that shows a card, a passport or a message inside the image is not seen at all.
- **Audio is not inspected.** Live voice sends microphone audio to the provider unexamined. A card number
  read aloud is not detected by anything in this app.
- **What the filter covers, exactly.** Chat, the plan, the triage line, tool results, the second
  opinion, the screen text and Live tool results go through `Outbound`. Request ids, auth headers, the
  API key and usage metadata are not touched, by design. A Live frame and a screenshot are decided by
  `Outbound.allowImage`.
- **The billing tier is still a declaration.** Nothing in this round verifies it, and a wrong declaration
  is still the one thing the app cannot catch.
- **The conversion leaves copies behind.** `state.json.v1.bak` and `ledger.jsonl.v1.bak` stay in the
  app's own folder after a migration. They hold old balances and old ledger lines, no keys and no prompt
  text, and they are the reason an interrupted conversion can be finished. They are not deleted
  automatically.
- **The loader and the recovery are tested; the file handling around them is not.** `CreditFiles` is
  plain Java and tested directly. `CreditStore` (the Android file reads, the copy, the rename) is
  exercised by `build.sh` only, and by nothing on a device yet.
- **The key-change session close is proven structurally.** `KeyChange` decides, `Prefs` applies it and
  calls `Live.closeForPolicyChange`, and `test.sh` checks that both calls exist. No test opens a real
  socket and watches it close; that belongs to the device round, which has not run.
- **The device round has still not run.** Every item in DEVICE_TEST_REPORT.md is NOT RUN.

## 11. Round 6 limits, stated plainly

- **The ledger is read in full on every load.** That is what makes it the truth, and it is also a cost
  that grows with the number of records: a ledger of ten thousand lines is read and replayed at every
  start. Nothing compacts or rotates it in this build.
- **A torn record is repaired at a conservative estimate, not at its real cost.** When the amount in a
  cut-off record cannot be read, the whole remaining allowance is held until the day turns over. That
  blocks work the owner might have wanted, and it is deliberate: the alternative is guessing that a
  request which may have cost something cost nothing.
- **The repair keeps copies.** `ledger.jsonl.torn-<time>.bak` and `<file>.before-rewrite-<time>.bak`
  stay in the app's own folder. They hold old ledger lines and old balances, no keys and no prompt text,
  and nothing deletes them automatically.
- **Strict validation refuses a ledger it cannot understand.** A record with an unknown kind, a field
  written twice, or an amount that is not a plain whole number refuses every request rather than
  skipping the record. That is fail-closed by design, and it means a future version that adds a record
  kind must also teach this one about it.
- **The settings in the ledger are audit only.** The allowance, the paid switch and the cap are
  preferences, held by Prefs and applied at load; the ledger records that they changed, and a replay
  does not restore them. The comparison test compares the money and the reservations, not the settings.
- **The durable append is tested against an injected disk, not a real one.** `DurableTest` fails the
  write and the sync separately, and the Android file operations behind them are exercised by
  `build.sh` only, not on a phone.
- **The device round has still not run.** Every item in DEVICE_TEST_REPORT.md is NOT RUN.

## 12. Round 7 limits, stated plainly

- **A hold blocks rather than resolves.** An unresolved hold on the daily allowance stops every request
  until midnight in Cairo; one on the monthly budget stops paid requests until the month resets. Nothing
  in the app can clear it sooner, because the amount it stands for is not known. That is the conservative
  choice he asked for, and it is the one thing that can make the app unusable for a day after a crash.
- **A recovered request is charged to the day and the month it was made in.** This was a limit in the
  previous round and it is fixed: a reservation left open by a crash, recovered the next morning or the
  next month, is settled against its own Cairo day and month, so it does not take anything out of today's
  allowance or this month's budget. The record says which day it belongs to, and the history is kept even
  when that day or month has closed. The one thing it still does is record the *charge* at its estimate:
  nothing else can be known about a request whose answer never came back.
- **A torn record that still carries its id and both amounts is counted in full.** That is deliberate:
  the record was written, so the transaction it describes is treated as having happened, marked
  unconfirmed. A cut anywhere that loses the id or an amount becomes a hold instead.
- **The ledger is still read in full on every load and now validated record by record.** Nothing
  compacts or rotates it, so the cost of a load grows with the number of records.
- **The month and day totals are rebuilt from the day each record carries.** That is what makes the
  rollover crash-safe: a missing `month_closed` marker cannot leak a month of spending into the next one.
  It also means a record whose day key is wrong is counted on the wrong day; the day key is written by
  the same clock call as the record, so the two only disagree if the phone's date changes between them.
- **Strict validation is still strict.** A record with an unknown kind, a duplicated field or an amount
  that is not a whole number refuses every request. A future version that adds a kind must teach this
  one about it.
- **The random and truncation tests are plain Java over the real loader, not over the Android files.**
  The file operations behind them are exercised by `build.sh` only, and by nothing on a device.
- **The device round has still not run.** Every item in DEVICE_TEST_REPORT.md is NOT RUN.

---

## 6. The real-time work (stages 1 to 5)

- **An action's timeout is a verdict, not an interruption.** `Action` records when an action started and
  says so when it ran past its time, but a call already inside the accessibility service cannot be
  cancelled from here. The wait after a gesture is bounded; a wedged system call is not.
- **A takeover is a guess.** It is detected from screen activity while the app's own hands are off the
  phone (`Takeover`), and it pauses rather than acts. A busy screen with nobody touching it (a video, a
  spinner) can pause a run that did not need pausing, and a screen that changes without accessibility
  events cannot be seen at all. One press of Resume undoes a false pause.
- **The checkpoint is a note, not a journal.** It holds the goal, the plan, the last confirmed action and
  the one in flight, and nothing else: no screenshots, no screen text. A note older than twelve hours is
  ignored, and a note that cannot be read is deleted rather than believed.
- **The still-picture voice fallback has never run on a phone.** It uses the phone's own speech recogniser
  and speech engine, both of which vary by device and by whether a recogniser is installed. It says so
  when there is none, but it has not been heard working.
- **Frames now go on change with a five second heartbeat.** A screen that changes without changing its
  element list (a video playing, a spinner) looks unchanged to the fingerprint, so the model sees a
  heartbeat rather than the movement.
- **A permission prompt is named, not decided.** The app says what is in front; the model still chooses,
  and granting a permission is still asked about first.
- **The safety groups are read off words and packages.** A control labelled in a way the lists do not know
  is judged by where it is. That is why an unplaceable action is asked about rather than run.
- **None of stages 2 to 5 has run on a phone.** Every item in the phone checklist is NOT RUN.

## Approvals are finger-only, by decision

The approval card is not exposed to the accessibility tree and cannot be answered by anything automated. Its buttons
carry no id and no description, the agent cannot act on its own screen, the Control API asks Safety before it acts, and
the relay has no path to a tap. An approval the agent can press is not an approval, so this is a decision, not a
fallback: do not "improve" it by giving the card accessible buttons without refusing every automated path in the same
place the tap would be dispatched, with a test for each path.

The consequence is stated rather than hidden: **send, pay and delete approvals are a human test**. A device round run
by an automated harness cannot pass those rows, and they are recorded as a human test rather than as passed.
