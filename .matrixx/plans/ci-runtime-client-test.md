# CI: Runtime Client Test for 26.3 (Headless Minecraft Startup)

## TL;DR

> **Quick Summary**: Add a CI job that launches Fabric Minecraft 26.3 headless via Xvfb ("./gradlew runClient") and verifies @Shadow mixins apply without crashing at startup. Catches Mixin transformation failures that "./gradlew build" misses.

> **Deliverables**:
> - .github/workflows/build.yml — new runtime-client-test job
> - Xvfb setup + runClient with 120s timeout
> - Crash log artifact on failure

> **Estimated Effort**: Short
> **Parallel Execution**: NO — single sequential job
> **Critical Path**: build.yml → runtime-client-test job

---

## Context

### Original Request
User reports Minecraft 26.3 doesn't start with the mod installed. CI ("./gradlew build") is green because it only compiles Java; @Shadow methods resolve at Fabric Loader runtime. Need a CI job that actually starts the client to catch MixinTransformerError / InvalidMixinException.

### Interview Summary
- Current CI: compile + unit tests only. No runtime client launch.
- Last fix: ChatComponentMixin @Shadow isChatHidden() → isChatOpen() (inverted !this.isChatOpen()).
- Release v0.1.0-alpha.3 published with dual JARs.
- User wants CI to catch startup crashes before release.

### Seraph Review
N/A (small infra change, no Seraph consultation)

---

## Work Objectives

### Core Objective
Add a CI job that starts Minecraft 26.3 headless via Xvfb and verifies the client survives initialization (mixins apply, no crash on Options.<init> / Minecraft.<init>).

### Concrete Deliverables
1. Modified .github/workflows/build.yml with a runtime-client-test job
2. Job runs on push to 26.3 and tags v*
3. Installs xvfb, uses setup-java (Java 25)
4. Runs timeout 120 xvfb-run -a ./gradlew runClient
5. Treats exit code 124 (timeout) as success; non-zero as failure
6. Uploads logs/latest.log as artifact on failure

### Definition of Done
- [ ] Job passes on 26.3 with current (fixed) code
- [ ] Job fails if @Shadow method is intentionally broken (regression check)
- [ ] Crash logs are attached as workflow artifact on failure

### Must Have
- Java 25 toolchain (matches 26.3 matrix)
- Xvfb virtual display
- 120s hard timeout (CI shouldn't hang forever)
- Fail-fast: false (don't block other jobs)

### Must NOT Have (Guardrails)
- No local builds/tests (per project AGENTS.md Rule 1)
- No squash merges
- No changes to master branch (deleted)

---

## Global Constraints

### Invariants
- CI only; no local execution
- Target branch: 26.3

### Guardrails
- Do not touch 1.21.11 build config
- Do not add dependencies that require network beyond Gradle/Fabric

### Scope Boundaries
- IN: CI workflow changes only
- OUT: Java source changes, Gradle build logic changes, local testing

---

## Verification Strategy (MANDATORY)

> **UNIVERSAL RULE: ZERO HUMAN INTERVENTION**
> All verification is executed by CI or agent tools. No "user manually checks."

### Test Decision
- Infrastructure exists: YES (GitHub Actions, Gradle)
- Automated tests: None (runtime smoke test, not unit tests)
- Framework: GitHub Actions + bash

### Agent-Executed QA Scenarios

**Scenario: Client starts without crash (fixed code)**
- Tool: Bash (CI job)
- Preconditions: Code on branch 26.3 with isChatOpen() fix
- Steps:
  1. CI triggers runtime-client-test job
  2. Job installs xvfb, sets up Java 25
  3. Runs timeout 120 xvfb-run -a ./gradlew runClient
  4. Exit code 124 → SUCCESS (client lived 120s)
- Expected Result: Job concludes success
- Evidence: GitHub Actions run URL

**Scenario: Client crashes on broken mixin (regression guard)**
- Tool: Bash (CI job)
- Preconditions: Temporarily revert @Shadow to isChatHidden()
- Steps:
  1. Same as above
  2. InvalidMixinException appears in logs, process exits non-zero before 120s
- Expected Result: Job concludes failure
- Evidence: Workflow artifact with latest.log

---

## Execution Strategy

### Parallel Execution Waves

Single task, sequential.

```
Wave 1:
└── Task 1: Add runtime-client-test job to .github/workflows/build.yml
```

### Dependency Matrix

| Task | Depends On | Blocks | Can Parallelize With |
|------|------------|--------|---------------------|
| 1 | None | None | None |

### Agent Dispatch Summary

| Wave | Tasks | Recommended Agents |
|------|-------|-------------------|
| 1 | 1 | subagent(agent="mouse-source", load_skills=["git-master"]) |

---

## Review Focus

### Reviewer Checklist
- Job uses Java 25 (matching 26.3 matrix)
- xvfb installed before runClient
- Timeout prevents CI hang
- Non-zero exit (except 124) fails the job
- Logs uploaded as artifact on failure

### Blocker Criteria
- Job hangs > 120s without timeout
- Job passes despite client crash (false negative)
- Job fails on valid code (false positive)

### Evidence Required
- GitHub Actions run link showing job conclusion
- Artifact log on failure

---

## TODOs

- [ ] 1. Add runtime-client-test job to .github/workflows/build.yml

  **What to do**:
  - Add new job runtime-client-test to .github/workflows/build.yml
  - runs-on: ubuntu-24.04
  - if: github.event_name == 'push' && (github.ref == 'refs/heads/26.3' || startsWith(github.ref, 'refs/tags/v'))
  - strategy.fail-fast: false
  - Steps:
    1. actions/checkout@v4
    2. actions/setup-java@v4 java-version 25, distribution microsoft
    3. run: sudo apt-get update && sudo apt-get install -y xvfb
    4. run block with timeout 120 xvfb-run -a ./gradlew runClient --console=plain, capture exit code: 124 → exit 0 (success), other non-zero → exit 1
    5. if: failure() upload logs/latest.log as artifact
  - Ensure job doesn't block publish job (independent or needs: build with continue-on-error: true)

  **Must NOT do**:
  - Do not modify 1.21.11 matrix
  - Do not add local build steps
  - Do not change merge strategy (merge commit only)

  **Recommended Agent Profile**:
  > **Category**: source
  > Reason: CI workflow editing, bash scripting, Gradle task knowledge
  > **Skills**: [git-master]
  > git-master: Commit conventions, branch targeting (26.3, never master), PR creation

  **Parallelization**:
  - Can Run In Parallel: NO (single task)
  - Parallel Group: Wave 1 (Task 1 only)
  - Blocks: None
  - Blocked By: None

  **References**:
  - .github/workflows/build.yml lines 1-90 — existing CI structure, job patterns, permissions
  - src/v26/java/com/discordify/mixin/ChatComponentMixin.java:47-48 — the @Shadow fix being guarded
  - Official docs: https://docs.gradle.org/ — runClient task via Loom Fabric plugin

  **WHY Each Reference Matters**:
  - build.yml — template to follow for job structure, permissions, checkout/setup steps
  - ChatComponentMixin.java — confirms what runtime error we're guarding against (InvalidMixinException on missing @Shadow)
  - Gradle docs — runClient task provided by Loom Fabric plugin

  **Consumes**:
  - Existing .github/workflows/build.yml structure (source: repo)

  **Produces**:
  - Modified .github/workflows/build.yml with runtime-client-test job (consumer: CI on push/tag)

  **Acceptance Criteria**:
  - [ ] .github/workflows/build.yml contains runtime-client-test job
  - [ ] Job installs xvfb before running client
  - [ ] Job uses Java 25
  - [ ] Job runs ./gradlew runClient with hard timeout
  - [ ] Exit code 124 treated as success; other non-zero as failure
  - [ ] logs/latest.log uploaded as artifact on failure
  - [ ] Job passes on current 26.3 code (green CI)
  - [ ] Job fails when @Shadow is intentionally reverted (regression verified)

  **Commit**: YES
  - Message: ci: add headless runtime client test for 26.3 startup
  - Files: .github/workflows/build.yml
  - Pre-commit: git diff --stat

---

## Commit Strategy

| After Task | Message | Files | Verification |
|------------|---------|-------|--------------|
| 1 | ci: add headless runtime client test for 26.3 startup | .github/workflows/build.yml | CI green on 26.3 |

---

## Success Criteria

### Verification Commands
```bash
# After push to 26.3:
gh run list --branch 26.3 --limit 1 --json conclusion,displayTitle
# Expected: conclusion == "success" for runtime-client-test job
```

### Final Checklist
- [ ] CI job added to build.yml
- [ ] Job green on 26.3
- [ ] Regression guard verified (fails on broken mixin)
- [ ] No local builds performed

<!-- plan-persister: {"id":"ci-runtime-client-test","updatedAt":"2026-12-20T18:41:42.743Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":1,"todoCompleted":0} -->
