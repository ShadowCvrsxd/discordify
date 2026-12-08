---
status: completed
revision: 1
---
# Discordify Todo 4 — fix-forward: generic PAGE stays text-only, klipy failures observable

## TL;DR

> **Quick Summary**: continuation of the only project plan .omo/plans/discordify-chat-visibility-fixes.md, Todo 4 only: block generic extension-less PAGE downloads, delete the HTML/oEmbed unfurl path, raise four klipy failure logs to WARN — via RED→GREEN TDD and CI-only verification.
> **Deliverables**: 2 commits (RED tests, GREEN fix), 4 evidence files, green CI at the GREEN headSha.
> **Effort**: ~45 min agent work + CI queue.
> **Parallel**: YES — 2 tasks in Wave 1, then GREEN, then final verification.
> **Critical path**: 1 RED → 3 GREEN → 4 verify (2 runs parallel with 1).

---

## Context

### Original Request
User: «ку, чекни проект и что там делалось последнее а то я 3 дня его не трогал». After the state review, chose «План Todo 4 (рекомендую)» — plan only the fix-forward todo.

### Interview Summary
- Repo: master == origin/master == e732608 (2026-11-24), clean before this session; last CI 45400205182 success, 129 tests.
- Parent plan: Todo 1-3 [x]; Todo 4 [~] (added 2026-11-26 after real-client QA failures); Todo 5 [~] blocked on user evidence; F1-F4 [~] blocked behind Todo 5.
- Verified Todo 4 is NOT applied: PageUnfurl.java / PageUnfurlTest.java present; ResourceDownloader.java:3 imports PageUnfurl; unfurl branch :254-281; four DEBUG logs; no predicate; no fix(gif) commit.
- .omo/boulder.json marks the work completed (2026-11-28T05:59:46Z) — stale against the plan; the plan is source of truth.
- Probe (parent plan line 63, .omo/evidence/task-4-log-diagnosis.txt): klipy items API 200 with data.data empty, share page 403 Cloudflare / 404 Googlebot, live control hello-hi-662 200 with media. Key and endpoint unchanged.
- .matrixx/ is untracked (.gitignore covers .omo/ but not .matrixx/) — local-only artifacts, never stage.

### Seraph Review — gaps closed before writing
- R1: failing-first needs a RED commit plus a GREEN commit (repo precedent bb9926a red → 19320b6 green). Parent plan line 20 already allows fix-forward as a new commit, so 2 commits is consistent, not a scope change.
- R2: .github/workflows/build.yml:27-35 republishes discordify-0.1.0-alpha.1.jar to tag v0.1.0-alpha.1-mc1.21.11 on every successful master push. Ruling: no NEW tag/version/release creation; asset overwrite is an expected side effect, not a violation.
- R3: isHtml is not unused — ResourceDownloader.java:501-505 is called at :254 and asserted at ResourceDownloaderTest.java:109-110. Delete the method and strip exactly those 2 assertions, keeping sniffsMediaKindFromMagicBytes so test math holds.
- R4: predicate name shouldResolve (parent plan line 65 / F2 line 95) wins over shouldUnfurl (line 9). Second test named shouldResolve_rejectsPageWithBlankMediaUrl.
- R5: git status --porcelain will show ?? .matrixx/ — never stage it; no git add -A.
- R6: reject() at ResourceDownloader.java:218 stays DEBUG (security reject, not user-facing failure).
- R7: generic PAGE skip is deliberately silent — no WARN for the expected text-only fallback.
- R8: direct mode, no worktree, no PR — explicit standing requirement of the parent plan; recorded as a deliberate deviation from the default worktree-first pattern.

---

## Work Objectives

### Core Objective
Make generic extension-less pages remain plain text (no HTML fetch, no og:image/oEmbed, no cache growth) while klipy share failures become observable in the client log, without changing the KLIPY key, endpoints, host policy, or version.

### Concrete Deliverables
- .omo/evidence/ci-tier1-todo4-red.json — failing CI at RED headSha.
- .omo/evidence/ci-tier1-todo4.json — green CI at GREEN headSha, test count recorded.
- .omo/evidence/task-4-klipy-api-probe.txt — redacted verbatim curl probe plus zero-key-leak check.
- .omo/evidence/task-4-fix-forward.txt — final evidence index and guard output.
- 2 commits: RED test commit, GREEN fix commit.

### Definition of Done
- [ ] gh run view <green-run> --json conclusion,headSha → success; headSha == GREEN commit.
- [ ] CI Test summary: 0 failures/errors; testsuite tests=N recorded (expect 124).
- [ ] grep over `src/main/java/com/discordify/gif/ResourceDownloader.java` finds no PageUnfurl, isHtml, or Discordify DEBUG logger calls, except the intentional reject() DEBUG at :217 (R6); no unfurl files exist. Pre-existing DEBUG calls in ChatComponentMixin/EmbedManager are out of scope.
- [ ] KLIPY key string appears 0 times in all .omo/evidence/task-4-* files.
- [ ] git status --porcelain shows only ?? .matrixx/ (no unstaged product changes).

### Must Have
TDD RED before GREEN; both run IDs captured; explicit git identity; fetch+rebase before each push; source guards; key redaction.

### Must NOT Have
- No KLIPY key, endpoint, host policy, ResourceDetector, ResourceKind, share-page fallback, version, README, mixins, loader changes.
- No Todo 5 / F1-F4 work: no jar copy, no PrismLauncher QA, no screenshots, no release creation.
- No local ./gradlew build or ./gradlew test; CI only.
- No git add -A, no force-push, no amend, no .matrixx/ staging.

---

## Global Constraints

- Invariants: safeUrl() on every logged URL; key never in logs or evidence; only explicit files staged; no new dependency; delete over abstraction.
- Guardrails R1-R8 above are binding.
- Scope: Todo 4 only. Handoff to Todo 5 (real QA) and F1-F4 is recorded but not performed.

## Verification Strategy

> ZERO HUMAN INTERVENTION — every criterion executed by the agent via gh, curl, grep, git.
- Test decision: infrastructure EXISTS (JUnit Jupiter 5.11.4, build.gradle:42-43); automated tests TDD failing-first; Agent-Executed QA ALWAYS.
- Run discovery: gh run list --branch master --limit 1 --json databaseId --jq «.[0].databaseId».
- CI gate: gh run watch <id> then gh run view <id> --json status,conclusion,headSha,jobs > <evidence>; require conclusion success and headSha match.
- No local Gradle execution at any point.
- Agent-Executed QA Scenarios (happy + negative, exact commands, evidence paths) are mandatory in every task below.

---

## Execution Strategy

Wave 1 (parallel): Task 1 RED JUnit tests + RED commit/push/CI evidence; Task 2 read-only klipy probe + key-leak + removal map.
Wave 2 (after 1 and 2): Task 3 GREEN implementation + GREEN commit/push/CI evidence.
Wave 3 (final): Task 4 static guards, evidence verification, boulder reconciliation.

| Task | Depends On | Blocks | Parallel With |
|---|---|---|---|
| 1 | none | 3 | 2 |
| 2 | none | 3 | 1 |
| 3 | 1, 2 | 4 | none |
| 4 | 3 | Todo 5 (out of scope) | none (final) |

Small-fix note: 4 tasks / 2 parallel in Wave 1. Splitting further would create artificial guard files and inflate the test count — rejected by the ponytail guardrail.

| Wave | Tasks | Recommended agents |
|---|---|---|
| 1 | 1, 2 | mouse-source (tdd-enforcer + git-master) for 1; mouse-the-one (quality-gate) for 2 |
| 2 | 3 | mouse-source (tdd-enforcer + git-master) |
| 3 | 4 | mouse-the-one (quality-gate + review-work) |

---

## Review Focus
Check: RED evidence predates GREEN; GREEN headSha matches CI; 0 failures; key absent from logs/evidence; only allowed files changed.
Blockers: key leak, local build/test, version bump, unfurl replacement, extra commits, staged .matrixx/.
Evidence required per task: the named files above with verbatim command output.

---

## TODOs

- [x] 1. RED: failing-first JUnit tests for generic-PAGE rejection

  **What to do**: add exactly 2 @Test methods to src/test/java/com/discordify/gif/ResourceDownloaderTest.java: shouldResolve_rejectsGenericPageAllowsKlipyAndMedia (PAGE generic → false; PAGE klipy https://klipy.com/gifs/hello-hi-662 → true; GIF → true; IMAGE → true) and shouldResolve_rejectsPageWithBlankMediaUrl (PAGE with null and empty mediaUrl → false). Both call the not-yet-existing package-private ResourceDownloader.shouldResolve(ResourceMatch) → RED. No product code changed. Commit, push, watch CI, save evidence.

  **Must NOT do**: implement shouldResolve; touch product sources; run local Gradle; stage .matrixx/.

  **Recommended Agent Profile**: mouse-source, skills tdd-enforcer (RED first) and git-master (explicit identity, fetch+rebase).

  **Parallelization**: YES — Wave 1 with Task 2. Blocks: 3.
  **Consumes**: ResourceMatch.java:3-4 (public record ctor); ResourceDetector.java:238,275 (klipy PAGE has mediaUrl==originalUrl, klipySlug null-safe); ResourceDownloaderTest.java:22-32 (fixtures); parent plan line 65 (predicate contract).
  **Produces**: Task 3 ← RED commit plus failing CI run ID; Task 4 ← .omo/evidence/ci-tier1-todo4-red.json.
  **References**: src/test/java/com/discordify/gif/ResourceDownloaderTest.java:206-239 (pure-static test style and klipy fixtures); src/test/java/com/discordify/chat/ResourceDetectorTest.java:163-177 (klipySlug null-safe); src/main/java/com/discordify/chat/ResourceMatch.java:3.
  **Acceptance criteria**: 2 new test methods present; RED CI conclusion failure; evidence file contains RED commit headSha; git status --porcelain clean except ?? .matrixx/.

  **Agent-Executed QA Scenarios**:
  - Happy (RED proof): tool gh; steps: stage the explicit test file → commit with explicit identity → git fetch origin master then git rebase origin/master → push → gh run watch <red-id> → gh run view <red-id> --json status,conclusion,headSha,jobs > .omo/evidence/ci-tier1-todo4-red.json; assert conclusion failure and headSha == RED commit; expected: failure caused by missing shouldResolve; evidence: that JSON.
  - Negative (no silent pass): tool grep; steps: grep -c shouldResolve src/main/java/com/discordify/gif/ResourceDownloader.java; assert 0; expected: RED came from missing implementation, not a typo; evidence: command output appended to .omo/evidence/task-4-fix-forward.txt.

  **Commit**: YES — test(gif): add failing-first generic-page rejection tests (red); files: src/test/java/com/discordify/gif/ResourceDownloaderTest.java only.

- [x] 2. Evidence: read-only klipy probe, key-leak check, removal map

  **What to do**: re-run the redacted probe against the dead slug, save verbatim output to .omo/evidence/task-4-klipy-api-probe.txt; verify the key appears 0 times; write the exact removal map (lines and test-count math) to .omo/evidence/task-4-fix-forward.txt. No code, no commit.

  **Must NOT do**: print or persist the KLIPY key; change the API URL/endpoint; edit product code.

  **Recommended Agent Profile**: mouse-the-one, skill quality-gate (evidence discipline).
  **Parallelization**: YES — Wave 1 with Task 1. Blocks: 3.
  **Consumes**: parent plan line 63 (probe facts); .omo/evidence/task-4-log-diagnosis.txt (two QA failures); local KLIPY key from project config (redacted before any write).
  **Produces**: Task 3 ← confirmed empty data.data plus removal map; Task 4 ← .omo/evidence/task-4-klipy-api-probe.txt.
  **References**: .omo/evidence/task-4-log-diagnosis.txt:1-40; src/main/java/com/discordify/gif/ResourceDownloader.java:286 (API URL construction) and :97 (safeUrl redaction).
  **Acceptance criteria**: probe file exists with HTTP status and JSON body with empty data.data; grep -c on the redacted key over it returns 0; removal map lists PageUnfurl.java, PageUnfurlTest.java (7 tests), isHtml plus 2 assertions, and the 4 DEBUG lines.

  **Agent-Executed QA Scenarios**:
  - Happy (probe): tool curl; steps: curl -s -w «HTTP %{http_code}» against https://api.klipy.com/api/v1/<key-from-local-config>/gifs/items?slugs=prygajushhie-smaliki-jumping-emoticons (key injected from local config at runtime, never printed or written) → append verbatim output to the evidence file; assert HTTP 200, empty data.data, no media URL fields; evidence: that file.
  - Negative (key leak): tool grep; steps: grep -c «<redacted-key>» .omo/evidence/task-4-klipy-api-probe.txt; assert output 0; expected: no secret in evidence; evidence: command output in .omo/evidence/task-4-fix-forward.txt.

  **Commit**: NO.

- [x] 3. GREEN: block generic PAGE, delete unfurl, raise klipy failures to WARN

  **What to do**: (a) in ResourceDownloader.resolve() at :222-233, before resolveCandidate(), add if (!shouldResolve(match)) return null; (b) add package-private pure static boolean shouldResolve(ResourceMatch match) returning match.kind() != ResourceKind.PAGE || ResourceDetector.klipySlug(match.mediaUrl()) != null; (c) delete the HTML/oEmbed branch :254-281, keeping the kind != null path and a terminal return null; (d) delete PageUnfurl.java, PageUnfurlTest.java, the import at :3, and isHtml at :501-505 plus its 2 assertions at ResourceDownloaderTest.java:109-110 (keep sniffsMediaKindFromMagicBytes); (e) change LOGGER.debug to LOGGER.warn at :227,290,295,300, keeping exact messages and safeUrl(...) args only. Leave reject() :218 DEBUG and validateResponse(..., PAGE) plus its test untouched. Commit, rebase, push, CI green evidence.

  **Must NOT do**: touch KLIPY key/endpoint/host policy/ResourceDetector/ResourceKind/share fallback/version/README/mixins; add a replacement scraper; run local Gradle; amend the RED commit.

  **Recommended Agent Profile**: mouse-source, skills tdd-enforcer (GREEN after RED) and git-master.
  **Parallelization**: NO — Wave 2, after 1 and 2. Blocks: 4.
  **Consumes**: Task 1 ← RED tests (contract of shouldResolve); Task 2 ← removal map and probe; ResourceDownloader.java:222-233,254-281,284-303,501-505; ResourceDownloaderTest.java:101-111.
  **Produces**: Task 4 ← GREEN commit plus .omo/evidence/ci-tier1-todo4.json.
  **References**: src/main/java/com/discordify/gif/ResourceDownloader.java:3,222-233,254-281,284-303,501-505; src/test/java/com/discordify/gif/ResourceDownloaderTest.java:101-111,206-239; src/main/java/com/discordify/chat/ResourceDetector.java:238,275; build.gradle:42-43.
  **Acceptance criteria**: 2 RED tests pass; CI conclusion success, headSha == GREEN commit; test count recorded (expect 124 = 129 - 7 PageUnfurl + 2 new); no PageUnfurl/isHtml references remain; 4 WARN lines exact: Discordify: failed to embed resource {}, Discordify: klipy items API status {} for {}, Discordify: no klipy media URL for {}, Discordify: failed to resolve klipy share {}: {}; all URL args via safeUrl(...), never apiUrl or KLIPY_KEY.

  **Agent-Executed QA Scenarios**:
  - Happy (GREEN CI): tool gh; steps: stage only src/main/java/com/discordify/gif/ResourceDownloader.java, src/test/java/com/discordify/gif/ResourceDownloaderTest.java, src/main/java/com/discordify/chat/PageUnfurl.java, src/test/java/com/discordify/chat/PageUnfurlTest.java → commit → git fetch origin master then git rebase origin/master → push → gh run watch <id> → gh run view <id> --json status,conclusion,headSha,jobs > .omo/evidence/ci-tier1-todo4.json; assert success, headSha match, Test summary 0 failures/errors, testsuite count recorded; evidence: that JSON.
  - Negative (dead slug observability): tool grep; steps: grep -n «no klipy media URL» src/main/java/com/discordify/gif/ResourceDownloader.java and grep of KLIPY_KEY lines also containing LOGGER or warn; assert first finds a LOGGER.warn and second returns 0; expected: WARN present, key absent from log statements; evidence: command output in .omo/evidence/task-4-fix-forward.txt.

  **Commit**: YES — fix(gif): keep generic pages text-only and log klipy failures; files: exactly the 4 paths above.

- [x] 4. Final verification: guards, evidence, scope, handoff

  **What to do**: verify RED evidence predates GREEN, both headSha values, test count, zero key leakage, no unfurl/isHtml residue, no product diff outside the 4 paths, clean tree except ?? .matrixx/; record the handoff to Todo 5 / F1-F4. No product commit.

  **Must NOT do**: run local Gradle; start PrismLauncher QA; create a release; stage .matrixx/.

  **Recommended Agent Profile**: mouse-the-one, skills quality-gate and review-work.
  **Parallelization**: NO — Wave 3 final. Blocks: Todo 5 / F1-F4 (out of scope, handoff only).
  **Consumes**: Task 1 ← .omo/evidence/ci-tier1-todo4-red.json; Task 2 ← probe plus key-leak evidence; Task 3 ← .omo/evidence/ci-tier1-todo4.json and GREEN commit.
  **Produces**: Todo 5 ← verified green baseline plus evidence index in .omo/evidence/task-4-fix-forward.txt (downstream handoff; no work performed here).
  **References**: .omo/plans/discordify-chat-visibility-fixes.md:61-85 (Todo 4 / Todo 5 contract); .omo/boulder.json (stale completed state); .github/workflows/build.yml:27-35 (release side effect).
  **Acceptance criteria**: every Definition of Done checkbox ticked; evidence index written; git status --porcelain shows only ?? .matrixx/; scope diff limited to the 4 paths.

  **Agent-Executed QA Scenarios**:
  - Happy (guards): tool grep/git; steps: grep -E over src/ for PageUnfurl|isHtml|LOGGER.debug("Discordify; allow exactly one hit, the reject() DEBUG at ResourceDownloader.java:218 (R6); git diff --name-only e732608..HEAD; git status --porcelain; assert zero other residue, diff subset of 4 paths, status only ?? .matrixx/; evidence: output appended to .omo/evidence/task-4-fix-forward.txt.
  - Negative (stale-state check): tool gh; steps: compare RED and GREEN run IDs and headSha values from both JSON files; assert distinct IDs, RED failure before GREEN success; expected: no reused run ID; evidence: both JSON files.

  **Commit**: NO.

---

## Commit Strategy

| Task | Message | Files | Verification |
|---|---|---|---|
| 1 | test(gif): add failing-first generic-page rejection tests (red) | ResourceDownloaderTest.java | CI RED run |
| 3 | fix(gif): keep generic pages text-only and log klipy failures | ResourceDownloader.java, ResourceDownloaderTest.java, PageUnfurl.java (deleted), PageUnfurlTest.java (deleted) | CI GREEN run |

Identity for both: GIT_AUTHOR_NAME=ShadowCvrsxd GIT_AUTHOR_EMAIL=163206213+ShadowCvrsxd@users.noreply.github.com GIT_COMMITTER_NAME=ShadowCvrsxd GIT_COMMITTER_EMAIL=163206213+ShadowCvrsxd@users.noreply.github.com. Fetch+rebase before each push; no force-push; no amend.

## Success Criteria

- gh run view <green-id> --json conclusion → success; headSha == GREEN commit; 0 test failures; count recorded (~124).
- Generic modrinth PAGE stays text-only with no og:image fetch (verified in Todo 5, not here).
- Four klipy WARN lines present with redacted URLs; key absent everywhere in evidence.
- Ready handoff to Todo 5 + F1-F4; no release created (asset overwrite expected).

<!-- plan-persister: {"id":"discordify-todo4-fix-forward","updatedAt":"2026-11-28T11:50:14.625Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":4,"todoCompleted":4,"gitHead":{"sha":"7fa69f5c78e73286514fbf274fc8b629408a290c","detached":false,"branch":"master"}} -->
