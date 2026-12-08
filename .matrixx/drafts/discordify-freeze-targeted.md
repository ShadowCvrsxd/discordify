# Draft: discordify freeze — targeted fix

## Requirements (confirmed)
- User: "надо фриз фиксить" — freeze must be fixed.
- Retest after last jar (9191f61): NOT done yet.
- Approach: targeted fix from static trace, NO measurement (user chose "Сразу точечный фикс").
- Separate plan (prior decision: no fallback inside qa-followups).

## Technical Decisions
- Previous speculative bundle (9191f61): removed prevPx, reused CodeTable, raster upload instead of getRGB — committed, CI 143 tests green, jar installed. Pixel semantics preserved (agent harness). Freeze effect UNKNOWN (no retest).
- No JFR/nanoTime instrumentation in this plan.
- No frame cap / deferred first upload unless chosen as the targeted fix itself.

## Research Findings
- Pending trinity sync-path trace (ses_db9d0d945ffekhoYM94l0Dx2OQ).
- Earlier trace: ~300 ms whole-client freeze before first GIF render; no proven root cause.

## Open Questions
- Which synchronous client-thread operation causes the stall? (trinity pending)
- Does the user need to retest 9191f61 first to avoid fixing an already-fixed issue?

## Scope Boundaries
- IN: one targeted fix with RED/GREEN CI, jar deploy, evidence.
- EXCLUDE: JFR instrumentation, docs, version bump, manual release, key material, local Gradle.

## Research Findings (trinity, verified)
- Client-thread sync path: `ChatComponentMixin.stripResources:75` calls `EmbedManager.shouldKeepPending` -> JVM class-inits `EmbedManager` -> field init `new ResourceDownloader()` at `EmbedManager.java:89` -> `ResourceDownloader.java:70-78` builds OkHttp client ON CLIENT THREAD, once per session, before any GIF renders.
- `httpClient` is used ONLY at `ResourceDownloader.exchange:352`, which runs on the download pool (off-thread). Lazy init there is safe and moves the cost off the client thread.
- Decode completion `new GifPlayer(frames)` at `EmbedManager.java:326` runs via `Minecraft.execute` on client thread; `GifPlayer` ctor creates DynamicTexture, direct IntBuffer, registers, uploads frame 0.
- GC suspect NOT fixed by prior bundle: `DhyanGifDecoder.java:296` allocates `new int[prevVals.length+1]` per LZW code; `CodeTable.table[4096][]` slots are overwritten on reuse but fresh arrays are still allocated every time. ~500k arrays/120 frames -> STW GC freezes whole client.
- Prior bundle touched :251 (CodeTable field), :355 (beforePx), GifPlayer raster loop — did NOT touch :296.
- Selection: target both #1 (lazy OkHttp off client thread) and #4 (reuse LZW table arrays) — both small, both high-confidence static causes, neither measured.

## Resolutions
- No measurement per user choice; residual uncertainty must be stated in plan and evidence.
- No retest of previous jar yet; user insisted on targeted fix anyway.

## Synthesis of two trinity traces
- Both agree: network I/O + GIF decode run on daemon pools, NOT client thread.
- Trace A ranks: #1 OkHttp client construction on class init (10-100ms), #2 new GifPlayer, #3 GPU upload, #4 LZW per-code arrays -> STW GC.
- Trace B ranks: #1 GPU texture creation + first upload (5-30ms typical; cold path 100-500ms), #2 OkHttp class init, #4 recurring 20fps upload.
- Decision: three small behavior-preserving fixes in one plan:
  A. Lazy OkHttp client init inside exchange() (download pool), SSRF gate unchanged.
  B. Defer first texture upload from constructor into advance() first call (render thread), so the GPU cold path happens in draw() not the decode-completion callback.
  C. Reuse CodeTable.table slot arrays at DhyanGifDecoder.java:296 instead of new int[] per LZW code.
- Root cause remains UNPROVEN; user retest is the only effectiveness check. If lag persists -> separate plan with measurement (prior agreement).
