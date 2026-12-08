---
status: pending
revision: 1
---
# Discordify post-alpha.2 QA fixes

## TL;DR

> **Quick Summary**: Fix three defects from real-client QA of v0.1.0-alpha.2: direct GIF URLs vanish before anything renders, the upper of two HUD GIFs covers chat text, and sending a GIF URL freezes the whole client ~300 ms.
>
> **Deliverables**:
> - Deferred hide: media URL survives until its own embed actually decodes; failure keeps the URL.
> - Two-GIF geometry regression: upper GIF fits its background strip with a one-row gap to text.
> - Freeze spike: measured, evidence-backed ruling (fix in-plan if root cause is in our code; otherwise explicit deferral).
> - CI-green RED then GREEN commits, evidence at .omo/evidence/qa-fixes/.
>
> **Estimated Effort**: Medium (~2-4 h including spike)
> **Parallel Execution**: YES - 3 waves
> **Critical Path**: Task 1/2/3 -> Task 4 -> Task 5 -> Task 6

---

## Context

### Original Request

User QA report after installing alpha.2: "юрл исчез после превью. но грузило саму гифку долго после скачки отображает моментально но с фризом перед тем как гифка рендериться именно при отправке"; A2 and B pass; C: "гифки уменьшаються чтобы обе отобразились но проблема в том что верхняя гифка перекрывает текст"; "любые сслыки с .gif пропадают из чата что хуйня. пусть пропадают только если отображают гифку по итогу". Freeze answer: "весь клиент на примерно 300мс".

### Interview Summary

- QA verdicts: A (klipy hello-hi-662) PASS with freeze; A2 (dead slug) PASS; B (modrinth) PASS; C (two GIFs) FAIL.
- Log read by agent: latest.log:135 loads discordify 0.1.0-alpha.2; only expected WARN at :1981 and :1994; zero MixinApplyException/InvalidInjectionException/Discordify errors; .mixin.out/class/net/minecraft/class_338.class contains shiftBackground and chatheads$fixTextOverflow.
- Technical decision: deferral is a NEW path, not klipy queueHide reuse (Seraph verified false assumption at construction sites).
- Approach-pick defaults applied (no user answer needed):
  - D1 failure policy: keep URL visible on failed/undecodable media. Rationale: user said hide only what actually renders; no retry exists.
  - D2 media scope: defer all non-PAGE media (GIF and IMAGE). Rationale: ResourceDetector.stripRanges:57 strips both through one branch; one consistent rule avoids divergent behavior; klipy PAGE untouched.
  - D3 multi-link: hide per URL only after that URL decodes. Rationale: user rule is per rendered GIF; shouldReplaceHideMatch must key on the specific URL, not total message count.
  - D4 render vs bytes: hide only after GifPlayer exists (decode success), not merely bytes. Rationale: "по итогу" means rendered; still satisfies existing queueHideOnlyAfterResolvedBytes ordering.
  - D5 freeze: bounded measurement spike, no guessed root cause. Rationale: static code proves no client-thread network/decode; timing is unmeasured.
  - D6 tests: TDD (JUnit 5 already present, 133 tests, prior plan convention).
  - D7 no version bump, no release creation, no docs rewrite. Rationale: not requested; version already 0.1.0-alpha.2.
- Ledger pointer: progress tracked at .matrixx/evidence/discordify-qa-fixes/progress.md via plan_*/task_* tools only; never shell-redirect writes.

### Research Findings

- ResourceDetector.java:265 makes direct .gif a ResourceKind.GIF; stripRanges:54-74 skips only PAGE, so ChatComponentMixin.java:65,83 strips it synchronously before any download.
- EmbedManager.java:124-127 queues hide only for PAGE with klipy slug; that path does not cover GIF.
- EmbedManager.java:176-184 backgroundFillY pulls the upper strip bottom up one row when neighborBelow (mixin:118), but embedTopY:223-225 and gifH at :448 do not mirror it. Math for slots 0/1, reserve 3, chatBottom 400, lineHeight 10: GIF1 rect [330,360], strip1 [320,350] - the strip covers the sender row while the GIF keeps its top row.
- Freeze candidates (unmeasured): GifDecoder.java:38 eager decode + DhyanGifDecoder.java:351-376 four full-frame allocations per frame (up to ~480 MB transient) => GC pause; GifPlayer.java:41-45,81-90 first texture upload on client thread. No synchronous network/decode on client thread (ResourceDownloader.java:82-94, decodeAsync at :89 on decoderPool).
- Existing test anchors: EmbedManagerLayoutTest.java:71-91, :163, ResourceDetectorTest.java:229-294, EmbedManagerAsyncDecodeTest.java:35-47, ChatComponentMixinGuardTest.java:16-35, MixedMediaRegressionTest.java:12. CI command: ./gradlew build (.github/workflows/build.yml:19).

### Seraph Review

Gaps addressed: deferred hide recorded as new path; all non-PAGE media included; per-link hide semantics defined; render-success (not bytes-only) chosen; freeze marked as measured spike; geometry needs pure helper; klipy WARN/safeUrl redaction and key secrecy locked; mixed GIF+PAGE two-pass regression pinned by MixedMediaRegressionTest:12.

---

## Work Objectives

### Core Objective

Hide a media URL only when that media actually renders, keep chat text readable when two GIFs stack, and produce evidence-backed ruling on the 300 ms send stall.

### Concrete Deliverables

- New pure helper EmbedManager.gifDrawRows(reserve, neighborBelow) with JUnit coverage.
- Deferred hide path: ChatComponentMixin keeps full matches but filters non-PAGE from immediate ranges; Embed queues hide from decode-success completion with originalUrl.
- RED and GREEN commits with CI evidence; Todo5/F1-F4 of parent plan closed or explicitly left blocked with reason.

### Definition of Done

- RED CI run fails on exactly the new tests; GREEN CI run: ./gradlew build success, 0 failures, test count >= 136.
- Grep for KLIPY_KEY literal in plan/evidence/commit messages returns zero hits.
- User visual QA of C repeated after GREEN jar is installed; outcome recorded in .omo/evidence/qa-fixes/task-6-verification.txt.

### Must Have

- Klipy PAGE behavior and WARN literals unchanged (ResourceDownloader.java:227,267,272,277).
- safeUrl redaction unchanged (ResourceDownloader.java:96-100).
- Failed, cached, and multi-link media all obey per-URL hide rule.

### Must NOT Have (Guardrails)

- No version bump, release creation, worktree, PR, or manual release tagging.
- No new dependency, config option, media-lifecycle abstraction, or drive-by cleanup in prepare()/draw().
- No key material in logs, evidence, plan text, or commit messages.
- No human-action acceptance criteria for code gates; user QA is an input, not a gate.

---

## Global Constraints

### Invariants

- Direct mode: commits on current branch; no git add -A; explicit git identity ShadowCvrsxd; fetch+rebase before push; no force-push.
- CI-only build/test: agent never runs local Gradle; evidence is GitHub Actions run IDs and JSON/API output.
- All hide decisions keyed on originalUrl; mediaUrl may differ (tenor/giphy/klipy).
- Text row shift stays driven by cumulativeShift; only GIF rectangle height is adjusted for neighborBelow.

### Guardrails

- Preserve ponytail: comments that encode ceilings; do not refactor beyond the three fixes.
- Do not change ResourceDetector.stripRanges itself (would break 9 existing tests).

### Scope Boundaries

- IN: deferred media hide, two-GIF strip/rect consistency, bounded freeze spike with conditional in-plan fix.
- OUT: version bump, docs, screenshots collection, new dependencies, SSRF/cache hardening, klipy WARN changes.

---

## Verification Strategy (MANDATORY)

Zero human intervention for code gates. Every acceptance criterion below runs via CI or agent-executed grep/read. Visual HUD result is user-reported input recorded as evidence; no code gate depends on it.

### Test Decision

- Infrastructure exists: YES (JUnit 5.11.4, 133 tests, CI at build.yml:19)
- Automated tests: TDD (RED then GREEN)
- Framework: JUnit 5 + Gradle
- Agent-Executed QA: ALWAYS (CI status, source guards, log greps, geometry assertions)

### RED/GREEN

1. RED commit: add failing tests only; CI must fail on them.
2. GREEN commit: minimum production changes; CI ./gradlew build green, 0 failures.
3. REFACTOR only while green; no new abstractions.

### Evidence paths

- .omo/evidence/qa-fixes/ci-red.json, ci-green.json, freeze-spike.txt, task-6-verification.txt.

---

## Execution Strategy

### Parallel Execution Waves

Wave 1: Task 1 (RED deferral tests), Task 2 (RED geometry test), Task 3 (freeze spike, read-only instrumentation spec + optional measured fix).
Wave 2: Task 4 (GREEN deferral).
Wave 3: Task 5 (GREEN geometry).
Wave 4: Task 6 (verify + handoff).

### Dependency Matrix

| Task | Depends On | Blocks | Parallel With |
| 1 | none | 4 | 2, 3 |
| 2 | none | 5 | 1, 3 |
| 3 | none | 6 | 1, 2 |
| 4 | 1 | 5, 6 | none (shares EmbedManager.java with 5) |
| 5 | 2, 4 | 6 | none |
| 6 | 3, 4, 5 | none | none |

### Agent Dispatch Summary

Wave 1: subagent(agent=mouse-source, skills=[git-master,tdd-enforcer]) for 1/2; subagent(agent=mouse-rabbit-hole) for 3.
Wave 2/3: subagent(agent=mouse-source, skills=[git-master,tdd-enforcer]).
Wave 4: subagent(agent=mouse-the-one).

---

## Review Focus

- Every hide emitted only after decode success; zero hides on failure path.
- Klipy PAGE branch string and WARN literals byte-for-byte unchanged.
- gifDrawRows returns >=1 and strips still cover the sender row.
- No synchronous network/decode/refreshTrimmedMessages added to addMessage or onMessage.
- Evidence contains no key material; CI green; no version changes.

---

## TODOs

- [x] 1. RED: deferred media hide tests

  **What to do**: Add failing tests to EmbedManagerAsyncDecodeTest.java (queueHideForGifOnlyAfterDecodeSuccess, gifFailureLeavesUrlVisible) and ChatComponentMixinGuardTest.java (gifUrlSurvivesInitialStrip). Assert non-PAGE URLs are absent from immediate ranges but present in pendingMatches, and no queueHide call on exception path.
  **Must NOT do**: Touch production sources; change klipy assertions; print key.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer (test-first on existing JUnit suite).
  **Parallelization**: YES, Wave 1 with Tasks 2 and 3. Blocks 4. Blocked by none.
  **References**: EmbedManagerAsyncDecodeTest.java:35-47; ChatComponentMixinGuardTest.java:16-35; ResourceDetectorTest.java:229-294; EmbedManager.java:124-127; ChatComponentMixin.java:65,78.
  **Consumes**: EmbedManager.onMessage:103-140 (current hide contract); ChatComponentMixin.stripResources:61-84 (current strip contract).
  **Produces**: Task 4 <- failing tests that pin deferred hide semantics.
  **Acceptance Criteria**: ./gradlew build in CI fails with exactly these new test names; zero pre-existing test failures; RED run ID recorded.
  **Agent-Executed QA Scenarios**:
  - Happy: direct GIF URL in Component -> immediate ranges empty for that URL, pendingMatches contains it, decode completion emits one queueHide with originalUrl.
  - Negative: download returns null/throws -> pendingMatches retains URL, queueHide count 0; klipy PAGE test still emits exactly one hide on success.
  **Evidence**: ci-red.json; commit SHA. Commit: YES (RED commit with Task 2). Message: test(chat): defer media hide until decode succeeds. Pre-commit: none (CI only).

- [x] 2. RED: two-GIF geometry gap test

  **What to do**: Add EmbedManagerLayoutTest.twoGifSlotsKeepTextGap using buildCumulativeShift(3, Map.of(0,3,1,3)), embedTopY for slots 0/1, and backgroundFillY(..., neighborBelow=true). Assert that current math leaves the upper GIF rect [330,360] outside strip1 [320,350] and covering sender1 row [320,330], so the test FAILS. Do not call a helper that does not exist yet; Task 5 introduces gifDrawRows and updates the assertion to [330,350].
  **Must NOT do**: Change existing backgroundFillY tests; edit ChatComponentMixin.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: YES, Wave 1. Blocks 5. Blocked by none.
  **References**: EmbedManagerLayoutTest.java:71-91, :163; EmbedManager.java:176-184, :223-225, :417-455; ChatComponentMixin.java:118; ChatLineMixin.java:21-25.
  **Consumes**: backgroundFillY:176-184 and embedTopY:223-225 current math.
  **Produces**: Task 5 <- failing geometry assertion; Task 5 adds gifDrawRows and tightens the assertion.
  **Acceptance Criteria**: CI RED failures limited to the four new tests (3 deferral + this geometry test); zero pre-existing failures.
  **Agent-Executed QA Scenarios**:
  - Happy: two adjacent slots reserve 3 -> upper GIF height 2 rows, one-row gap preserved.
  - Negative: neighborBelow=false with reserve 1 keeps one row; after Task 5 gifDrawRows returns 1 and clamped reserve 0 produces no Draw.
  **Evidence**: ci-red.json. Commit: YES (same RED commit as Task 1).

- [x] 3. Bounded freeze spike (30 min)

  **What to do**: Produce an instrumentation spec and measurement record for six anchors: ChatComponentMixin.java:55,61,152; EmbedManager.java:115,303; GifPlayer.java:41-45,81-90. Use temporary System.nanoTime deltas on a user-run client send of one cached and one uncached GIF. If any measured stage >20 ms on client thread or GC pause >100 ms and root cause is in our code, implement the minimal fix in this same task (reuse DhyanGifDecoder:354,371 pixel buffers or defer upload) with a JUnit/source-guard test. Otherwise record explicit deferral with evidence.
  **Must NOT do**: Guess a root cause in decisions; add dependencies; print key; keep temporary instrumentation in final commit.
  **Recommended Agent Profile**: category rabbit-hole (time-boxed investigation).
  **Parallelization**: YES, Wave 1, but no source edits until Tasks 4/5 land. Blocks 6. Blocked by none.
  **References**: GifPlayer.java:41-45,81-90; GifDecoder.java:38; DhyanGifDecoder.java:351-376; ResourceDownloader.java:82-94; EmbedManager.java:296-318.
  **Consumes**: user report of 300 ms whole-client freeze; agent static trace ranking.
  **Produces**: Task 6 <- freeze-spike.txt with measured stage or deferral ruling.
  **Acceptance Criteria**: spike file contains six anchors, measured deltas (or explicit "measurement unavailable" with reason), and a ruling; CI green after instrumentation removal; no key in evidence.
  **Agent-Executed QA Scenarios**:
  - Happy: stage timings identify one >20 ms stage; minimal fix reduces it; JUnit/source guard passes.
  - Negative: no stage exceeds threshold -> deferral recorded, no production edit, CI still green.
  **Evidence**: freeze-spike.txt; ci-green.json. Commit: NO unless a measured fix is produced (then fix commit after Task 5).

- [x] 4. GREEN: deferred media hide implementation

  **What to do**: In ChatComponentMixin.stripResources:65 filter ResourceKind.GIF/IMAGE out of the ranges given to stripStyled while pendingMatches keeps the full list; in EmbedManager add originalUrl to Embed, move GIF/IMAGE hide enqueue into ensureDecoding success completion after new GifPlayer is created, keep klipy PAGE branch at onMessage:124-127 byte-for-byte unchanged, and make shouldReplaceHideMatch URL-specific for multi-link lines.
  **Must NOT do**: Change ResourceDetector.stripRanges; touch klipy WARN strings; add config.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO, Wave 2 (shares EmbedManager.java with Task 5). Blocked by Task 1. Blocks 5, 6.
  **References**: ChatComponentMixin.java:61-84,126-153; EmbedManager.java:103-140,296-318,193-195; ResourceDetector.java:93-103.
  **Consumes**: Task 1 failing tests; klipy PAGE contract at EmbedManager.java:124-127.
  **Produces**: Task 5 <- stable hide path; Task 6 <- GREEN evidence.
  **Acceptance Criteria**: CI ./gradlew build green; all 136+ tests pass; klipy PAGE hide and four WARN literals verified by grep unchanged.
  **Agent-Executed QA Scenarios**:
  - Happy: GIF decodes -> URL hidden once; cached GIF path also hides once.
  - Negative: download failure, decode failure, HTML-as-GIF, and multi-link with one failed URL -> all URLs remain visible; no NPE.
  **Evidence**: ci-green.json. Commit: YES. Message: fix(chat): hide media URL only after its GIF renders. Pre-commit: CI green.

- [x] 5. GREEN: two-GIF rectangle fix

  **What to do**: Add EmbedManager.gifDrawRows(reserve, neighborBelow) returning max(1, reserve - (neighborBelow ? 1 : 0)); use it for gifH at EmbedManager.java:448 so the upper GIF ends exactly at the pulled-up strip bottom. Leave backgroundFillY and ChatLineMixin text shift untouched.
  **Must NOT do**: Change strip math or add new fields; refactor prepare().
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO, Wave 3. Blocked by Tasks 2 and 4. Blocks 6.
  **References**: EmbedManager.java:176-184,223-225,417-455,448; EmbedManagerLayoutTest.java:71-91,163; ChatComponentMixin.java:118.
  **Consumes**: Task 2 failing test; Task 4 stable EmbedManager.java.
  **Produces**: Task 6 <- GREEN geometry with one-row gap.
  **Acceptance Criteria**: CI green; twoGifSlotsKeepTextGap passes with exact rect [330,350]; all existing backgroundFillY tests pass unchanged.
  **Agent-Executed QA Scenarios**:
  - Happy: two adjacent GIF slots -> upper GIF inside strip, sender row visible, one-row gap.
  - Negative: reserve 1 with neighborBelow -> gifDrawRows stays 1; no zero/negative height; clamped reserve 0 produces no Draw.
  **Evidence**: ci-green.json. Commit: YES. Message: fix(chat): keep upper GIF inside its background strip. Pre-commit: CI green.

- [x] 6. Final verification and Todo5 handoff

  **What to do**: Confirm RED/GREEN CI IDs, test counts, zero key leaks, version unchanged, commit log; read latest.log for new MixinApplyException/WARN regressions; record user's repeated C verdict in .omo/evidence/qa-fixes/task-6-verification.txt and close or explicitly block parent Todo5/F1-F4.
  **Must NOT do**: Create release; bump version; claim visual pass without user report.
  **Recommended Agent Profile**: category the-one; skills quality-gate, review-work.
  **Parallelization**: NO, Wave 4. Blocked by Tasks 3, 4, 5. Blocks none.
  **References**: parent plan .omo/plans/discordify-chat-visibility-fixes.md:72-85; .omo/evidence/alpha2/test-inventory.md; latest.log.
  **Consumes**: Tasks 3/4/5 evidence; user visual QA input.
  **Produces**: Closed or explicitly blocked Todo5; final handoff summary.
  **Acceptance Criteria**: evidence file exists; grep for key returns zero; git status shows only intended changes; CI green SHA recorded.
  **Agent-Executed QA Scenarios**:
  - Happy: all gates green, Todo5 closed.
  - Negative: any gate fails -> Todo5 remains blocked with reason and next action.
  **Evidence**: task-6-verification.txt. Commit: NO.

---

## Commit Strategy

| Task | Message | Files | Verification |
| 1+2 | test(chat): defer media hide and keep two-gif gap | 3 test files | RED CI |
| 4 | fix(chat): hide media URL only after its GIF renders | ChatComponentMixin.java, EmbedManager.java | GREEN CI |
| 5 | fix(chat): keep upper GIF inside its background strip | EmbedManager.java | GREEN CI |
| 3 (if measured fix) | perf(gif): remove measured client-thread stall | spike-specific | GREEN CI |

---

## Success Criteria

### Verification Commands

./gradlew build  # Expected: BUILD SUCCESSFUL, 0 failures, >= 136 tests (CI only)
grep -R '<testsuite ' build/test-results/test/*.xml  # Expected: failures=0 errors=0
grep -R -i 'api.klipy.com' .omo/evidence/qa-fixes .matrixx/plans/discordify-qa-fixes.md  # Expected: zero literal key hits; redacted URL form only

### Final Checklist

- [ ] Deferred hide: URL survives failure, hides only after decode success
- [ ] Two GIFs: upper rect inside strip, one-row gap, sender text visible
- [ ] Freeze spike: measured ruling or explicit deferral, no guessed root cause
- [ ] Klipy WARNs and redaction unchanged; no version bump; CI green

<!-- plan-persister: {"id":"discordify-qa-fixes","updatedAt":"2026-12-05T12:40:12.360Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":6,"todoCompleted":6,"gitHead":{"sha":"9191f6164048a31b9b0eb741db91c19a295b049f","detached":false,"branch":"master"}} -->
