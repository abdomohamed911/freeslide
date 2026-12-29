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

## 2. Not built yet

- **No credits anywhere in the UI.** The line exists (`Credits.describe()`), the recent ledger lines
  exist (`CreditStore.recentLines`), and nothing shows them. That was scoped out of Phase 1.
- **No paid provider.** The paid path (cap, cents, `paid_off`) is built and tested, but no provider in
  the app charges money yet, so the only real charges are free-tier ones. The cap is exercised with
  fixtures.
- **Voice is not in the ledger.** Live sessions are charged as sessions under the provider's published
  limits (5 a minute, 20 a day) through the existing `Quota`, as decided. They do not draw on credits.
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
- **`Live` voice is outside the ledger by design.** Sessions are counted under the provider's published
  Live limits, as approved.
