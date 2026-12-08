---
status: pending
revision: 1
---
# Discordify QA followups: UA, chat viewport, freeze

## TL;DR

> **Quick Summary**: Three QA defects in one release: Wikimedia direct GIFs get 403 from OkHttp default User-Agent, reserved GIF rows push chat messages out of the viewport, and a ~300 ms client freeze precedes GIF rendering. Fix all three with one RED phase, one GREEN phase, one installed jar.
>
> **Deliverables**: RED tests for all three bundles, GREEN production changes, CI green, rebuilt jar installed with old jar preserved, honest evidence that freeze root cause is unproven and needs user retest.
>
> **Estimated Effort**: Medium (~1.5-2.5 h including CI)
> **Parallel Execution**: YES - three RED tasks in Wave 1
> **Critical Path**: Tasks 1/2/3 -> Tasks 4/5/6 -> Task 7

---

## Context

### Original Request

User QA on 2026-12-01: corrected klipy slug renders and URL disappears after render; direct Wikimedia GIF does not display; hello-hi-662 renders with lag; modrinth URL stays plain; two-GIF overlap is fixed but chat messages are clipped when scrolling; user then said "это надо фиксить как и пролаг" — both scroll cutoff and lag must be fixed.

### Interview Summary

- Freeze decision: apply ranked mitigations and validate by user retest; do NOT claim root cause proven. If lag persists, separate plan only (no frame cap or upload deferral in this plan).
- Zero-reserve decision: when a GIF reserve clamps to 0, do not draw it and keep the URL visible.
- UA decision: use versionless descriptive UA "Discordify (+https://github.com/ShadowCvrsxd/discordify)"; probe-verified 200 image/gif, avoids duplicating version pinned by ReleaseConfigTest.
- Superseded artifacts: .matrixx/plans/discordify-wikimedia-user-agent.md is marked superseded; earlier evidence that called freeze/scroll out of scope is historical only.
- Test strategy: TDD, JUnit 5, CI-only build. Visual freeze/scroll retest is user input recorded as evidence, never a code gate.
- Ledger pointer: .matrixx/evidence/discordify-qa-followups/progress.md via plan_*/task_* tools only.

### Research Findings

- UA: curl -A okhttp/4.12.0 to Wikimedia GIF returns 403 text/plain; versionless descriptive UA returns 200 image/gif (1001718 bytes). Fix site ResourceDownloader.java:348-352.
- Scroll: ChatLineMixin.java:23-25 shifts rows by cumulativeShift; reserveForViewport at EmbedManager.java:196 only guarantees the sender row. Vanilla scroll height ignores reserves. Fix: MIN_VISIBLE_LINES=3 and skip draws with reserve 0. Because direct-GIF hide currently fires in ensureDecoding on player construction, move hide to actual Draw creation with an idempotent flag so zero-reserve keeps URL visible.
- Freeze: decoder allocates up to ~6 MiB/frame transient plus ~491k small CodeTable arrays per 120 frames; GifPlayer.uploadFrame does up to 262144 getRGB calls. Minimal safe bundle: delete prevPx (DhyanGifDecoder.java:371-372), make beforePx allocation conditional on disposal-3 but still BEFORE draw at :358, reuse one CodeTable per GifImage, replace getRGB loop with DataBufferInt raster access.
- Existing tests: ResourceDownloaderTest 32, GifDecoderTest, GifPlayerTest, EmbedManagerLayoutTest, EmbedManagerAsyncDecodeTest (currently pins queueHide inside ensureDecoding - must be updated for draw-time hide).

---

## Work Objectives

### Core Objective

Make Wikimedia GIFs load, keep chat messages reachable when GIFs reserve rows, and reduce the pre-render stall without changing version or release process.

### Concrete Deliverables

- Three RED bundles, one GREEN commit, one RED CI run and one GREEN CI run.
- Descriptive versionless User-Agent on media requests.
- Minimum 3 visible chat rows plus no draw when reserve is 0; hide only on actual draw.
- Decoder/upload allocation reductions with JUnit and source guards.
- Rebuilt jar installed; old jar preserved.

### Definition of Done

- RED CI fails only on new/updated tests; GREEN CI passes all tests with failures=0 errors=0.
- Curl probe with exact UA returns 200 image/gif.
- Installed jar hash equals release asset digest; exactly one enabled discordify jar.
- Evidence states freeze root cause is NOT proven and user retest is pending.

### Must Have

- beforePx snapshot remains before g.drawImage; disposal-3 restore still passes.
- CodeTable reuse resets all state in init/clear; multi-frame different-palette test added.
- Direct raster helper is pure and unit-tested for ABGR conversion.

### Must NOT Have (Guardrails)

- No version bump, manual release, new dependency, config option, frame cap, or deferred first upload.
- No key material anywhere; no local Gradle; no jar deletion; no git add -A; no force-push.
- No claim that freeze is fixed without user retest.

---

## Global Constraints

### Invariants

- Direct mode on current master; explicit identity ShadowCvrsxd <163206213+ShadowCvrsxd@users.noreply.github.com>; fetch+rebase before push.
- CI-only build/test; one GREEN push publishes one asset to existing tag v0.1.0-alpha.2-mc1.21.11.
- Never print/copy the KLIPY key literal from ResourceDownloader.java:48.

### Guardrails

- Preserve ponytail: comments documenting ceilings.
- No refactor outside the named files and functions.

### Scope Boundaries

- IN: UA header, viewport reserve cap and hide timing, decoder/upload mitigation, deploy, evidence.
- OUT: freeze measurement JFR, frame cap, upload deferral, chatpatches/chat_heads changes, docs, version, manual release.

---

## Verification Strategy (MANDATORY)

Zero human intervention for code gates.

### Test Decision

- Infrastructure exists: YES (JUnit 5.11.4, 137 tests, CI at build.yml:19)
- Automated tests: TDD (RED then GREEN)
- Framework: JUnit 5 + Gradle
- Agent-Executed QA: ALWAYS (CI, source guards, pure JUnit, curl probe, hash check)

### RED/GREEN

1. Wave 1 adds failing tests only; one RED commit; CI must fail on them.
2. Wave 2 adds production changes and updates affected tests; one GREEN commit; CI green.
3. No fallback tasks; if retest still shows lag, new plan.

### Evidence paths

- .omo/evidence/qa-followups/ci-red.json, ci-green.json, ua-probe.txt, deploy.txt, user-retest.txt.

---

## Execution Strategy

### Parallel Execution Waves

Wave 1: Task 1 UA RED, Task 2 scroll RED, Task 3 freeze RED (different test files; parallel safe).
Wave 2: Task 4 UA GREEN, Task 5 scroll GREEN, Task 6 freeze GREEN (sequential to avoid shared-file races).
Wave 3: Task 7 deploy and handoff.

### Dependency Matrix

| Task | Depends On | Blocks | Parallel With |
| 1 | none | 4,7 | 2,3 |
| 2 | none | 5,7 | 1,3 |
| 3 | none | 6,7 | 1,2 |
| 4 | 1 | 5,7 | none |
| 5 | 2,4 | 6,7 | none |
| 6 | 3,5 | 7 | none |
| 7 | 4,5,6 | none | none |

### Agent Dispatch Summary

Wave 1: subagent(agent=mouse-source, skills=[git-master,tdd-enforcer]) x3.
Wave 2: subagent(agent=mouse-source, skills=[git-master,tdd-enforcer]) sequentially.
Wave 3: subagent(agent=mouse-bullet-time).

---

## Review Focus

- RED fails only on the new/updated tests.
- beforePx snapshot is before draw; disposal-3 test passes.
- Hide happens once, only when a GIF is actually drawn; zero-reserve keeps URL.
- No key literal; no version change; one GREEN push only.

---

## TODOs

- [ ] 1. RED: User-Agent guard

  **What to do**: Add ResourceDownloaderTest.exchangeSetsVersionlessUserAgent in the existing source-guard style (ResourceDownloaderTest.java:241-259): assert exchange() Request.Builder chain contains header User-Agent with value "Discordify (+https://github.com/ShadowCvrsxd/discordify)".
  **Must NOT do**: Touch production; run Gradle; print key.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: YES, Wave 1. Blocks 4 and 7.
  **References**: ResourceDownloader.java:348-352; ResourceDownloaderTest.java:241-259.
  **Consumes**: current exchange() request construction.
  **Produces**: Task 4 <- failing guard.
  **Acceptance Criteria**: RED CI fails on this test only.
  **Agent-Executed QA Scenarios**:
  - Happy: exact UA present -> guard passes.
  - Negative: default OkHttp UA -> guard fails (current state).
  **Evidence**: ci-red.json. Commit: YES (joint RED commit). Message: test(qa): pin UA, viewport floor and lighter GIF decode.

- [ ] 2. RED: scroll and hide-timing guards

  **What to do**: Update EmbedManagerLayoutTest.reserveForViewport_calculatesCorrectly to expect 3,0,0,0 with MIN_VISIBLE_LINES=3; add EmbedManagerLayoutTest.zeroReserveDrawsNothing source guard requiring "if (p.reserve() == 0) continue;" before pendingDraws.add. Update EmbedManagerAsyncDecodeTest guards so queueHide is required at Draw creation in prepare(), NOT inside ensureDecoding; add a guard for an idempotent per-embed hide flag.
  **Must NOT do**: Change production sources; weaken existing geometry assertions; run Gradle.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: YES, Wave 1. Blocks 5 and 7.
  **References**: EmbedManager.java:191-199,430-469; EmbedManagerLayoutTest.java:39-44,216-227; EmbedManagerAsyncDecodeTest.java:61-110; ChatLineMixin.java:21-25.
  **Consumes**: current reserveForViewport formula and ensureDecoding hide site.
  **Produces**: Task 5 <- failing guards.
  **Acceptance Criteria**: RED CI fails on these tests only; no pre-existing failure.
  **Agent-Executed QA Scenarios**:
  - Happy: reserve 3 for slot0 in 6-line page; reserve 0 nearer bottom; no Draw for reserve 0; hide once on Draw.
  - Negative: remove zero-reserve guard or move hide back into ensureDecoding -> guard fails.
  **Evidence**: ci-red.json. Commit: YES (joint RED commit).

- [ ] 3. RED: freeze mitigation guards

  **What to do**: Add source/JUnit guards: (a) GifDecoderTest.noPrevPxBuffer asserting DhyanGifDecoder.java has no "int[] prevPx"; (b) GifDecoderTest.codeTableReusedPerImage asserting exactly one "new CodeTable()" in DhyanGifDecoder.java plus a multi-frame different-palette pixel test; (c) GifDecoderTest.beforePxSnapshotPrecedesDraw asserting the conditional beforePx allocation occurs before g.drawImage at :358; (d) GifPlayerTest.writePixelsUsesRaster with a pure static helper assertion and ABGR pixel assertion.
  **Must NOT do**: Touch production; run Gradle; change existing pixel contracts.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: YES, Wave 1. Blocks 6 and 7.
  **References**: DhyanGifDecoder.java:230-260,351-385; GifDecoderTest.java:30-51,77-127; GifPlayer.java:81-90; GifPlayerTest.java:11-47.
  **Consumes**: current allocation sites and getRGB upload loop.
  **Produces**: Task 6 <- failing guards.
  **Acceptance Criteria**: RED CI fails on these tests only.
  **Agent-Executed QA Scenarios**:
  - Happy: guards pass after mitigation; disposal-3 red restore still passes; ABGR conversion correct.
  - Negative: snapshot after draw -> guard fails.
  **Evidence**: ci-red.json. Commit: YES (joint RED commit).

- [ ] 4. GREEN: User-Agent header

  **What to do**: Add ".header("User-Agent", "Discordify (+https://github.com/ShadowCvrsxd/discordify)")" to the Request.Builder chain in ResourceDownloader.exchange:351. Nothing else.
  **Must NOT do**: Change SSRF checks, klipy WARNs, version, deps.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO, Wave 2 first. Blocked by Task 1.
  **References**: ResourceDownloader.java:348-352.
  **Consumes**: Task 1 guard.
  **Produces**: Task 7 <- rebuilt asset.
  **Acceptance Criteria**: curl probe 200 image/gif; CI green after all GREEN tasks.
  **Agent-Executed QA Scenarios**:
  - Happy: curl with exact versionless UA returns 200 image/gif; CI guard passes.
  - Negative: UA missing or versioned string -> guard fails.
  **Evidence**: ua-probe.txt, ci-green.json. Commit: YES (joint GREEN commit). Message: fix(qa): descriptive UA, viewport floor and lighter GIF decode.

- [ ] 5. GREEN: viewport floor and draw-time hide

  **What to do**: In EmbedManager add MIN_VISIBLE_LINES=3; change reserveForViewport available formula to linesPerPage - MIN_VISIBLE_LINES - slot - earlierReserved; add "if (p.reserve() == 0) continue;" before pendingDraws.add in prepare; move GIF/IMAGE queueHide from ensureDecoding to the moment a Draw is created, guarded by a per-embed boolean so it fires once; keep klipy PAGE hide in onMessage unchanged.
  **Must NOT do**: Change backgroundFillY, gifDrawRows, ChatLineMixin, or klipy behavior.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO, Wave 2 after Task 4. Blocked by Tasks 2 and 4.
  **References**: EmbedManager.java:54-73,124-140,191-199,296-331,430-469; EmbedManagerAsyncDecodeTest.java:61-110.
  **Consumes**: Task 2 guards; Task 4 stable ResourceDownloader.
  **Produces**: Task 7 <- viewport fix.
  **Acceptance Criteria**: all geometry, hide-timing and klipy tests pass in CI; zero-reserve produces no Draw and keeps URL.
  **Agent-Executed QA Scenarios**:
  - Happy: reserveForViewport(10,0,6,0)==3; reserve 0 yields no Draw; URL hidden exactly once on Draw.
  - Negative: hide in ensureDecoding or Draw with reserve 0 -> guard fails.
  **Evidence**: ci-green.json. Commit: YES (joint GREEN commit).

- [ ] 6. GREEN: decoder and upload mitigation

  **What to do**: In DhyanGifDecoder delete prevPx allocation/copy and copy img raster directly into fr.img; allocate beforePx only for disposal-3 but BEFORE g.drawImage; reuse one CodeTable field per GifImage with init/clear reset. In GifPlayer extract static writePixels(BufferedImage, IntBuffer) using DataBufferInt and use it in uploadFrame. No frame cap, no upload deferral.
  **Must NOT do**: Change disposal semantics, frame count limits, or hide timing; run local Gradle.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO, Wave 2 after Task 5. Blocked by Tasks 3 and 5.
  **References**: DhyanGifDecoder.java:230-260,351-385,432-449; GifPlayer.java:81-90; GifDecoderTest.java:30-127; GifPlayerTest.java:11-47.
  **Consumes**: Task 3 guards.
  **Produces**: Task 7 <- rebuilt asset with mitigations.
  **Acceptance Criteria**: all decoder/upload guards and pixel tests pass in CI; no behavioral pixel change.
  **Agent-Executed QA Scenarios**:
  - Happy: no prevPx, CodeTable reused, beforePx before draw, writePixels ABGR test passes; disposal-3 restore still RED.
  - Negative: snapshot after draw or getRGB loop returns -> guards fail.
  **Evidence**: ci-green.json. Commit: YES (joint GREEN commit).

- [ ] 7. Deploy and handoff

  **What to do**: After the single GREEN push publishes the asset, download discordify-0.1.0-alpha.2.jar, verify digest, rename current installed jar to .disabled.20261201-<time>, install new jar, verify exactly one enabled jar, write deploy.txt and user-retest.txt. user-retest.txt must state freeze root cause NOT proven and list the two user checks (lag, scroll visibility) as pending input.
  **Must NOT do**: Delete jars; create release manually; claim freeze fixed; run Gradle; print key.
  **Recommended Agent Profile**: category bullet-time.
  **Parallelization**: NO, Wave 3. Blocked by Tasks 4,5,6.
  **References**: previous deploy evidence .omo/evidence/qa-fixes/jar-deploy.txt; mods dir path in Context.
  **Consumes**: GREEN CI asset digest; user retest is input only.
  **Produces**: installed jar and evidence; parent Todo5 remains blocked pending user visual QA.
  **Acceptance Criteria**: hash match; one enabled jar; evidence files exist; no key.
  **Agent-Executed QA Scenarios**:
  - Happy: installed hash equals asset digest; exactly one enabled jar; evidence has no key.
  - Negative: hash mismatch -> stop, old jar stays enabled, report.
  **Evidence**: deploy.txt, user-retest.txt. Commit: NO.

---

## Commit Strategy

| Task | Message | Files | Verification |
| 1+2+3 | test(qa): pin UA, viewport floor and lighter GIF decode | 5 test files | RED CI |
| 4+5+6 | fix(qa): descriptive UA, viewport floor and lighter GIF decode | ResourceDownloader.java, EmbedManager.java, DhyanGifDecoder.java, GifPlayer.java | GREEN CI |

---

## Success Criteria

### Verification Commands

./gradlew build  # CI only; failures=0 errors=0; test count derived from CI XML, not hardcoded
curl -sS -o /dev/null -w '%{http_code} %{content_type}' -A "Discordify (+https://github.com/ShadowCvrsxd/discordify)" https://upload.wikimedia.org/wikipedia/commons/2/2c/Rotating_earth_%28large%29.gif  # 200 image/gif
sha256sum <mods-dir>/discordify-0.1.0-alpha.2.jar  # equals release asset digest

### Final Checklist

- [ ] RED and GREEN CI IDs recorded
- [ ] Versionless UA confirmed by curl
- [ ] Chat keeps at least 3 visible rows; zero-reserve GIF not drawn and URL kept
- [ ] Decoder/upload guards green; freeze root cause still marked unproven
- [ ] Jar installed, old jar preserved, one enabled jar

<!-- plan-persister: {"id":"discordify-qa-followups","updatedAt":"2026-12-01T04:03:21.624Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":7,"todoCompleted":0} -->
