# Release audit

Deliverables for the master execution prompt, in the order they are being written. Evidence rule for every file
here: a claim about the code names the file and the line; a claim about the phone names the round, the build and the
journal line or screenshot. Nothing is marked passed from source alone.

| # | File | State |
| --- | --- | --- |
| 1 | `01-architecture.md` | written, from source at 249e167 (1.44.56) |
| 2 | `02-feature-inventory.md` | written, from source at 249e167, device column from rounds to 1 Jan 11:43 |
| 3 | `03-jarvis-comparison.md` | not started. The comparison report the prompt references was never delivered, so this is rebuilt from the Jarvis source |
| 4 | `04-gap-analysis-and-plan.md` | not started |
| 5 | `05-qa-report.md` | not started. Device sections stay empty until the tester's evidence arrives |
| 6 | `06-bug-tracker.md` | not started |

Branch: all work is on `feature/ui-chatgpt`, which is the branch every published build and every tester round has
used. `main` and `feature/realtime-agent` are untouched. The master prompt names `feature/realtime-agent` as the
working branch; that is flagged for a decision rather than switched silently, because switching would break the
release and tester pipeline mid-round.
