# State

What the next run needs, not what the last one did. Keep this current at the end of every run.
Layout follows the 100x skill's own: .100x/STATE.md, .100x/must-not-break/<kind>.txt and
.100x/decisions.tsv, so a future 100x run reads what this run wrote. Its run loop, judge and
screenshots assume a web app it can start and photograph, which a native Android app is not, so none
of that is used here. The harness fails if this file is older than the last commit that changed the
app, or if it loses its Stage, its Next step or its risks.

Stage: the ChatGPT-style redesign is complete in code on feature/ui-chatgpt at 1.44.8 (code 75), head
4591817, prerelease v1.44.8-drawer. The 100x layout is in place: .100x/STATE.md, .100x/must-not-break/
and .100x/decisions.tsv, held by test/StateDocTest.java and test/MustNotBreakTest.java. Nothing has been rendered: there is no device and no
screenshot round, so every visual item is NOT RUN.

Next step: run the visual accessibility sweep on a screen, at font scale 2.0, 320 dp wide, in
landscape, with the keyboard open, and with TalkBack in use, then fill the screenshot column of the
two tables in docs/UI_REFERENCE.md and docs/UI_AUDIT.md from what the screens actually show. That is
blocked on his answer about spending the cloud phone balance; until he answers, nothing visual
changes on a guess.

Branch and heads: feature/ui-chatgpt is where all UI work goes, and only there. feature/realtime-agent
carries the agent engine and stays at 1bef68c. main stays at c4e3064. Never push UI work to either.

Version: app/src/main/java/com/freeslide/Version.java holds NAME and CODE, and build.sh reads them, so
the manifest, the file name and the app cannot disagree. A release is one bump plus one commit plus
one prerelease, and the release body carries the fresh-clone exit codes and the sha256 of the asset as
downloaded.

How to pick this up cold, in the workspace box:
    export JAVA_HOME=/tmp/jdk17 PATH=/tmp/jdk17/bin:$PATH ANDROID_HOME=/tmp/sdk2
    export FREESLIDE_KEYSTORE=/workspace/signing/freeslide.jks
    bash test.sh     # plain javac and java, no Gradle, no libraries
    bash build.sh    # writes build/freeslide-<version>-debug.apk
Signing: /workspace/signing/freeslide.jks, alias androiddebugkey, password android, certificate
SHA-256 7de1c1370c4618ae3a104c4be64d5f075fa39661cdd3d5a1e2c7d3b1a92cee19. Every release needs that
same certificate or Android refuses the update. A clone has no keystore, so a clone build needs
FREESLIDE_KEYSTORE set. The GitHub token lives in /tmp/ghtok and is revoked at the end of the session.

## Risks

- Nothing is rendered. Every "done in code" row in the tables means the code exists, compiles and is
  tested, not that a person has seen it. A reviewer reading the tables must not read them as seen.
- The onboarding illustrations are missing on purpose: the art has to be original, so there is no
  mascot or picture yet. Rows 2, 3, 4 and 12 of the clip table stay PARTIAL until there is art.
- A fresh install with no key used to leave the drawer's chat list blank under "Chats". It now says
  there are no chats yet, in one line (DrawerList.emptyLine, wired in MainActivity.renderChats), and
  test/DrawerTest.java fails if the branch or the wiring disappears.
- The screenshot round is the only way to close the visual rows, and it costs cloud phone balance that
  he has not approved spending.
- The must-not-break files (.100x/must-not-break/*.txt) are checked for shape, not for truth: they prove
  a pass named a failure, an expected result and evidence, not that the evidence is the right evidence.
  Read the evidence file, not only the summary line.

## Must not break this pass

Pass P1: the state file, the record, and the drawer's empty chat list. Evidence for each guarded
failure is one file per kind under .100x/must-not-break/: stale-state.txt, drawer-empty.txt. Each one
holds the failure, the expected result, the check that guards it, and the failing run followed by the
passing run. The checks are test/StateDocTest.java, test/MustNotBreakTest.java and test/DrawerTest.java.
