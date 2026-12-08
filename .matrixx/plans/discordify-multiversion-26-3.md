---
status: pending
revision: 1
---
# Discordify: Minecraft 26.3 branch + dual-version JAR releases

## TL;DR
> **Quick Summary**: Create a `1.21.11` maintenance branch from current master, open a new `26.3` branch as the GitHub default, make the build emit one codebase for both MC versions, and publish one release with two version-suffixed JAR assets.
>
> **Deliverables**:
> - Branches `1.21.11` (existing code, untouched CI) and `26.3` (default, multi-version build)
> - `versions/1.21.11.properties` + `versions/26.3.properties` consumed by `build.gradle`
> - Per-version resource/source-set variants (mixin targets differ on 26.3)
> - CI matrix building both targets; single publisher attaching both JARs to tag `v0.1.0-alpha.2`
>
> **Estimated Effort**: Large (2-3h CI-verified)
> **Parallel Execution**: YES - 4 waves, 11 tasks
> **Critical Path**: T1 → T2 → T3 → T7 → T10

---

## Context

### Original Request
"хуйни новую ветку для 26.3 версии и сделай её основной 1.21.11 ветку не забрасывай, в релизы также добавь чтобы jar для обоих версий были"

### Interview Summary
- **26.3 meaning**: Minecraft 26.3 (not mod version). Mod version stays `0.1.0-alpha.2`.
- **Branch layout**: master becomes `1.21.11`; new `26.3` branch from it becomes GitHub default; 1.21.11 line preserved.
- **Build**: ONE codebase, version-specific resources/source sets. No duplicated logic.
- **Release**: ONE tag with two JAR assets.
- **Zero local Gradle**: user explicitly forbade local builds. ALL verification is CI-only via GitHub Actions run IDs.

### Research Findings
- 26.3 = real stable MC id, UNOBFUSCATED. Needs Java 25, Loader `0.20.1`, FAPI `0.169.0+26.3`, NO mappings, plugin `net.fabricmc:fabric-loom`.
- 1.21.11 = obfuscated. Repo ACTUALLY uses `fabric-loom 1.14-SNAPSHOT` + `loom.officialMojangMappings()`, Java 21, Loader `0.18.1`, FAPI `0.141.6+1.21.11` (NOT Yarn/remap plugin - Seraph correction applied).
- 26.x renames: `GuiGraphics`→`GuiGraphicsExtractor`, `Identifier` package moves, `addMessage` gains `GuiMessageSource`, `GuiMessage` moves package, `render`→`extractRenderState`, Fabric API event renames.
- Hotspots: `ChatComponentMixin` (11 @Shadow, 2 addMessage overloads, `method_75802`, `priority=1001`), `ChatLineMixin` (`ChatComponent$1`), `GifPlayer` texture API, `EmbedManager` `RenderPipelines.blit`, `ResourceDetector` Component tree.
- `build.gradle` hardcodes MC/FAPI and does NOT read `gradle.properties` - parameterize first.
- `build.yml` publishes on push to `master` with `softprops/action-gh-release@v2`, hardcoded tag - must become tag-triggered single publisher.
- Reference OSS skeleton: `rustybusgaming/LocalizedWeather` (`-Pmc=`, `versions/<mc>.properties`, split source sets).

### Seraph Review
- Corrected false premises about Yarn/remap plugin and tag-triggered release workflow (verified against files).
- Flagged: existing tag `v0.1.0-alpha.2-mc1.21.11` already carries an asset; mutating it is destructive.
- Flagged: `ResourceContractTest:17-18` forbids `GuiGraphicsExtractor`/`ResourceLocation` - 26.3 needs narrow per-version exceptions, NOT removal of guards.
- Flagged: no `dev` branch exists - SHIP "PR to dev" cannot apply; direct push to chosen branches is the working pattern.
- Flagged: untracked `.matrixx/`, `.opencode/`, `logs/` must never be swept by `git add -A`.

## Work Objectives
### Core Objective
Both Minecraft versions build from one codebase and both JARs land in one GitHub release, while the existing 1.21.11 line stays green and the new 26.3 line becomes primary.

### Concrete Deliverables
- Branch refs `1.21.11` and `26.3` on origin; GitHub default branch = `26.3`
- `versions/1.21.11.properties`, `versions/26.3.properties`
- Property-driven `build.gradle`, `settings.gradle` toolchain resolver
- `src/v26/resources/fabric.mod.json`, `src/v26/resources/discordify.mixins.json`, `src/v26/java/...` mixin variants
- Updated `.github/workflows/build.yml` with matrix + one publisher
- Release `v0.1.0-alpha.2` with assets `discordify-0.1.0-alpha.2-mc1.21.11.jar` and `discordify-0.1.0-alpha.2-mc26.3.jar`

### Definition of Done
- [ ] `gh api repos/ShadowCvrsxd/discordify --jq .default_branch` → `26.3`
- [ ] `git ls-remote --heads origin 1.21.11 26.3` → both refs present
- [ ] Latest CI on both branches → `success` with zero test failures
- [ ] Release `v0.1.0-alpha.2` asset list → exactly the two agreed filenames
- [ ] `unzip -p <jar> fabric.mod.json` → correct `minecraft` range per target

### Must Have
- 1.21.11 branch and its existing CI untouched and green
- Mod version `0.1.0-alpha.2` unchanged in both JARs
- SSRF chain, safeUrl redaction, `MIN_VISIBLE_LINES=3`, klipy WARN behavior preserved
- Explicit git identity, fetch+rebase, no force-push, explicit file staging

### Must NOT Have (Guardrails)
- No fix for the known Fix C LZW GIF-noise bug (separate concern, not requested here)
- No mod version bump, no Modrinth/CurseForge, no deletion of existing tags/releases
- No local `./gradlew` anywhere in this plan
- No weakening of `ResourceContractTest` guards for the 1.21.11 line
- No `master` deletion without explicit user approval (gated in T11)

---

## Global Constraints
### Invariants
- One Java source of truth; version differences live in `versions/*.properties` and `src/v26/**` overlays only.
- CI run ID is the only build/test evidence accepted.
- Every acceptance criterion is agent-executable; zero human interaction.

### Guardrails
- Never print/copy the KLIPY key (`ResourceDownloader.java:48`).
- Preserve SSRF chain (dns guard, redirect false, timeouts, retry false).
- Untracked `.matrixx/`, `.opencode/`, `logs/` are never staged.
- Existing release `v0.1.0-alpha.2-mc1.21.11` stays intact; new assets go to NEW tag `v0.1.0-alpha.2`.

### Scope Boundaries
- IN: branch topology, build parameterization, 26.3 source/resource overlays, CI matrix, dual-asset release.
- OUT: GIF decode bug, mod version bump, other platforms, 1.21.11 refactor, master deletion.

## Verification Strategy
### Test Decision
- Infrastructure exists: YES (JUnit 5, Gradle, 148 tests)
- Automated tests: TDD (RED→GREEN), each phase proven in CI on a task branch, never locally
- Framework: JUnit 5, `./gradlew build -Pmc=<target>` executed by GitHub Actions only
- Agent-Executed QA: ALWAYS (gh api / git ls-remote / curl / unzip), happy path AND negative case per task

### If TDD Enabled
1. RED: write failing guard test on a task branch, push, capture CI run ID showing failure.
2. GREEN: implement minimum code, push, capture CI run ID showing success.
3. REFACTOR: keep CI green; merge task branch into `26.3` via merge commit.
Evidence path per task: `.matrixx/evidence/discordify-multiversion-26-3/t{N}-{scenario}.txt`.

### Agent-Executed QA Scenarios (MANDATORY - ALL tasks)
Every task below carries named happy-path AND negative scenarios with exact commands, asserted outputs, and evidence paths. No scenario asks a human to confirm anything.

---

## Execution Strategy
### Parallel Execution Waves
```
Wave 1: T1 branches | T2 version property contract
Wave 2: T3 build parameterization | T4 per-version resources | T5 toolchain CI spike
Wave 3: T6 test parameterization | T7 26.3 mixin overlays | T8 26.3 API adaptations | T9 CI matrix + publisher
Wave 4: T10 integration + release verification | T11 branch finalization (gated)
Critical path: T1 → T2 → T3 → T7 → T10
```

### Dependency Matrix
| Task | Depends On | Blocks | Parallel With |
|---|---|---|---|
| T1 | none | T10,T11 | T2 |
| T2 | none | T3,T4,T5,T6,T7,T8,T9 | T1 |
| T3 | T2 | T6,T7,T8,T9 | T4,T5 |
| T4 | T2 | T6,T7,T8 | T3,T5 |
| T5 | T2 | T7,T8 | T3,T4 |
| T6 | T2,T3,T4 | T9 | T7,T8 |
| T7 | T3,T4,T5 | T10 | T6,T8 |
| T8 | T3,T4,T5 | T10 | T6,T7 |
| T9 | T3,T6 | T10 | T7,T8 |
| T10 | T7,T8,T9 | T11 | none |
| T11 | T1,T10 | none | none |

### Agent Dispatch Summary
| Wave | Tasks | Recommended Agents |
|---|---|---|
| 1 | T1,T2 | mouse-source (git), oracle (contract) |
| 2 | T3,T4,T5 | mouse-source, mouse-source, mouse-source |
| 3 | T6,T7,T8,T9 | mouse-source x4 |
| 4 | T10,T11 | mouse-the-one, mouse-bullet-time |

---

## Review Focus

### Reviewer Checklist
- Both MC targets build from one codebase with no duplicated Java logic.
- MC 1.21.11 branch, its CI, its mixins and its existing release remain unchanged and green.
- 26.3 branch is GitHub default; both branches have refs on origin.
- Release has exactly one publisher, one tag, and two version-suffixed assets.
- No local Gradle run; every claim backed by a CI run ID or gh api/unzip output.
- Guard tests (SsrfDnsTest, ResourceContractTest) present in a green CI run.

### Blocker Criteria
- Any local build task runs.
- Any force-push, squash merge, `git add -A`, or deletion of an existing tag/release.
- 1.21.11 CI red after any change.
- Missing second release asset or duplicate publisher.

### Evidence Required
- CI run IDs for both `-Pmc=` legs with zero test failures.
- `gh api` outputs for default branch, branch refs, and release asset names.
- `unzip -p` outputs for fabric.mod.json and MANIFEST.MF from both JARs.

## TODOs

- [ ] 1. Branch topology (create refs, retarget default; do NOT delete master)
  **What to do**: From current master @ 679c5d9 create `1.21.11`, then create `26.3` from it. Set GitHub default to `26.3` via `gh api -X PATCH repos/ShadowCvrsxd/discordify -f default_branch=26.3`. Keep `master` ref intact.
  **Must NOT do**: delete/rename master on remote, force-push, `git add -A`.
  **Recommended Agent Profile**: category `bullet-time` (atomic git ops); skills `git-master` (branch/default-branch conventions). Omitted: `tdd-enforcer` (no code).
  **Parallelization**: Wave 1, parallel with T2. Blocks T10,T11. Blocked by none.
  **References**: `git branch -avv` / `gh api repos/ShadowCvrsxd/discordify --jq .default_branch` - verified current state: only master, default master.
  **Consumes**: none.
  **Produces**: `origin/1.21.11`, `origin/26.3`, default_branch=26.3 → consumed by ALL tasks.
  **Acceptance Criteria**:
  - [ ] `git ls-remote --heads origin 1.21.11 26.3` shows both SHAs equal to 679c5d9
  - [ ] `gh api repos/ShadowCvrsxd/discordify --jq .default_branch` → `26.3`
  - [ ] `git ls-remote --heads origin master` still resolves
  **Agent-Executed QA Scenarios**:
  `Happy - refs created`: tool Bash; steps: create both branches, push, run the two asserted commands; expected: both refs present, default=26.3; evidence: `.matrixx/evidence/discordify-multiversion-26-3/t1-refs.txt`.
  `Negative - no extra branch`: tool Bash; steps: `git ls-remote --heads origin | wc -l`; expected: exactly 3 (master, 1.21.11, 26.3); evidence: `t1-negative.txt`.
  **Commit**: NO (branch ops only).

- [ ] 2. Version property contract (shared config for every later task)
  **What to do**: Add `versions/1.21.11.properties` (minecraft_version=1.21.11, loom_plugin=fabric-loom, loom_version=1.14-SNAPSHOT, use_mappings=true, java_release=21, loader_version=0.18.1, fabric_api_version=0.141.6+1.21.11, minecraft_dependency=~1.21.11, jar_suffix=-mc1.21.11) and `versions/26.3.properties` (minecraft_version=26.3, loom_plugin=net.fabricmc.fabric-loom, loom_version=1.19-SNAPSHOT, use_mappings=false, java_release=25, loader_version=0.20.1, fabric_api_version=0.169.0+26.3, minecraft_dependency=~26.3, jar_suffix=-mc26.3). Write a RED guard test asserting both files parse and expose all nine keys.
  **Must NOT do**: change mod version, touch `build.gradle` (T3 owns it).
  **Recommended Agent Profile**: category `source` (config contract); skills `tdd-enforcer` (RED guard first). Omitted: `construct` (no UI).
  **Parallelization**: Wave 1, parallel with T1. Blocks T3-T9.
  **References**: `gradle.properties:1-4` - current keys but unconsumed; `build.gradle:2,21-25` - actual literals to migrate.
  **Consumes**: none.
  **Produces**: two property files + guard test → consumed by T3,T4,T5,T6,T7,T8,T9.
  **Acceptance Criteria**:
  - [ ] both files exist with all nine keys, no blank values
  - [ ] CI RED run ID captured before adding files; GREEN run ID after
  **Agent-Executed QA Scenarios**:
  `Happy - keys parse`: tool Bash+CI; steps: push RED, then GREEN; assert GREEN conclusion=success; evidence `t2-green.txt`.
  `Negative - missing key`: tool Bash; steps: temporarily delete one key in a scratch copy, run guard; expected: fail with key name; evidence `t2-negative.txt`.
  **Commit**: YES, `build(config): add per-MC-version property contract`, files: `versions/*.properties`, `src/test/java/.../VersionPropertyTest.java`.

- [ ] 3. Parameterize build.gradle and settings.gradle
  **What to do**: Read `versions/<mc>.properties` with `-Pmc=` (default from `gradle.properties`), select Loom plugin via `apply plugin:` from both plugin ids declared `apply false`, drop `mappings` line when `use_mappings=false`, switch `modImplementation`→`implementation` for loader/FAPI on 26.3, set toolchain to `java_release`, set jar archive base name with `jar_suffix`. Add Foojay toolchain resolver to `settings.gradle`. Keep `remapJar` behavior equivalent for 1.21.11.
  **Must NOT do**: change bundled `include(...)` dependency set, change mod version.
  **Recommended Agent Profile**: category `source` (Gradle build logic); skills `tdd-enforcer`. Omitted: `security-core` (no auth change).
  **Parallelization**: Wave 2, parallel with T4,T5. Consumes T2. Blocks T6,T7,T8,T9.
  **References**: `build.gradle:1-30,59-67` - exact literals; LocalizedWeather `build.gradle` - proven `-Pmc=` skeleton (external).
  **Consumes**: T2 → `versions/*.properties` (nine keys).
  **Produces**: property-driven build → consumed by T6,T7,T8,T9.
  **Acceptance Criteria**:
  - [ ] CI `./gradlew build -Pmc=1.21.11` → success, produces `discordify-0.1.0-alpha.2-mc1.21.11.jar`
  - [ ] CI `./gradlew tasks -Pmc=26.3` → configuration succeeds (full build may fail until T7/T8 land; document as expected RED)
  **Agent-Executed QA Scenarios**:
  `Happy - 1.21.11 build`: tool CI; steps: run both gradle commands on 26.3 branch; assert conclusion=success; evidence `t3-green.txt`.
  `Negative - bad mc value`: tool CI; steps: `-Pmc=9.9.9`; expected: configuration failure naming missing property file; evidence `t3-negative.txt`.
  **Commit**: YES, `build(multiversion): parameterize build from versions/*.properties`.

- [ ] 4. Per-version resources (fabric.mod.json + mixin config)
  **What to do**: Add `src/v26/resources/fabric.mod.json` (minecraft `~26.3`, loader `>=0.20.1`, same mod id/version) and `src/v26/resources/discordify.mixins.json` (JAVA_25 compatibility level, 26.3 target names once T7 resolves them). Wire resource overlays in T3 build so v26 resources replace main ones for the 26.3 target only.
  **Must NOT do**: edit `src/main/resources/fabric.mod.json` (1.21.11 line must stay green).
  **Recommended Agent Profile**: category `source`; skills `tdd-enforcer`. Omitted: `construct`.
  **Parallelization**: Wave 2 with T3,T5. Consumes T2. Blocks T6,T7,T8.
  **References**: `src/main/resources/fabric.mod.json:4,19-21`; `src/main/resources/discordify.mixins.json:4`.
  **Consumes**: T2 → `minecraft_dependency`, `java_release`, `loader_version`.
  **Produces**: v26 resource overlays → consumed by T6,T7,T8.
  **Acceptance Criteria**:
  - [ ] `unzip -p <mc1263.jar> fabric.mod.json | grep minecraft` → `~26.3`
  - [ ] `unzip -p <mc12111.jar> fabric.mod.json | grep minecraft` → `~1.21.11` (unchanged)
  **Agent-Executed QA Scenarios**:
  `Happy - per-jar ranges`: tool Bash+CI; steps: download both artifacts, unzip -p each; assert exact strings; evidence `t4-green.txt`.
  `Negative - no cross-contamination`: tool Bash; steps: assert main resource file still has `~1.21.11`; expected: yes; evidence `t4-negative.txt`.
  **Commit**: YES, `resources(multiversion): add 26.3 mod + mixin configs`.

- [ ] 5. Toolchain CI spike (validate UNVERIFIED claims before porting)
  **What to do**: In CI only, add a temporary matrix job that runs `./gradlew build -Pmc=26.3` with `actions/setup-java` providing both 21 and 25 and confirm: FAPI `0.169.0+26.3` resolves, Loom plugin id applies, Java 25 toolchain provisions. Record run ID. If it fails, switch loom_version to `1.17-SNAPSHOT` and retry once, then report unresolved blockers under plan heading `Unresolved Toolchain Blockers` rather than guessing.
  **Must NOT do**: run gradle locally; change 1.21.11 build.
  **Recommended Agent Profile**: category `rabbit-hole` (unverified toolchain); skills `tdd-enforcer`. Omitted: `sentinel`.
  **Parallelization**: Wave 2 with T3,T4. Consumes T2. Blocks T7,T8.
  **References**: `build.yml:16` (java-version 21 today); operator research (maven metadata verified for FAPI/loader).
  **Consumes**: T2 → `loom_version`, `java_release`, `fabric_api_version`.
  **Produces**: validated toolchain IDs → consumed by T7,T8.
  **Acceptance Criteria**:
  - [ ] CI run ID with `-Pmc=26.3` configuration success recorded
  - [ ] Resolved FAPI/loader versions printed in CI log
  **Agent-Executed QA Scenarios**:
  `Happy - toolchain resolves`: tool CI; steps: matrix job, assert conclusion=success; evidence `t5-green.txt`.
  `Negative - Java 25 missing`: tool CI; steps: drop Java 25 from setup-java; expected: toolchain error; evidence `t5-negative.txt`.
  **Commit**: NO (spike job folded into T9 workflow).

- [ ] 6. Parameterize version-coupled tests
  **What to do**: Update `ReleaseConfigTest.java:27,30-32` to expect tag `v0.1.0-alpha.2` and two asset names; keep `@v2` assertion only for 1.21.11 branch, add `@v3` expectation for 26.3 branch. Update `ResourceContractTest.java:17-18,37` so forbidden API list and JAVA_21 assertion apply to 1.21.11 only, with narrow `src/v26/java` scope for 26.3. Update `MixinConfigTest.java:18-20`, `ChatCompatibilityTest.java:22,109`, `ChatComponentMixinGuardTest.java:33,47` to read expected target strings from the active version property file instead of hardcoded 1.21.11 literals.
  **Must NOT do**: delete or weaken any guard for the 1.21.11 line.
  **Recommended Agent Profile**: category `source`; skills `tdd-enforcer`, `quality-gate`. Omitted: `construct`.
  **Parallelization**: Wave 3 with T7,T8,T9. Consumes T2,T3,T4. Blocks T9.
  **References**: `ReleaseConfigTest.java:27,30-32`; `ResourceContractTest.java:15-18,37`; `MixinConfigTest.java:18-20`.
  **Consumes**: T2 → version keys; T3 → `-Pmc=` switch; T4 → resource overlays.
  **Produces**: version-aware guards → consumed by T9.
  **Acceptance Criteria**:
  - [ ] CI `-Pmc=1.21.11` → all 148 tests pass
  - [ ] CI `-Pmc=26.3` → guard tests pass with 26.3 expectations
  **Agent-Executed QA Scenarios**:
  `Happy - both variants green`: tool CI; steps: run both matrix legs; assert conclusions; evidence `t6-green.txt`.
  `Negative - stale hardcoded tag`: tool CI; steps: revert ReleaseConfigTest to old tag; expected: RED failure naming tag; evidence `t6-negative.txt`.
  **Commit**: YES, `test(multiversion): version-aware release and contract guards`.

- [ ] 7. 26.3 mixin source overlays
  **What to do**: Add `src/v26/java/com/discordify/mixin/ChatComponentMixin.java` and `ChatLineMixin.java` variants with 26.3 descriptors (addMessage with GuiMessageSource, `extractRenderState`, `GuiGraphicsExtractor`, new GuiMessage package), while T3 build excludes the `src/main/java` originals for the 26.3 target only. Keep `priority=1001` and the chatpatches cooperation contract. Preserve all freeze behavior (async drain, deferred hide, viewport reserve).
  **Must NOT do**: change the 1.21.11 mixin files; do not break `method_75802` guard on 1.21.11.
  **Recommended Agent Profile**: category `glitch` (version-fragile mixins); skills `tdd-enforcer`, `quality-gate`. Omitted: `construct`.
  **Parallelization**: Wave 3 with T6,T8,T9. Consumes T3,T4,T5. Blocks T10.
  **References**: `ChatComponentMixin.java:30-46,56-84,113-134,138-151,192-210`; `ChatLineMixin.java:11,13,21`; ChatPatches 26.x mixin example (external).
  **Consumes**: T3 → excluded-source mechanism; T4 → v26 mixin config; T5 → validated toolchain.
  **Produces**: v26 mixin variants → consumed by T10.
  **Acceptance Criteria**:
  - [ ] CI `-Pmc=26.3` compiles and all tests pass
  - [ ] CI `-Pmc=1.21.11` remains green with original mixins
  **Agent-Executed QA Scenarios**:
  `Happy - 26.3 mixins compile`: tool CI; steps: build 26.3 leg; assert success; evidence `t7-green.txt`.
  `Negative - wrong descriptor`: tool CI; steps: use 1.21.11 addMessage descriptor in v26 overlay; expected: mixin apply/compile failure; evidence `t7-negative.txt`.
  **Commit**: YES, `mixins(26.3): add version-specific ChatComponent and ChatLine overlays`.

- [ ] 8. 26.3 API adaptations (render, texture, Component)
  **What to do**: Add `src/v26/java` overlays for `EmbedManager` (`RenderPipelines.GUI_TEXTURED` blit signatures, window API, `GuiGraphicsExtractor` fill), `GifPlayer` (`Identifier` package, `DynamicTexture`/native buffer, ARGB), `ResourceDetector` (`Component` tree APIs) only where 26.3 differs. T3 build excludes corresponding main files for the 26.3 target.
  **Must NOT do**: change the 1.21.11 implementations; do not touch the GIF decode logic (Fix C bug out of scope).
  **Recommended Agent Profile**: category `glitch`; skills `tdd-enforcer`. Omitted: `security-core`.
  **Parallelization**: Wave 3 with T6,T7,T9. Consumes T3,T4,T5. Blocks T10.
  **References**: `EmbedManager.java:20-27,335,354,360,492`; `GifPlayer.java:43-48,100,108,128`; `ResourceDetector.java:172,196-204,218,236`.
  **Consumes**: T3 → build overlay; T4 → resource ranges; T5 → toolchain.
  **Produces**: v26 API overlays → consumed by T10.
  **Acceptance Criteria**:
  - [ ] CI both legs green
  - [ ] 26.3 JAR manifest `Fabric-Mod-Version: 0.1.0-alpha.2`
  **Agent-Executed QA Scenarios**:
  `Happy - texture + render compile`: tool CI; steps: build 26.3; assert success; evidence `t8-green.txt`.
  `Negative - forbidden API on 1.21.11`: tool CI; steps: import `GuiGraphicsExtractor` into main source; expected: ResourceContractTest RED; evidence `t8-negative.txt`.
  **Commit**: YES, `api(26.3): add version-specific render and texture overlays`.

- [ ] 9. CI matrix + single dual-asset publisher
  **What to do**: Replace the master-push publisher in `.github/workflows/build.yml` with: build job matrix over `1.21.11,26.3` using `-Pmc=`, distinct artifact names `jar-<mc>`, `if-no-files-found: error`; separate publish job `needs: build`, gated `if: startsWith(github.ref, refs/tags/v)`, `actions/download-artifact` with `pattern: jar-*, merge-multiple: true`, one `softprops/action-gh-release@v3` with `files: release/*.jar`, `fail_on_unmatched_files: true`, `concurrency: { group: publish-release-${{ github.ref }}, cancel-in-progress: false }`. Tag = `v0.1.0-alpha.2`.
  **Must NOT do**: add a second publisher; keep the old master-push publish step; reuse tag `v0.1.0-alpha.2-mc1.21.11`.
  **Recommended Agent Profile**: category `source`; skills `git-master`, `quality-gate`. Omitted: `sentinel`.
  **Parallelization**: Wave 3 with T6,T7,T8. Consumes T3,T6. Blocks T10.
  **References**: `.github/workflows/build.yml:3,19,25-35`; `ReleaseConfigTest.java:27,30-32`.
  **Consumes**: T3 → `-Pmc=` build; T6 → updated release guards.
  **Produces**: dual-asset release workflow → consumed by T10.
  **Acceptance Criteria**:
  - [ ] `grep -c softprops/action-gh-release .github/workflows/*.yml` → 1
  - [ ] Tag push produces CI run with both jars in release assets
  **Agent-Executed QA Scenarios**:
  `Happy - one release two assets`: tool CI+gh api; steps: push tag, assert run success, assert asset list; evidence `t9-green.txt`.
  `Negative - duplicate publisher`: tool Bash; steps: grep workflow for second publisher; expected: count 1; evidence `t9-negative.txt`.
  **Commit**: YES, `ci(multiversion): matrix build and single dual-asset publisher`.

- [ ] 10. Integration verification and release publication
  **What to do**: Merge task branches into `26.3` via merge commits, create/push tag `v0.1.0-alpha.2`, wait for CI, verify default branch, both branch CI runs, both JAR contents, release asset names, and guard-test presence in the green run. Capture every command output as evidence.
  **Must NOT do**: squash merge, force-push, mutate existing releases, stage untracked directories.
  **Recommended Agent Profile**: category `the-one` (verification); skills `quality-gate`, `git-master`. Omitted: `construct`.
  **Parallelization**: Wave 4, after T7,T8,T9. Blocks T11.
  **References**: Success Criteria commands below.
  **Consumes**: T7 → v26 mixins; T8 → v26 API; T9 → release workflow.
  **Produces**: verified dual-asset release + green CI evidence → consumed by T11 and SHIP.
  **Acceptance Criteria**:
  - [ ] every Success Criteria command below passes
  - [ ] CI test-summary XML shows zero failures on both branches
  **Agent-Executed QA Scenarios**:
  `Happy - full verification`: tool Bash+gh; steps: run all success-criteria commands; expected: exact asserted outputs; evidence `t10-green.txt`.
  `Negative - missing second asset`: tool gh api; steps: assert asset count = 2; expected failure path documented; evidence `t10-negative.txt`.
  
  **Commit**: merge commits only.

- [ ] 11. Branch finalization (GATED - requires explicit user approval)
  **What to do**: Report final branch state. Do NOT delete remote `master` until the user explicitly approves; if approved, delete with `git push origin --delete master` only after all release checks pass. Otherwise leave `master` as an alias of the 1.21.11 line.
  **Must NOT do**: destructive deletion without explicit approval.
  **Recommended Agent Profile**: category `bullet-time`; skills `git-master`. Omitted: `tdd-enforcer`.
  **Parallelization**: Wave 4, after T1,T10.
  **References**: T1 branch state.
  **Consumes**: T1 → branch refs; T10 → verified release.
  **Produces**: final branch/release state → consumed by SHIP summary.
  **Acceptance Criteria**:
  - [ ] If not approved: `git ls-remote --heads origin master` still resolves
  - [ ] If approved: master absent and default still `26.3`
  **Agent-Executed QA Scenarios**:
  `Happy - master preserved`: tool Bash; steps: check ref; expected: present; evidence `t11-preserved.txt`.
  `Negative - irreversible action blocked`: tool Bash; steps: confirm no delete command ran without approval; expected: true; evidence `t11-negative.txt`.
  **Commit**: NO.

---

## Commit Strategy
| Task | Message | Files | Verification |
|---|---|---|---|
| T2 | `build(config): add per-MC-version property contract` | versions/*.properties, VersionPropertyTest.java | CI |
| T3 | `build(multiversion): parameterize build from versions/*.properties` | build.gradle, settings.gradle | CI |
| T4 | `resources(multiversion): add 26.3 mod + mixin configs` | src/v26/resources/** | CI |
| T6 | `test(multiversion): version-aware release and contract guards` | 5 test files | CI |
| T7 | `mixins(26.3): add version-specific overlays` | src/v26/java/mixin/** | CI |
| T8 | `api(26.3): add version-specific render/texture overlays` | src/v26/java/chat/**, gif/** | CI |
| T9 | `ci(multiversion): matrix build and single dual-asset publisher` | .github/workflows/build.yml | CI |

---

## Success Criteria
### Verification Commands (all agent-executed, zero human action)
```bash
gh api repos/ShadowCvrsxd/discordify --jq .default_branch                         # → 26.3
git ls-remote --heads origin 1.21.11 26.3                                        # → both refs
gh run list --branch 26.3 --limit 1 --json conclusion --jq ".[0].conclusion"     # → success
gh run list --branch 1.21.11 --limit 1 --json conclusion --jq ".[0].conclusion"  # → success
gh api repos/ShadowCvrsxd/discordify/releases/tags/v0.1.0-alpha.2 --jq ".assets[].name" | sort
# → discordify-0.1.0-alpha.2-mc1.21.11.jar
# → discordify-0.1.0-alpha.2-mc26.3.jar
unzip -p /tmp/mc26.3.jar fabric.mod.json | grep "minecraft"                      # → ~26.3
unzip -p /tmp/mc1.21.11.jar fabric.mod.json | grep "minecraft"                   # → ~1.21.11
unzip -p /tmp/mc26.3.jar META-INF/MANIFEST.MF | grep Fabric-Mod-Version          # → 0.1.0-alpha.2
grep -c 'softprops/action-gh-release' .github/workflows/*.yml                    # → 1
grep -h "<testsuite " build/test-results/test/*.xml                             # → 0 failures
```

### Final Checklist
- [ ] All Must Have present; all Must NOT Have absent
- [ ] Both CI legs green with zero test failures
- [ ] One release, two assets, exact filenames
- [ ] MC 1.21.11 branch and existing release untouched
- [ ] No local Gradle run anywhere (verify no shell history entries)

### Unresolved Toolchain Blockers
(filled by T5 only if `-Pmc=26.3` cannot resolve after one documented retry; never guessed.)

### Decisions Needed (not auto-resolved)
- Delete remote `master` after retarget? T11 is gated; default = keep it unless explicitly approved.
- New tag `v0.1.0-alpha.2` chosen over mutating existing `v0.1.0-alpha.2-mc1.21.11`; override if desired.
- Asset filenames `discordify-0.1.0-alpha.2-mc<target>.jar`; override if a different convention is required.

### Defaults Applied (override if needed)
- Only the 26.3 branch carries the multi-version build; 1.21.11 branch stays as-is (rationale: "do not abandon" means preserve, not refactor).
- TDD RED→GREEN proven in CI on task branches (rationale: local Gradle forbidden).
- Direct pushes to chosen branches instead of PR-to-dev (rationale: no `dev` branch exists).
- Release trigger = tag push, not branch push (rationale: one publisher, no race).

<!-- plan-persister: {"id":"discordify-multiversion-26-3","updatedAt":"2026-12-08T10:08:39.285Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":1,"todoCompleted":0} -->