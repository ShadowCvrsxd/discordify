# Discordify Freeze — Targeted Fix

## TL;DR

> **Quick Summary**: Fix three synchronous client-thread costs causing ~300 ms whole-client freeze before a posted GIF renders in a Fabric Minecraft mod. All three are behavior-preserving, unmeasured static fixes chosen by user over measurement phase.
>
> **Deliverables**:
> - Fix A: Lazy OkHttpClient initialization moved off client thread
> - Fix B: First GPU texture upload deferred from constructor to `advance()`
> - Fix C: LZW slot array reuse eliminates per-code `new int[]` allocation
> - One GREEN commit, CI green, jar deployed from tag `v0.1.0-alpha.2-mc1.21.11`
>
> **Estimated Effort**: Medium
> **Parallel Execution**: NO — sequential TDD cycles
> **Critical Path**: Fix A → Fix B → Fix C → CI → Deploy

---

## Context

### Original Request
Fix ~300 ms whole-client freeze before a posted GIF renders. User explicitly chose "targeted static fix WITHOUT measurement" ("Сразу точечный фикс"). Previous speculative bundle (9191f61) did not resolve it; user has NOT retested that jar.

### Interview Summary
**Key Discussions**:
- Prior plan `.matrixx/plans/discordify-qa-followups.md` applied speculative bundle (removed prevPx, reused CodeTable, raster upload), CI green 143 tests, jar 9191f61 installed. Freeze still unfixed per user.
- Two independent trinity traces confirmed: network I/O + GIF decode genuinely off-thread (pools at `ResourceDownloader.java:66-68`). Sync client-thread costs are:
  1. OkHttp client construction during `EmbedManager` class init (triggered by `ChatComponentMixin.stripResources:75`)
  2. `new GifPlayer` + first `texture.upload()` in decode-completion callback on client thread
  3. LZW per-code `new int[]` at `DhyanGifDecoder.java:296` causing GC pauses
- User overrode measurement requirement (prior evidence `.omo/evidence/qa-fixes/freeze-spike.txt` demanded measurement; user chose targeted fix anyway).

**Research Findings**:
- Trace A ranks: #1 OkHttp class init, #2 new GifPlayer, #3 GPU upload, #4 LZW GC
- Trace B ranks: #1 GPU texture creation + first upload, #2 OkHttp class init, #4 recurring 20fps upload
- All costs unmeasured; root cause NOT proven
- Prior bundle touched `CodeTable` field and pixel loop — did NOT touch LZW per-code allocation at `DhyanGifDecoder.java:296`
- `CodeTable.init/clear` reset counters/bit-width only; stale array contents in `table[]` never cleared — behavioral test required for multi-palette + repeated CLEAR

### Seraph Review
**Identified Gaps** (addressed in this plan):
- Missed questions: user has not retested last jar; no code-only acceptance can prove freeze gone; three speculative fixes may be scope creep
- Guardrails: no key literal, no version bump, no manual release, CI-only, direct mode with explicit identity, fetch+rebase, no force push, no `git add -A`, jar rename not delete, exactly one enabled jar
- Scope-creep locks: no JFR/nanoTime, no frame cap, no deferred upload, no docs, no version change, no chat redesign
- Assumptions needing validation: lazy OkHttp init removes stall; LZW reuse reduces GC pause; SSRF unchanged; deferred upload no blank frame
- Acceptance gaps: RED/GREEN CI required; user visual retest is input only, never a code gate; residual uncertainty must be recorded
- Edge cases: lazy getter thread-safe (4 download threads); `needsUpload` uploads exactly once before delay check; LZW slot reuse when `add` hits 4096 limit must still emit sequence; `beforePx` stays before draw; disposal-3 restore works

---

## Work Objectives

### Core Objective
Eliminate three synchronous client-thread costs that stall the Minecraft client/render thread before a GIF first renders, using three small behavior-preserving fixes with RED/GREEN TDD.

### Concrete Deliverables
- `ResourceDownloader.java`: `httpClient` field → lazy synchronized getter called only from `exchange()`
- `GifPlayer.java`: `needsUpload` boolean; constructor skips `uploadFrame()`; `advance()` uploads once before delay check
- `DhyanGifDecoder.java`: LZW slot reuse at `table[nextCode]` instead of `new int[prevVals.length+1]`
- Behavioral test: multi-frame different-palette + repeated CLEAR GIF decode pixel-perfect
- One GREEN commit, CI green, tagged jar deployed, old jar preserved as `.disabled.<timestamp>`

### Definition of Done
- [ ] Fix A: `grep -n "new OkHttpClient.Builder" src/main/java/com/discordify/gif/ResourceDownloader.java` returns ONLY the lazy getter (not field initializer); all SSRF builder options present
- [ ] Fix B: `grep -n "needsUpload" src/main/java/com/discordify/gif/GifPlayer.java` shows field + check in `advance()` + no `uploadFrame()` call in constructor
- [ ] Fix C: `grep -n "prevValsAndK" src/main/java/com/discordify/gif/DhyanGifDecoder.java` shows slot reuse logic; behavioral test passes
- [ ] `./gradlew build` → BUILD SUCCESSFUL (tests=0 failures)
- [ ] Tag `v0.1.0-alpha.2-mc1.21.11` pushed, CI publishes asset
- [ ] Deployed jar SHA256 matches release asset; exactly one enabled discordify jar in mods dir
- [ ] Residual uncertainty recorded in evidence (root cause unproven, user retest pending)

### Must Have
- RED test written BEFORE each implementation change
- All existing tests remain green (143+ tests)
- SSRF chain preserved: `ssrfSafeDns`, `followRedirects(false)`, `followSslRedirects(false)`, `retryOnConnectionFailure(false)`, connect/read 10s, call 60s
- `KLIPY_KEY` at `ResourceDownloader.java:48` never printed/logged
- `safeUrl` redaction preserved at `ResourceDownloader.java:96-101`
- Direct mode on master: explicit identity `ShadowCvrsxd <163206213+ShadowCvrsxd@users.noreply.github.com>`, fetch+rebase, no force push, no `git add -A`, merge commit only

### Must NOT Have (Guardrails)
- No JFR/nanoTime instrumentation in committed code
- No frame cap changes (`MAX_FPS = 20` stays)
- No deferred upload beyond first-frame deferral in Fix B
- No docs, changelog, version bump, release notes
- No `ChatComponentMixin`, `EmbedManager` changes beyond the three call sites
- No modification of `ResourceDownloader` SSRF logic (lines 71-77)
- No new dependencies, config options, chat redesign
- No "freeze fixed" claim without measurement

---

## Global Constraints

### Invariants
- All verification is agent-executed — zero human intervention criteria
- Evidence captured via commands (grep, test output, sha256sum, CI run IDs)
- Ledger at `.matrixx/evidence/discordify-freeze-targeted/progress.md` via plan_*/task_* tools only
- PR targets dev branch — direct mode on master with explicit identity
- Merge commit ONLY — squash disabled at repo level

### Guardrails
| ID | Guardrail |
|----|-----------|
| G1 | No key literal at `ResourceDownloader.java:48` — must remain unchanged |
| G2 | No version bump in `fabric.mod.json` or `gradle.properties` |
| G3 | No manual release — CI-only, jar deploy from tag |
| G4 | `git fetch origin && git rebase origin/main` — no force push |
| G5 | No `git add -A` — stage only modified files |
| G6 | Rename old jar `.disabled.<timestamp>`, don't delete — exactly one enabled jar |
| G7 | Direct mode identity: `ShadowCvrsxd <163206213+ShadowCvrsxd@users.noreply.github.com>` |
| G8 | No JFR, no frame cap, no docs changes |
| G9 | Ledger via `plan_*`/`task_*` only |
| G10 | One GREEN commit — merge commit, no squash |
| G11 | SSRF behavior unchanged: `ssrfSafeDns`, redirect validation, timeouts identical |

### Scope Boundaries
| IN SCOPE | OUT OF SCOPE |
|----------|--------------|
| Fix A: Lazy OkHttpClient | JFR/profiling/measurement |
| Fix B: Defer first uploadFrame | Frame cap / DynamicTexture pool |
| Fix C: LZW slot array reuse | Async texture upload |
| Behavioral multi-palette+CLEAR test | Decoder pool size changes |
| CI build + tagged jar deploy | Download pool size changes |
| Old jar rename (not delete) | Cache TTL / cooldown changes |
| Residual uncertainty recording | `beforePx` / disposal-3 changes |

---

## Verification Strategy (MANDATORY)

> **UNIVERSAL RULE: ZERO HUMAN INTERVENTION**
>
> ALL tasks in this plan MUST be verifiable WITHOUT any human action.
> This is NOT conditional — it applies to EVERY task.
>
> **FORBIDDEN** — acceptance criteria that require:
> - "User manually tests..." / "User visually confirms..."
> - "User interacts with..." / "Ask user to verify..."
> - ANY step where a human must perform an action
>
> **ALL verification is executed by the agent** using tools (grep, gradle test, curl, sha256sum). No exceptions.

### Test Decision
- **Infrastructure exists**: YES (Gradle, JUnit 5, 143 existing tests)
- **Automated tests**: TDD (RED → GREEN per fix)
- **Framework**: JUnit 5 via `./gradlew test`

### RED/GREEN TDD Protocol

Each fix follows:
1. **RED**: Write failing test (source guard or unit test) that asserts the NEW behavior
2. **GREEN**: Implement minimum change to pass test
3. **REFACTOR**: Clean up while keeping green (if needed)

**Test Setup**: Already exists — no new infrastructure needed.

### Agent-Executed QA Scenarios (MANDATORY — ALL tasks)

Each task includes executable verification commands. User visual retest is recorded as INPUT ONLY, never a code gate.

---

## Execution Strategy

### Parallel Execution Waves

```
Wave 1 (Sequential — TDD cycles):
├── Task A: Fix A — Lazy OkHttpClient (RED → GREEN)
├── Task B: Fix B — Defer first uploadFrame (RED → GREEN)
└── Task C: Fix C — LZW slot reuse + behavioral test (RED → GREEN)

Wave 2 (After Wave 1):
├── Task CI: Full CI build + test (all 143+ tests green)
├── Task Tag: Push tag v0.1.0-alpha.2-mc1.21.11, wait CI publish
└── Task Deploy: Download jar, verify digest, rename old, install new

Critical Path: A → B → C → CI → Tag → Deploy
```

### Dependency Matrix

| Task | Depends On | Blocks | Can Parallelize With |
|------|------------|--------|---------------------|
| A | None | B, C, CI | None (sequential) |
| B | A | C, CI | None |
| C | B | CI | None |
| CI | C | Tag | None |
| Tag | CI | Deploy | None |
| Deploy | Tag | None | None |

### Agent Dispatch Summary

| Wave | Tasks | Recommended Agent |
|------|-------|-------------------|
| 1 | A, B, C | `mouse-source` (load_skills: ["git-master", "tdd-enforcer"]) |
| 2 | CI, Tag, Deploy | `mouse-bullet-time` (load_skills: ["git-master"]) |

---

## Review Focus

### Reviewer Checklist
- [ ] Each fix has RED test written first (source guard or unit test)
- [ ] All 143+ existing tests pass after each GREEN
- [ ] SSRF builder options all present in lazy path (7 options)
- [ ] LZW behavioral test covers multi-palette + repeated CLEAR
- [ ] No key literal printed, safeUrl redaction preserved
- [ ] Git identity correct, fetch+rebase, no force push, no `git add -A`
- [ ] One GREEN commit, merge commit only
- [ ] Jar deploy from tag, digest verified, old jar renamed, one enabled jar
- [ ] Residual uncertainty recorded in evidence

### Blocker Criteria
- Any RED test fails after GREEN implementation
- CI build fails (tests > 0 failures)
- SSRF config changed (builder options missing)
- Key literal appears in test output or logs
- More than one enabled discordify jar in mods dir

### Evidence Required
- CI run IDs (RED and GREEN)
- Test counts from `grep -h '<testsuite ' build/test-results/test/*.xml`
- Grep outputs for each source guard
- SHA256 of installed jar = release asset digest
- `find <mods-dir> -maxdepth 1 -type f -name 'discordify-*.jar' | wc -l` → 1

---

## TODOs

> Implementation + Test = ONE Task. Never separate.
> EVERY task MUST have: Recommended Agent Profile + Parallelization info.

- [ ] 1. Fix A — Lazy OkHttpClient Initialization

  **What to do**:
  - Write RED source guard test: assert `ResourceDownloader` constructor does NOT contain `new OkHttpClient.Builder()...build()`; assert `exchange()` contains lazy getter with all 7 builder options
  - Change `private final OkHttpClient httpClient = new OkHttpClient.Builder()...` → `private OkHttpClient httpClient;` + `private synchronized OkHttpClient httpClient() { if (httpClient == null) httpClient = buildClient(); return httpClient; }` where `buildClient()` replicates lines 70-78 exactly
  - Update `exchange():352` from `httpClient.newCall(...)` → `httpClient().newCall(...)`
  - Run `./gradlew test --tests "*ResourceDownloader*"` → all green

  **Must NOT do**:
  - Print or log `KLIPY_KEY` (line 48)
  - Change any SSRF builder option (lines 71-77)
  - Add new dependencies or config

  **Recommended Agent Profile**:
  - **Category**: `source` (logic-heavy, single-class refactor with test-first)
    - Reason: Pure Java refactor with TDD, no UI/IO complexity
  - **Skills**: [`git-master`, `tdd-enforcer`]
    - `git-master`: Conventional commits, staged files only, no force push
    - `tdd-enforcer`: RED test first, GREEN implementation, refactor

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 1 (sequential TDD cycle 1 of 3)
  - **Blocks**: Task 2, Task 3, CI
  - **Blocked By**: None (can start immediately)

  **References**:

  **Pattern References** (existing code to follow):
  - `src/main/java/com/discordify/gif/ResourceDownloader.java:66-78` — Current eager init (to replace)
  - `src/main/java/com/discordify/gif/ResourceDownloader.java:352` — Only usage site
  - `src/test/java/com/discordify/gif/ResourceDownloaderTest.java:240-279` — UA source guard pattern (assert on marker strings, never echo file contents)

  **API/Type References** (contracts to implement against):
  - `okhttp3.OkHttpClient.Builder` — Builder API (dns, followRedirects, followSslRedirects, retryOnConnectionFailure, timeouts)

  **Test References** (testing patterns to follow):
  - `src/test/java/com/discordify/gif/ResourceDownloaderTest.java:240-279` — Source guard: grep for marker strings, assert counts
  - `src/test/java/com/discordify/gif/SsrfDnsTest.java:14-19` — SSRF DNS behavior test

  **WHY Each Reference Matters**:
  - `ResourceDownloader.java:66-78`: Exact 7 builder options to preserve in lazy getter
  - `ResourceDownloader.java:352`: Only call site — must change to `httpClient()`
  - `ResourceDownloaderTest.java:240-279`: RED guard pattern — assert on strings, never print file contents (protects KLIPY_KEY)

  **Consumes**:
  - **Consumes**: `src/main/java/com/discordify/gif/ResourceDownloader.java` (current eager init)
  - **Consumes**: `src/test/java/com/discordify/gif/ResourceDownloaderTest.java` (test patterns)

  **Produces**:
  - **Produces**: `src/main/java/com/discordify/gif/ResourceDownloader.java` (lazy getter)
  - **Produces**: `src/test/java/com/discordify/gif/ResourceDownloaderTest.java` (new RED guard test)

  **Acceptance Criteria**:

  **RED Guard Test (source guard):**
  - [ ] Test file: `src/test/java/com/discordify/gif/ResourceDownloaderTest.java` — new test `lazyHttpClientInit`
  - [ ] `grep -n "new OkHttpClient.Builder" src/main/java/com/discordify/gif/ResourceDownloader.java` → matches ONLY inside `buildClient()` method (not field initializer)
  - [ ] `grep -c "httpClient()" src/main/java/com/discordify/gif/ResourceDownloader.java` → 1 (usage in exchange)
  - [ ] All 7 builder option markers present in `buildClient()`: `dns`, `followRedirects`, `followSslRedirects`, `retryOnConnectionFailure`, `connectTimeout`, `readTimeout`, `callTimeout`
  - [ ] `./gradlew test --tests "*ResourceDownloader*lazy*"` → PASS

  **GREEN Verification:**
  - [ ] `./gradlew test --tests "*ResourceDownloader*"` → all PASS (including existing SsrfDnsTest)
  - [ ] `grep -n "KLIPY_KEY" src/test/java/com/discordify/gif/ResourceDownloaderTest.java` → 0 (key never printed)
  - [ ] `grep -n "safeUrl" src/main/java/com/discordify/gif/ResourceDownloader.java` → redaction logic unchanged

  **Commit**: YES
  - Message: `refactor(gif): lazy OkHttpClient init off client thread`
  - Files: `src/main/java/com/discordify/gif/ResourceDownloader.java`, `src/test/java/com/discordify/gif/ResourceDownloaderTest.java`
  - Pre-commit: `./gradlew test --tests "*ResourceDownloader*"`

- [ ] 2. Fix B — Defer First Texture Upload to `advance()`

  **What to do**:
  - Write RED source guard test: assert `GifPlayer` constructor does NOT call `uploadFrame()`; assert `advance()` uploads once before delay check
  - Add `private boolean needsUpload = true;` field
  - Constructor: remove `uploadFrame()` call (line 47), set `needsUpload = true`
  - `advance(long now)`: before delay check (`if (!shouldAdvance(now)) return false;`), add `if (needsUpload) { uploadFrame(); needsUpload = false; }`
  - Ensure `close()` releases texture if `needsUpload` still true (hidden embed never drawn)
  - Run `./gradlew test --tests "*GifPlayer*"` → all green

  **Must NOT do**:
  - Change `MAX_FPS = 20` or frame timing logic
  - Move `DynamicTexture` creation off render thread (GPU work must stay on render thread)
  - Add async upload or texture pool

  **Recommended Agent Profile**:
  - **Category**: `source` (logic-heavy, state machine modification with test-first)
    - Reason: Precise state change in GifPlayer lifecycle, TDD required
  - **Skills**: [`git-master`, `tdd-enforcer`]
    - `git-master`: Conventional commits, staged files only
    - `tdd-enforcer`: RED test first, GREEN implementation

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 1 (sequential TDD cycle 2 of 3)
  - **Blocks**: Task 3, CI
  - **Blocked By**: Task 1

  **References**:

  **Pattern References** (existing code to follow):
  - `src/main/java/com/discordify/gif/GifPlayer.java:35-48` — Constructor (remove uploadFrame call)
  - `src/main/java/com/discordify/gif/GifPlayer.java:50-60` — `advance()` method (insert upload before delay check)
  - `src/main/java/com/discordify/gif/GifPlayer.java:99-103` — `uploadFrame()` method
  - `src/main/java/com/discordify/chat/EmbedManager.java:326` — `new GifPlayer(frames)` call site (in Minecraft.execute callback)

  **API/Type References** (contracts to implement against):
  - `net.minecraft.client.texture.DynamicTexture` — GPU texture creation stays in constructor
  - `net.minecraft.client.render.RenderSystem` — `texture.upload()` is the GPU submit

  **Test References** (testing patterns to follow):
  - `src/test/java/com/discordify/gif/GifPlayerTest.java` — Existing pattern (verify writePixels uses raster)

  **WHY Each Reference Matters**:
  - `GifPlayer.java:47`: Current `uploadFrame()` call in constructor to remove
  - `GifPlayer.java:50-60`: `advance()` logic — insert first-upload before `shouldAdvance` check
  - `EmbedManager.java:326`: Confirms GifPlayer constructed on client thread via execute callback

  **Consumes**:
  - **Consumes**: `src/main/java/com/discordify/gif/GifPlayer.java` (current constructor + advance)
  - **Consumes**: `src/main/java/com/discordify/chat/EmbedManager.java:326` (call site context)

  **Produces**:
  - **Produces**: `src/main/java/com/discordify/gif/GifPlayer.java` (needsUpload field + modified advance)
  - **Produces**: `src/test/java/com/discordify/gif/GifPlayerTest.java` (new RED guard tests)

  **Acceptance Criteria**:

  **RED Guard Tests (source guards):**
  - [ ] Test: `GifPlayerConstructorNoUpload` — `grep -n "uploadFrame" src/main/java/com/discordify/gif/GifPlayer.java` → matches ONLY in `uploadFrame()` method and `advance()` (not constructor)
  - [ ] Test: `GifPlayerAdvanceUploadsOnce` — `advance()` contains `if (needsUpload) { uploadFrame(); needsUpload = false; }` BEFORE `shouldAdvance` check
  - [ ] Test: `GifPlayerCloseReleasesTexture` — `close()` handles `needsUpload` state (no leak)

  **GREEN Verification:**
  - [ ] `./gradlew test --tests "*GifPlayer*"` → all PASS
  - [ ] `grep -n "needsUpload" src/main/java/com/discordify/gif/GifPlayer.java` → field + check in advance + no constructor call

  **Commit**: YES (groups with Task 1)
  - Message: `refactor(gif): defer first texture upload to advance()`
  - Files: `src/main/java/com/discordify/gif/GifPlayer.java`, `src/test/java/com/discordify/gif/GifPlayerTest.java`
  - Pre-commit: `./gradlew test --tests "*GifPlayer*"`

- [ ] 3. Fix C — LZW Slot Array Reuse + Behavioral Test

  **What to do**:
  - Write RED source guard test: assert `DhyanGifDecoder.java:296` no longer contains `new int[prevVals.length + 1]`; assert slot reuse logic at `codes.table[codes.nextCode]`
  - Write behavioral test: multi-frame different-palette GIF + repeated CLEAR codes → decode pixel-perfect vs reference PNG
  - In `DhyanGifDecoder.java` at `codes.add(prevValsAndK)` (line 308 area): replace `new int[prevVals.length + 1]` with slot reuse:
    ```java
    int[] slot = codes.table[codes.nextCode];
    if (slot == null || slot.length < prevVals.length + 1) {
        slot = new int[prevVals.length + 1];
    }
    System.arraycopy(prevVals, 0, slot, 0, prevVals.length);
    slot[prevVals.length] = firstPixelOfCurrentCode;
    codes.add(slot); // add stores the reused/allocated slot
    ```
  - Ensure `CodeTable.add(int[])` accepts pre-allocated slot (modify signature or overload)
  - Ensure `CodeTable.init()` and `clear()` do NOT zero out `table[]` contents (stale arrays preserved for reuse)
  - Run `./gradlew test --tests "*GifDecoder*"` → all green (4 existing guards + new behavioral test)

  **Must NOT do**:
  - Change `CodeTable` fixed size (4096)
  - Change `beforePx` capture at line 355-356 (disposal-3 needs it)
  - Change disposal-3 restore logic at lines 381-384
  - Allow `nextCode >= 4096` to write past end — must behave like current silent drop
  - Print or log KLIPY_KEY

  **Recommended Agent Profile**:
  - **Category**: `source` (algorithm modification with behavioral test, TDD)
    - Reason: Core LZW decoder logic change, requires behavioral pixel-perfect test
  - **Skills**: [`git-master`, `tdd-enforcer`]
    - `git-master`: Conventional commits
    - `tdd-enforcer`: RED test first (source guard + behavioral), GREEN implementation

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 1 (sequential TDD cycle 3 of 3)
  - **Blocks**: CI
  - **Blocked By**: Task 2

  **References**:

  **Pattern References** (existing code to follow):
  - `src/main/java/com/discordify/gif/DhyanGifDecoder.java:296` — Current `new int[prevVals.length+1]` to replace
  - `src/main/java/com/discordify/gif/DhyanGifDecoder.java:160-199` — `CodeTable` init/add/clear (slot array structure)
  - `src/main/java/com/discordify/gif/DhyanGifDecoder.java:355-356` — `beforePx` capture (MUST NOT change)
  - `src/main/java/com/discordify/gif/DhyanGifDecoder.java:381-384` — Disposal-3 restore (MUST NOT change)

  **Test References** (testing patterns to follow):
  - `src/test/java/com/discordify/gif/GifDecoderTest.java:208-263` — Four existing decoder guards (prevPx, CodeTable, beforePx, writePixels)
  - `src/test/java/com/discordify/gif/GifDecoderTest.java:118-131` — Disposal-3 test pattern

  **WHY Each Reference Matters**:
  - `DhyanGifDecoder.java:296`: Exact allocation line to eliminate
  - `DhyanGifDecoder.java:170`: `codes.table[nextCode] = indices` — slot write pattern to reuse
  - `GifDecoderTest.java:208-263`: Four existing RED guards — new test must follow same pattern (assert on markers, not file contents)

  **Consumes**:
  - **Consumes**: `src/main/java/com/discordify/gif/DhyanGifDecoder.java` (LZW decode loop + CodeTable)
  - **Consumes**: `src/test/java/com/discordify/gif/GifDecoderTest.java` (existing 4 guards)

  **Produces**:
  - **Produces**: `src/main/java/com/discordify/gif/DhyanGifDecoder.java` (slot reuse logic)
  - **Produces**: `src/test/java/com/discordify/gif/GifDecoderTest.java` (new source guard + behavioral test)

  **Acceptance Criteria**:

  **RED Guard Test (source guard):**
  - [ ] Test: `LzwSlotReuse` — `grep -n "new int\[prevVals.length" src/main/java/com/discordify/gif/DhyanGifDecoder.java` → 0 matches
  - [ ] Test: `LzwSlotReuse` — `grep -n "codes.table\[codes.nextCode\]" src/main/java/com/discordify/gif/DhyanGifDecoder.java` → slot read/write present

  **Behavioral Test (pixel-perfect):**
  - [ ] Test: `MultiPaletteRepeatedClear` — decode test GIF with multiple frames, different palettes per frame, repeated CLEAR codes → output frames match reference PNG pixel-for-pixel
  - [ ] Test resources: `src/test/resources/gif/multi-palette-clear.gif` + `src/test/resources/gif/multi-palette-clear-frame-*.png` references

  **GREEN Verification:**
  - [ ] `./gradlew test --tests "*GifDecoder*"` → all PASS (4 existing + 2 new)
  - [ ] `grep -n "beforePx" src/main/java/com/discordify/gif/DhyanGifDecoder.java` → lines 355-356 unchanged
  - [ ] `grep -n "disposal" src/main/java/com/discordify/gif/DhyanGifDecoder.java` → logic unchanged

  **Commit**: YES (groups with Task 1, 2 — single GREEN commit)
  - Message: `refactor(gif): LZW slot array reuse + multi-palette CLEAR behavioral test`
  - Files: `src/main/java/com/discordify/gif/DhyanGifDecoder.java`, `src/test/java/com/discordify/gif/GifDecoderTest.java`, `src/test/resources/gif/multi-palette-clear.gif`, `src/test/resources/gif/multi-palette-clear-frame-*.png`
  - Pre-commit: `./gradlew test --tests "*GifDecoder*"`

- [ ] 4. Full CI Build + Test

  **What to do**:
  - Run `./gradlew build` → BUILD SUCCESSFUL
  - Capture CI run ID
  - Capture test counts: `grep -h '<testsuite ' build/test-results/test/*.xml | sed -E 's/.*tests="([^"]+)".*/\1/' | awk '{sum+=$1} END {print sum}'`
  - Verify 0 failures, 0 errors

  **Must NOT do**:
  - Skip any test
  - Modify build.gradle

  **Recommended Agent Profile**:
  - **Category**: `bullet-time` (trivial CI verification)
    - Reason: Single command execution, result capture
  - **Skills**: [`git-master`]
    - `git-master`: CI run ID capture

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 2
  - **Blocks**: Tag push
  - **Blocked By**: Task 3

  **Acceptance Criteria**:
  - [ ] `./gradlew build` → BUILD SUCCESSFUL
  - [ ] Test failures = 0, errors = 0
  - [ ] Total test count ≥ 143 (captured from XML)
  - [ ] CI run ID recorded

  **Commit**: NO (verification only)

- [ ] 5. Push Tag + Wait CI Publish

  **What to do**:
  - `git tag v0.1.0-alpha.2-mc1.21.11`
  - `git push origin v0.1.0-alpha.2-mc1.21.11`
  - Wait for GitHub Actions workflow `build.yml` to complete (publishes asset to tag)
  - Capture CI run ID and asset URL

  **Must NOT do**:
  - Force push
  - Create manual release
  - Bump version

  **Recommended Agent Profile**:
  - **Category**: `bullet-time` (git tag push + CI wait)
    - Reason: Git operations + CI monitoring
  - **Skills**: [`git-master`]
    - `git-master`: Tag push, fetch+rebase, no force push

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 2
  - **Blocks**: Deploy
  - **Blocked By**: Task 4

  **Acceptance Criteria**:
  - [ ] `git tag v0.1.0-alpha.2-mc1.21.11` → success
  - [ ] `git push origin v0.1.0-alpha.2-mc1.21.11` → success (no force)
  - [ ] GitHub Actions `build.yml` → SUCCESS (asset published to tag)
  - [ ] Asset URL captured

- [ ] 6. Jar Deploy + Evidence

  **What to do**:
  - Download jar from release asset: `curl -L -o discordify-new.jar <asset-url>`
  - Verify SHA256: `sha256sum discordify-new.jar` → matches release asset digest
  - Target dir: `/home/shadowcvrsxd/.local/share/PrismLauncher/instances/1.21.11 Base/minecraft/mods/`
  - Rename old jar: `mv discordify-*.jar discordify-*.jar.disabled.$(date +%Y%m%d-%H%M)`
  - Install new: `mv discordify-new.jar <target-dir>/discordify-0.1.0-alpha.2-mc1.21.11.jar`
  - Verify exactly one enabled jar: `find <target-dir> -maxdepth 1 -type f -name 'discordify-*.jar' | grep -v '\.disabled' | wc -l` → 1
  - Write evidence to `.omo/evidence/qa-followups/deploy-<timestamp>.txt` with: SHA256, CI run IDs, old jar name, enabled count

  **Must NOT do**:
  - Delete old jar (rename only)
  - Have more than one enabled jar
  - Skip digest verification

  **Recommended Agent Profile**:
  - **Category**: `bullet-time` (file ops + curl + verification)
    - Reason: Download, hash, rename, install — all trivial shell ops
  - **Skills**: [`git-master`]
    - `git-master`: Evidence recording

  **Parallelization**:
  - **Can Run In Parallel**: NO
  - **Parallel Group**: Wave 2 (final)
  - **Blocks**: None
  - **Blocked By**: Task 5

  **Acceptance Criteria**:
  - [ ] `sha256sum <installed-jar>` = release asset digest
  - [ ] `find <mods-dir> -maxdepth 1 -type f -name 'discordify-*.jar' | grep -v '\.disabled' | wc -l` → 1
  - [ ] Old jar exists as `.disabled.<timestamp>`
  - [ ] Evidence file written with all required fields
  - [ ] Residual uncertainty recorded: "root cause unproven; user retest of jar 9191f61 pending; three unmeasured fixes stacked"

---

## Commit Strategy

| After Task | Message | Files | Verification |
|------------|---------|-------|--------------|
| 1 | `refactor(gif): lazy OkHttpClient init off client thread` | ResourceDownloader.java, ResourceDownloaderTest.java | `./gradlew test --tests "*ResourceDownloader*"` |
| 2 | `refactor(gif): defer first texture upload to advance()` | GifPlayer.java, GifPlayerTest.java | `./gradlew test --tests "*GifPlayer*"` |
| 3 | `refactor(gif): LZW slot array reuse + multi-palette CLEAR behavioral test` | DhyanGifDecoder.java, GifDecoderTest.java, test resources | `./gradlew test --tests "*GifDecoder*"` |
| 4-6 | (no commits — verification + deploy) | — | CI run IDs, SHA256, jar count |

**Single GREEN commit** containing Tasks 1-3 (amended or squashed locally before push). Merge commit only — no squash.

---

## Success Criteria

### Verification Commands
```bash
# Fix A source guard
grep -n "new OkHttpClient.Builder" src/main/java/com/discordify/gif/ResourceDownloader.java
# Expected: ONLY in buildClient() method

# Fix B source guard
grep -n "uploadFrame" src/main/java/com/discordify/gif/GifPlayer.java
# Expected: ONLY in uploadFrame() method and advance() — NOT in constructor

# Fix C source guard
grep -n "new int\[prevVals.length" src/main/java/com/discordify/gif/DhyanGifDecoder.java
# Expected: 0 matches

# Full build
./gradlew build
# Expected: BUILD SUCCESSFUL, 0 failures

# Jar deploy
sha256sum <mods-dir>/discordify-0.1.0-alpha.2-mc1.21.11.jar
# Expected: matches release asset digest
find <mods-dir> -maxdepth 1 -type f -name 'discordify-*.jar' | grep -v '\.disabled' | wc -l
# Expected: 1
```

### Final Checklist
- [ ] All three RED guards written and passing
- [ ] All 143+ existing tests pass
- [ ] Behavioral multi-palette+CLEAR test passes
- [ ] SSRF config unchanged (7 builder options)
- [ ] KLIPY_KEY never printed
- [ ] safeUrl redaction preserved
- [ ] Single GREEN commit, merge commit only
- [ ] CI green, tag pushed, asset published
- [ ] Jar deployed, digest verified, old jar renamed, one enabled jar
- [ ] Residual uncertainty recorded in evidence
- [x] Ledger updated via plan_*/task_* tools

---

## Residual Uncertainty (MANDATORY DISCLOSURE)

> **Root cause of ~300 ms freeze is NOT PROVEN.** Three independent static fixes applied without measurement:
> - Fix A: OkHttp client construction cost on client thread (Trace A #1, Trace B #2) — unmeasured
> - Fix B: First GPU texture creation + upload cost on client thread (Trace B #1, Trace A #2/3) — unmeasured
> - Fix C: LZW per-code allocation + GC pressure (Trace A #4) — unmeasured
>
> Prior evidence `.omo/evidence/qa-fixes/freeze-spike.txt` demands measurement before claiming fix; user overrode.
> User has NOT retested previous jar 9191f61 (installed, evidence `.omo/evidence/qa-followups/user-retest.txt` = PENDING).
>
> If freeze persists after this plan, a separate measurement plan is required (JFR/nanoTime instrumentation).
> User visual retest of deployed jar is the ONLY effectiveness check — recorded as input, never a code gate.

---

## Seraph Handoff

### Seraph Handoff
- **Goal**: Fix ~300 ms whole-client freeze before GIF renders via three targeted static fixes
- **Key Discussions**: User chose targeted fix over measurement; prior bundle 9191f61 CI green but unretested; two trinity traces confirm three sync client-thread costs
- **Research Findings**: Fix A lazy OkHttp off client thread; Fix B defer first upload to advance(); Fix C LZW slot reuse; CodeTable.init/clear don't clear array contents; tag points at 3c8b141 not HEAD
- **Gaps caught**:
  - Missed questions: user hasn't retested last jar; no code-only proof freeze gone; three fixes may be scope creep → addressed: single plan, residual uncertainty recorded, user retest as input only
  - Guardrails: all G1-G11 enforced in plan
  - Scope-creep locks: no JFR, no frame cap, no deferred upload beyond B, no docs, no version change
  - Assumptions needing validation: lazy init removes stall; LZW reuse reduces GC; SSRF unchanged; deferred upload no blank frame → all recorded as unverified
  - Acceptance gaps: RED/GREEN CI required; user visual retest input only; residual uncertainty recorded
  - Edge cases: lazy getter thread-safe (4 threads); needsUpload uploads once before delay; LZW 4096 limit silent drop; beforePx unchanged; disposal-3 works
- **Resolutions**: three fixes in one plan; behavioral test for LZW; single GREEN commit; direct mode deploy; residual uncertainty explicit
- **Test Strategy Decision**: infra YES; TDD; Agent-Executed QA ALWAYS; user visual QA as input only
- **Ledger pointer**: progress tracked at `.matrixx/evidence/discordify-freeze-targeted/progress.md` via plan_*/task_* tools only
- **SHIP pattern**: direct mode, no PR, CI green before push, explicit identity, merge commit only (no squash)

<!-- plan-persister: {"id":"discordify-freeze-targeted","updatedAt":"2026-12-08T10:14:06.177Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":6,"todoCompleted":0,"gitHead":{"sha":"679c5d99757f807bc5d4aa9a5f4b35cb7f69b3e1","detached":false,"branch":"master"}} -->
