---
status: completed
revision: 1
---
# Discordify: automated test expansion + 0.1.0-alpha.2 jar

## TL;DR

> **Quick Summary**: lock the already-green A/A2/B/C behavior with 9 new JUnit tests/source guards, bump the mod from 0.1.0-alpha.1 to 0.1.0-alpha.2 across all 7 coupled lines, push to master through CI, then install the fresh artifact into the real PrismLauncher mods dir. Most verification becomes automatic; only visual screenshot proof stays manual.
> **Deliverables**: 2 commits, 133 green tests, new alpha.2 jar deployed, 4 evidence files, explicit test inventory below.
> **Effort**: ~1 hour of agent work + 2 CI runs.
> **Parallel**: YES — 2 independent test-writing tasks in Wave 1.
> **Critical path**: 1 RED → 3 bump+GREEN → 4 jar deploy → 5 verify.

---

## Context

### Original Request
User: «добавь пока больше автоматических тестов чтобы большая часть была автоматизированой без надобности клинсткой проверки, и пока закинь новую версию jar мода в сборку мою и также распиши тесты какие сделать».

### Interview Summary
- Jar: bump 0.1.0-alpha.1 → 0.1.0-alpha.2, update CI release tag, install into the default PrismLauncher instance. User confirmed the default path; research found the real mods dir is `.../1.21.11 Base/minecraft/mods/` — the path in the parent plan was off by one directory.
- Tests: JUnit + source guards only; no client automation, no new dependencies; screenshots remain final manual proof.
- Baseline: master `7fa69f5`, CI `46138474027` green, 124 tests. Parent plan Todo 5/F1-F4 stay open — JVM tests do NOT close them.
- Research: A and B are mostly covered already; gaps are conditional queueHide, WARN literals, absence of unfurl path, ChatLineMixin/neighbor wiring, neighborBelow math, and version consistency.

### Seraph Review — gaps closed
- R1 (supersede): newer user intent bumps the version, overriding parent plan lines 20, 90, 114. Recorded here explicitly; F1 must judge against the new version.
- R2 (release): master push with the new tag creates a NEW GitHub Release `v0.1.0-alpha.2-mc1.21.11` via softprops action. Intended, not an accident; no manual release command.
- R3 (path): real mods dir includes `/minecraft/`. An ACTIVE alpha.1 jar with sha256 `f424f890...` is there — rename it with `.disabled.<timestamp>`, never delete. The `.duplicate` file (`8e34c9fe...`) is not loadable and stays untouched.
- R4 (version sites): `build.gradle:7`, `fabric.mod.json:4`, `.github/workflows/build.yml:32-34`, `README.md:5,14`. `gradle.properties` has no mod version. `ReleaseConfigTest` derives the version dynamically — keep its existing assertions, only ADD new tests.
- R5 (no logger dependency): SLF4J with no test appender; assert the four WARN literals textually via source guard. Never print `KLIPY_KEY` (`ResourceDownloader.java:48`).
- R6 (no fake RED): behavior guards lock already-correct code and pass immediately; only the 2 version-sync tests are genuinely RED before the bump.

---

## Work Objectives

### Core Objective
Reduce reliance on manual client QA by locking all automatable A/A2/B/C behavior and version consistency in JUnit, then ship the bumped alpha.2 artifact into the user build.

### Concrete Deliverables
- 9 new `@Test` methods (inventory below), baseline 124 → 133.
- 2 commits: RED version-sync tests, GREEN bump + guards.
- Green CI on master for the alpha.2 push; jar artifact downloaded and installed.
- Evidence under `.omo/evidence/alpha2/`.

### Definition of Done
- [ ] `gh run view <green-id> --json conclusion,headSha` → success, headSha == GREEN commit, 133 tests / 0 failures.
- [ ] `git grep -n 0.1.0-alpha.1 -- .` returns no tracked hits.
- [ ] `sha256sum` of installed alpha.2 jar equals downloaded artifact hash and differs from `f424f890...` / `8e34c9fe...`.
- [ ] Active alpha.1 jar renamed with `.disabled.<timestamp>`; no duplicate enabled mod-ID.
- [ ] `.omo/evidence/alpha2/test-inventory.md` lists all 9 tests with file and assertion.

### Must Have
TDD RED for version-sync tests; CI-only build/test; explicit git identity; fetch+rebase before each push; version strings bumped together; jar renamed not deleted; evidence with verbatim command output.

### Must NOT Have
- No local `./gradlew build`/`test`; no worktree/PR; no `git add -A`, no force-push, no amend.
- No KLIPY key in logs/evidence/assertion messages; no new dependency; no client automation.
- No rewrite of already-green product code unless a new test proves a real bug; no closing Todo 5/F1-F4; no manual release creation.

---

### Test Inventory (the tests to write)

| # | File | Test name | Assertion |
|---|---|---|---|
| 1 | `src/test/java/com/discordify/ReleaseConfigTest.java` | `fabricModVersionMatchesGradleVersion` | constant `EXPECTED_VERSION = 0.1.0-alpha.2`; assert `build.gradle` and `fabric.mod.json` both carry it |
| 2 | same | `readmeDocumentsCurrentVersion` | assert README contains `Current alpha: 0.1.0-alpha.2` and `discordify-0.1.0-alpha.2.jar` |
| 3 | `src/test/java/com/discordify/chat/EmbedManagerAsyncDecodeTest.java` | `queueHideOnlyAfterResolvedBytes` | source guard: `resolved != null` / `resolved.bytes() != null` precedes `queueHide(` |
| 4 | `src/test/java/com/discordify/ChatComponentMixinGuardTest.java` | `hideReplacementPreservesGuiMessageMetadata` | source guard on `src/main/java/com/discordify/mixin/ChatComponentMixin.java`: `ResourceDetector.hideUrl(m.content(), request.originalUrl())` and `new GuiMessage(m.addedTime(), stripped, m.signature(), m.tag())` |
| 5 | `src/test/java/com/discordify/gif/ResourceDownloaderTest.java` | `klipyFailureLogsAreWarnAndRedacted` | source guard: 4 WARN literals, all with `safeUrl(...)`, zero `KLIPY_KEY` on LOGGER lines |
| 6 | `src/test/java/com/discordify/ResourceContractTest.java` | `noHtmlUnfurlPathInMainSources` | walk `src/main/java`: no `PageUnfurl`, `isHtml`, `og:image`, `thumbnailUrl`, `Jsoup` |
| 7 | `src/test/java/com/discordify/chat/EmbedManagerLayoutTest.java` | `backgroundFillY_pullsBottomUpOneRowWhenNeighborBelow` | `backgroundFillY(100,10,0,2,3,true)` == `[70,100]` |
| 8 | same | `chatLineReserveRowsIsWired` | source guard: `src/main/java/com/discordify/mixin/ChatLineMixin.java` uses `reserveEmbedRows` |
| 9 | `src/test/java/com/discordify/chat/ChatCompatibilityTest.java` | `backgroundFillYNeighborArgumentUsesPreviousSlot` | source guard: `backgroundSpanRows(slot - 1)` present |

Arithmetic: 124 baseline + 9 = 133. No test file deleted. No new test file created.

---

## Global Constraints
- Invariants: version string single source `build.gradle`; all 7 sites move together; guards use repo idiom `static boolean guard(String src)` + `Files.readString(...)`; no key printed.
- Guardrails R1-R6 and Must NOT Have above are binding.
- Scope: tests, version bump, jar deployment. Parent Todo 5 real QA remains separate.

## Verification Strategy
> ZERO HUMAN INTERVENTION — agent runs gh/git/grep/sha256sum only.
- Test decision: infrastructure EXISTS (JUnit 5.11.4, `build.gradle:42-43`); TDD (RED for 2 version tests, guards pass immediately); Agent-Executed QA ALWAYS.
- CI-only: `gh run watch` + `gh run view ... --json ... > evidence`; no local Gradle.
- Jar evidence: `gh run download <push-run> -n Artifacts -D /tmp/discordify-alpha2`; `sha256sum` before and after install.

---

## Execution Strategy

Wave 1 (parallel): Task 1 RED version-sync tests; Task 2 eight behavior/guard tests.
Wave 2: Task 3 version bump + push + green CI.
Wave 3: Task 4 jar download + rename old + install.
Wave 4: Task 5 final verification + evidence index.

| Task | Depends On | Blocks | Parallel With |
|---|---|---|---|
| 1 | none | 3 | 2 |
| 2 | none | 3 | 1 |
| 3 | 1, 2 | 4 | none |
| 4 | 3 | 5 | none |
| 5 | 4 | parent Todo 5 (out of scope) | none |

| Wave | Tasks | Recommended agents |
|---|---|---|
| 1 | 1, 2 | mouse-source (tdd-enforcer + git-master) |
| 2 | 3 | mouse-source (git-master) |
| 3 | 4 | mouse-bullet-time (git-master) |
| 4 | 5 | mouse-the-one (quality-gate + review-work) |

---

## Review Focus
Check RED failure predates bump; all 7 version sites changed together; 133 tests green; jar hash matches artifact and differs from both old hashes; old jar renamed not deleted; zero key leakage.
Blockers: local Gradle, version partial bump, dep add, stale jar enabled, force push, `.matrixx/` staged.

---

## TODOs

- [x] 1. RED: version-sync tests (tests 1-2)

  **What to do**: add `fabricModVersionMatchesGradleVersion` and `readmeDocumentsCurrentVersion` to `ReleaseConfigTest`. Use a local constant `EXPECTED_VERSION = "0.1.0-alpha.2"`; assert `build.gradle` and `fabric.mod.json` carry it, and README carries `Current alpha: 0.1.0-alpha.2` plus `discordify-0.1.0-alpha.2.jar`. On current alpha.1 code these assertions FAIL → genuine RED; after Task 3 they pass. Do NOT edit product/version/CI files in this task. Commit, push, capture failing CI JSON to `.omo/evidence/alpha2/ci-red.json`.
  **Must NOT do**: bump version in this task; edit `ReleaseConfigTest` existing assertions; local Gradle; stage `.matrixx/`.
  **Recommended Agent Profile**: mouse-source, skills tdd-enforcer + git-master.
  **Parallelization**: YES — Wave 1 with Task 2. Blocks: 3.
  **Consumes**: `ReleaseConfigTest.java:16-30` (dynamic version idiom); `build.gradle:7`; `fabric.mod.json:4`; `README.md:5,14`.
  **Produces**: Task 3 ← RED proof; Task 5 ← `.omo/evidence/alpha2/ci-red.json`.
  **References**: `src/test/java/com/discordify/ReleaseConfigTest.java:16-30`; `build.gradle:7`; `src/main/resources/fabric.mod.json:4`; `README.md:5,14`.
  **Acceptance criteria**: 2 new @Test methods; RED CI conclusion failure; headSha == RED commit; evidence JSON contains headSha.
  **Agent-Executed QA Scenarios**:
  - Happy (RED proof): gh; commit explicit identity, fetch+rebase, push, watch run, save JSON; assert failure and headSha match; evidence: that JSON.
  - Negative (no accidental bump): grep `version = ` in build.gradle → must still read alpha.1; evidence: command output appended to `.omo/evidence/alpha2/test-inventory.md`.
  **Commit**: YES — `test(version): add failing-first alpha.2 version guards (red)`; files: `ReleaseConfigTest.java` only.

- [x] 2. Add behavior/source-guard tests (tests 3-9)

  **What to do**: add the 7 tests from the inventory (#3-#9) to the named existing test files, using the repo guard idiom. No product code changes. Each guard must pass on current green code and include a mutation-rejection assertion where practical (mirror `ChatCompatibilityTest.java:61-90`). No commit; leave files staged-unstaged for Task 3 to include.
  **Must NOT do**: add dependency, add new test file, rename existing tests, edit product source, local Gradle.
  **Recommended Agent Profile**: mouse-source, skills tdd-enforcer + quality-gate.
  **Parallelization**: YES — Wave 1 with Task 1. Blocks: 3.
  **Consumes**: test inventory above; `ChatCompatibilityTest.java:18-31`; `EmbedManagerLayoutTest.java:165-201`; `EmbedManagerAsyncDecodeTest.java:18-31`; `ResourceContractTest.java:17-18,42-55`; `ResourceDownloader.java:227,267,272,277`; `src/main/java/com/discordify/mixin/ChatComponentMixin.java:140-152`; `src/main/java/com/discordify/mixin/ChatLineMixin.java:21-25`.
  **Produces**: Task 3 ← 7 new tests ready to commit; Task 5 ← test count 133.
  **References**: the exact files/lines in the inventory table.
  **Acceptance criteria**: 7 new @Test methods present; no product file changed; test count locally by grep `grep -rc @Test src/test/java` equals 133 (grep only, no Gradle).
  **Agent-Executed QA Scenarios**:
  - Happy (guards green by construction): grep each guard token in src/main/java and assert present; expected: all present; evidence: command output in `.omo/evidence/alpha2/test-inventory.md`.
  - Negative (mutation rejection): for one guard, mutate a temp copy of the source string and assert the guard helper returns false; expected: rejection; evidence: test method assertion itself.
  **Commit**: NO (included in Task 3).

- [x] 3. GREEN: bump version to 0.1.0-alpha.2 and push

  **What to do**: edit exactly 7 lines in 4 tracked files — `build.gradle:7`, `fabric.mod.json:4`, `.github/workflows/build.yml:32,33,34`, `README.md:5,14` — to alpha.2 / tag v0.1.0-alpha.2-mc1.21.11 / discordify-0.1.0-alpha.2.jar. Stage all 9 new tests plus these 4 files; commit with explicit identity; fetch+rebase; push master; capture green CI JSON and test count. Do NOT edit `ReleaseConfigTest` existing assertions or `gradle.properties`.
  **Must NOT do**: local Gradle; manual `gh release create`; force push; amend; stage `.matrixx/`.
  **Recommended Agent Profile**: mouse-source, skill git-master.
  **Parallelization**: NO — Wave 2, after 1 and 2. Blocks: 4.
  **Consumes**: Task 1 ← RED proof; Task 2 ← 7 new tests; version site list above.
  **Produces**: Task 4 ← green push run ID and artifact; Task 5 ← `.omo/evidence/alpha2/ci-green.json`.
  **References**: `build.gradle:7`; `src/main/resources/fabric.mod.json:4`; `.github/workflows/build.yml:27-35`; `README.md:5,14`; `src/test/java/com/discordify/ReleaseConfigTest.java:18-30`.
  **Acceptance criteria**: CI success, headSha == GREEN commit, 133 tests / 0 failures; `git grep -n 0.1.0-alpha.1 -- .` returns zero tracked hits; new tag created by workflow.
  **Agent-Executed QA Scenarios**:
  - Happy (GREEN CI): gh run watch + view JSON; assert success, headSha, 133 tests; evidence: `.omo/evidence/alpha2/ci-green.json`.
  - Negative (release coupling): `git grep -n 0.1.0-alpha.1 -- .` → zero; `grep -n tag_name: v0.1.0-alpha.2-mc1.21.11 .github/workflows/build.yml` → one; evidence: both outputs in `.omo/evidence/alpha2/test-inventory.md`.
  **Commit**: YES — `chore: bump version to 0.1.0-alpha.2 and lock behavior with tests`; files: the 4 version files + all test files from Tasks 1-2.

- [x] 4. Deploy alpha.2 jar into PrismLauncher

  **What to do**: download `Artifacts` from the GREEN push run with `gh run download <id> -n Artifacts -D /tmp/discordify-alpha2`; `sha256sum` the jar; in `/home/shadowcvrsxd/.local/share/PrismLauncher/instances/1.21.11 Base/minecraft/mods/` rename the ACTIVE `discordify-0.1.0-alpha.1.jar` to `discordify-0.1.0-alpha.1.jar.disabled.<timestamp>`; copy `discordify-0.1.0-alpha.2.jar` there; verify installed hash equals downloaded hash; leave `.duplicate` and existing `.disabled.20261126-120920` untouched. Write `.omo/evidence/alpha2/jar-deploy.txt`.
  **Must NOT do**: delete any jar; rename `.duplicate`; copy alpha.1; create release manually; local Gradle.
  **Recommended Agent Profile**: mouse-bullet-time, skill git-master.
  **Parallelization**: NO — Wave 3, after 3. Blocks: 5.
  **Consumes**: Task 3 ← green push run ID; artifact name `Artifacts`; known old hashes `f424f890...` and `8e34c9fe...`.
  **Produces**: Task 5 ← `.omo/evidence/alpha2/jar-deploy.txt` and installed jar path.
  **References**: `.github/workflows/build.yml:23-26` (artifact); parent plan Todo 5 line 75 (hash constraint).
  **Acceptance criteria**: installed jar hash == downloaded hash; both != old hashes; `test ! -e <mods-dir>/discordify-0.1.0-alpha.1.jar` exit 0; no jar deleted.
  **Agent-Executed QA Scenarios**:
  - Happy (deploy): gh run download + sha256sum + mv + cp + sha256sum; assert hashes equal and new differs from old; evidence: that txt file.
  - Negative (duplicate mod-ID): `ls <mods-dir>/discordify-*.jar` → exactly one enabled .jar; expected: alpha.2 only; evidence: output in jar-deploy.txt.
  **Commit**: NO.

- [x] 5. Final verification and test inventory evidence

  **What to do**: verify RED/GREEN run IDs and headSha, 133 tests, 7 version sites, zero tracked alpha.1, jar hashes, tree state; write the full 9-test inventory to `.omo/evidence/alpha2/test-inventory.md`; record that parent Todo 5/F1-F4 remain open for manual visual QA.
  **Must NOT do**: close Todo 5; run client; edit product code; commit.
  **Recommended Agent Profile**: mouse-the-one, skills quality-gate + review-work.
  **Parallelization**: NO — Wave 4 final. Blocks: parent Todo 5 (handoff only).
  **Consumes**: Task 1 RED evidence; Task 3 GREEN evidence; Task 4 jar-deploy evidence.
  **Produces**: parent Todo 5 ← automated baseline + evidence index; no product handoff.
  **References**: `.omo/plans/discordify-chat-visibility-fixes.md:72-85`; this plan DoD.
  **Acceptance criteria**: all DoD boxes ticked; inventory file contains all 9 names; `git status --porcelain` shows only `?? .matrixx/`.
  **Agent-Executed QA Scenarios**:
  - Happy (guards): grep counts + gh JSON + sha256sum comparisons; expected all pass; evidence: inventory file.
  - Negative (stale state): assert RED run ID != GREEN run ID and RED conclusion failure; evidence: both JSON files.
  **Commit**: NO.

---

## Commit Strategy

| Task | Message | Files | Verification |
|---|---|---|---|
| 1 | `test(version): add failing-first version sync guards (red)` | ReleaseConfigTest.java | CI red |
| 3 | `chore: bump version to 0.1.0-alpha.2 and lock behavior with tests` | build.gradle, fabric.mod.json, build.yml, README.md + all test files | CI green, 133 tests |

Identity: `GIT_AUTHOR_NAME=ShadowCvrsxd GIT_AUTHOR_EMAIL=163206213+ShadowCvrsxd@users.noreply.github.com GIT_COMMITTER_NAME=ShadowCvrsxd GIT_COMMITTER_EMAIL=163206213+ShadowCvrsxd@users.noreply.github.com`. Fetch+rebase before each push; no force-push/amend.

## Success Criteria
- 133 tests green on master; alpha.2 jar installed with matching sha256; old jar disabled not deleted; all 9 tests named in evidence; parent Todo 5 still open for visual QA.

<!-- plan-persister: {"id":"discordify-auto-tests-alpha2","updatedAt":"2026-11-28T13:33:43.998Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":5,"todoCompleted":5,"gitHead":{"sha":"3c8b141981439282629d51cd57a2992fe32b87a0","detached":false,"branch":"master"}} -->
