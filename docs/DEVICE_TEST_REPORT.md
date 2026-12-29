# DEVICE_TEST_REPORT.md

**Status: NOT RUN.** This file is in place with the checklist and the pass criteria, and it gets filled
in tomorrow morning on the cloud Android phone, when the free allowance has reset and a request can
actually complete. Nothing in this document is a claim that anything was seen on a device.

Why it waits: a settlement at the provider's reported usage needs one request that finishes. Tonight the
key's daily allowance is spent, so the app falls through to the slower models and answers with 503s and
40-second steps. A device run tonight would prove the ledger refuses and refunds, and would prove nothing
about the path that matters most, the confirmed-usage settlement.

Build to install: `freeslide-1.41.0-debug.apk`, 194268 bytes, sha256
`0c90224d8f81d333d1bf45c8544d1f53d805ed3a52015721072091c5df21b99b`, built from commit 3956a18 with `build.sh` and the usual signing key. If the build changes before
the run, this line is corrected first, so the hash and the tested APK cannot drift apart.

---

## The run, item by item

| # | What is run | Pass looks like | Result |
|---|---|---|---|
| 1 | Install over the previous build | Installs, opens, the bar and settings work as before | NOT RUN |
| 2 | First balance | The journal has one `credits: Credits 1000 of 1000 left today, resets 00:00 Cairo · Paid off` line on first open | NOT RUN |
| 3 | One real request | A `reserve` line, then a `settle` line with `source: provider` and a token count, and the balance lower by that many credits. The same for a streamed answer, which now asks for usage explicitly | NOT RUN |
| 4 | Restart the app | The balance is the same after a restart, not back to 1000; no `day_closed` line unless the Cairo date changed | NOT RUN |
| 5 | Network pulled mid-request | The request lands as `pending` (`source: unconfirmed`), not refunded; the journal says so | NOT RUN |
| 6 | Concurrent requests | Two requests started together both settle, and the balance equals the sum; no negative | NOT RUN |
| 7 | Paid refused while off | With paid off, a request costed in cents is refused with the plain sentence and nothing is charged | NOT RUN |
| 8 | Allowance exhausted | With a tiny allowance set in the fixture, the next request is refused, the balance never goes below zero, and the task pauses with the reset time | NOT RUN |
| 9 | Cap at exactly the remaining budget | Using the fixture (no real spend), a request that would pass the cap is refused before it runs | NOT RUN |
| 10 | Existing features | Chat answers, voice opens and closes, settings save, the pointer draws | NOT RUN |
| 11 | Plan and triage are charged too | The journal shows a `plan` and a `triage` reservation before the first task step, not just the step itself | NOT RUN |

## What will be reported
- The exact journal lines for items 2, 3, 4, 5, 7 and 8, quoted rather than summarised.
- The ledger file's last lines, with the request ids, so the device run can be matched to the balance.
- A screenshot of the settings screen with the balance, once there is one (there is no credits UI yet,
  so item 2 is proven from the journal rather than from a screen).
- A separate device count in the report, kept apart from the 341 automated assertions, as instructed.

## What this run cannot prove
- That the provider billed what the ledger says. The app has no access to the provider's dashboard; it
  can only report what the provider told it in the response.
- A real paid charge. There is no paid provider configured, and the cap is tested with a fixture.
