---
status: pending
revision: 1
---
# Wikimedia direct GIF User-Agent fix

## TL;DR

> **Quick Summary**: Direct .gif links from Wikimedia returned HTTP 403 because OkHttp sent its default okhttp/4.12.0 User-Agent. Add a descriptive User-Agent, prove it with a RED/GREEN source guard, rebuild, and reinstall the jar.
>
> **Deliverables**: one RED test, one production line, CI green, rebuilt jar installed with old jar preserved.
>
> **Estimated Effort**: Small (~30-45 min including CI)
> **Parallel Execution**: NO - single linear chain
> **Critical Path**: Task 1 -> Task 2 -> Task 3

---

> **SUPERSEDED** by `.matrixx/plans/discordify-qa-followups.md` — scope expanded to include scroll cutoff and freeze mitigation; this plan is retained for history only.

## Context

### Original Request

User QA on 2026-12-01: corrected klipy slug renders and URL disappears after render; direct Wikimedia GIF does not display; klipy hello-hi-662 renders with lag; modrinth URL stays plain; two-GIF overlap fixed, but scrolling chat hides some messages because reserve rows enlarge chat.

### Interview Summary

- Root cause proven by agent: curl with -A okhttp/4.12.0 to the Wikimedia GIF returns 403 text/plain 126 bytes; curl with -A "Discordify/0.1.0 (https://github.com/ShadowCvrsxd/discordify)" returns 200 image/gif 1001718 bytes.
- ResourceDownloader.exchange:351 builds the request with only an Accept header; OkHttp adds its default User-Agent.
- Silent failure explained: a 403 text body makes sniffKind return null at ResourceDownloader.java:251, so resolveCandidate returns null without a WARN.
- Defaults applied: keep version 0.1.0-alpha.2; CI auto-publishes to existing tag v0.1.0-alpha.2-mc1.21.11; deploy rebuilt jar after GREEN; preserve old jar by rename, never delete.
- Out of scope: ~300 ms freeze remains DEFERRED per .omo/evidence/qa-fixes/freeze-spike.txt; chat scroll cutoff from row reservation is a known ceiling, not a defect in this plan.

### Research Findings

- Fix site: src/main/java/com/discordify/gif/ResourceDownloader.java:348-352, the Request.Builder chain in exchange().
- Test site: src/test/java/com/discordify/gif/ResourceDownloaderTest.java (32 existing tests).
- CI: .github/workflows/build.yml:19 runs ./gradlew build on push; no local Gradle by agent.
- Deployment path: /home/shadowcvrsxd/.local/share/PrismLauncher/instances/1.21.11 Base/minecraft/mods/discordify-0.1.0-alpha.2.jar; current installed sha256 41cecb90110135f4fb97de5e467b21aed2218351341fb539f416a1ec1e2b7644.

---

## Work Objectives

### Core Objective

Make direct GIF URLs from hosts that require a descriptive User-Agent render correctly.

### Concrete Deliverables

- RED test pinning the User-Agent header in ResourceDownloader.exchange.
- GREEN production change adding one header.
- CI green with 138 tests, 0 failures.
- Rebuilt jar installed; old jar preserved with .disabled timestamp suffix; evidence written.

### Definition of Done

- RED run fails on exactly one new test; GREEN run passes 138/138.
- Installed jar hash matches the release asset digest; exactly one enabled discordify jar.
- No key material in logs, evidence, plan, or commit messages.

### Must Have

- User-Agent string is descriptive and includes the project URL.
- Existing SSRF/DNS/content-type checks untouched.
- Klipy WARN behavior untouched.

### Must NOT Have (Guardrails)

- No version bump, manual release creation, new dependency, or config option.
- No freeze investigation or chat-scroll redesign in this plan.
- No jar deletion; no git add -A; no force-push; no local Gradle.

---

## Global Constraints

### Invariants

- Direct mode on current master; explicit git identity ShadowCvrsxd <163206213+ShadowCvrsxd@users.noreply.github.com>; fetch+rebase before push.
- CI-only build/test; evidence is GitHub Actions IDs and curl output.
- Never print or copy the KLIPY key literal from ResourceDownloader.java:48.

### Guardrails

- Preserve ponytail: comments that document ceilings.
- No refactor outside the User-Agent header.

### Scope Boundaries

- IN: User-Agent header, its RED test, CI, jar deployment.
- OUT: freeze, chat scroll cutoff, docs, version, release creation by hand.

---

## Verification Strategy (MANDATORY)

Zero human intervention for code gates.

### Test Decision

- Infrastructure exists: YES (JUnit 5.11.4, 137 tests, CI at build.yml:19)
- Automated tests: TDD (RED then GREEN)
- Framework: JUnit 5 + Gradle
- Agent-Executed QA: ALWAYS (source guard, CI status, curl probe, hash check)

### RED/GREEN

1. RED commit: add the failing guard only; CI must fail on it.
2. GREEN commit: add the header; CI must pass all tests.
3. No refactor beyond the one line.

### Evidence paths

- .omo/evidence/qa-fixes/ua-red.json, ua-green.json, ua-probe.txt, ua-deploy.txt.

---

## Execution Strategy

### Parallel Execution Waves

Wave 1: Task 1 RED test.
Wave 2: Task 2 GREEN header + CI + verify.
Wave 3: Task 3 jar deployment.

### Dependency Matrix

| Task | Depends On | Blocks | Parallel With |
| 1 | none | 2, 3 | none |
| 2 | 1 | 3 | none |
| 3 | 2 | none | none |

### Agent Dispatch Summary

Wave 1/2: subagent(agent=mouse-source, skills=[git-master,tdd-enforcer]).
Wave 3: subagent(agent=mouse-bullet-time).

---

## Review Focus

- RED fails for the missing header only.
- GREEN header text exactly matches the probe-verified string.
- No changes to SSRF validation, klipy WARNs, or version.
- No key material in any artifact.

---

## TODOs

- [ ] 1. RED: User-Agent guard

  **What to do**: Add ResourceDownloaderTest.exchangeSetsDescriptiveUserAgent as a source guard: read ResourceDownloader.java and assert the Request.Builder chain in exchange() contains a header named User-Agent with value "Discordify/0.1.0 (https://github.com/ShadowCvrsxd/discordify)".
  **Must NOT do**: Touch production sources; run Gradle; print key; change other tests.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO. Blocks 2 and 3.
  **References**: ResourceDownloader.java:348-352; ResourceDownloaderTest.java (32 tests); build.yml:19.
  **Consumes**: ResourceDownloader.exchange current request construction.
  **Produces**: Task 2 <- failing guard.
  **Acceptance Criteria**: CI RED failure only on the new test; 138 tests, 1 failed.
  **Agent-Executed QA Scenarios**:
  - Happy: header present in source -> guard would pass.
  - Negative: header absent -> guard fails (current state).
  **Evidence**: ua-red.json. Commit: YES, message "test(gif): pin descriptive User-Agent for media fetches". Pre-commit: none (CI only).

- [ ] 2. GREEN: add User-Agent header

  **What to do**: In ResourceDownloader.exchange:351 add .header("User-Agent", "Discordify/0.1.0 (https://github.com/ShadowCvrsxd/discordify)") to the Request.Builder chain. Keep all other behavior unchanged.
  **Must NOT do**: Change SSRF checks, klipy WARNs, version, or dependencies; run local Gradle.
  **Recommended Agent Profile**: category source; skills git-master, tdd-enforcer.
  **Parallelization**: NO. Blocked by Task 1. Blocks 3.
  **References**: ResourceDownloader.java:329-367; ResourceDownloaderTest.java new guard.
  **Consumes**: Task 1 failing guard.
  **Produces**: Task 3 <- rebuilt jar asset.
  **Acceptance Criteria**: CI ./gradlew build green; 138 tests, 0 failures; ua-probe.txt records curl 200 with the same UA used in code.
  **Agent-Executed QA Scenarios**:
  - Happy: curl with exact UA -> 200 image/gif.
  - Negative: default okhttp UA -> 403 text/plain (already recorded).
  **Evidence**: ua-green.json, ua-probe.txt. Commit: YES, message "fix(gif): send descriptive User-Agent on media fetches". Pre-commit: CI green.

- [ ] 3. Reinstall rebuilt jar

  **What to do**: After GREEN CI publishes the asset, download discordify-0.1.0-alpha.2.jar from v0.1.0-alpha.2-mc1.21.11, verify digest, rename current installed jar to .disabled.20261201-<time> (no delete), install new jar, verify exactly one enabled discordify jar, write ua-deploy.txt.
  **Must NOT do**: Delete jars; modify other mods; run Gradle; create releases manually; print key.
  **Recommended Agent Profile**: category bullet-time.
  **Parallelization**: NO. Blocked by Task 2.
  **References**: previous deploy evidence .omo/evidence/qa-fixes/jar-deploy.txt; mods dir path above.
  **Consumes**: Task 2 CI-published asset digest.
  **Produces**: installed jar ready for user visual QA.
  **Acceptance Criteria**: installed hash equals asset digest; exactly one enabled jar; evidence file exists; no key in evidence.
  **Agent-Executed QA Scenarios**:
  - Happy: hash match and one enabled jar.
  - Negative: hash mismatch -> stop, leave old jar enabled, report.
  **Evidence**: ua-deploy.txt. Commit: NO.

---

## Commit Strategy

| Task | Message | Files | Verification |
| 1 | test(gif): pin descriptive User-Agent for media fetches | ResourceDownloaderTest.java | RED CI |
| 2 | fix(gif): send descriptive User-Agent on media fetches | ResourceDownloader.java | GREEN CI |

---

## Success Criteria

### Verification Commands

./gradlew build  # CI only; expected 138 tests, 0 failures
curl -sS -o /dev/null -w '%{http_code} %{content_type}' -A 'Discordify/0.1.0 (https://github.com/ShadowCvrsxd/discordify)' https://upload.wikimedia.org/wikipedia/commons/2/2c/Rotating_earth_%28large%29.gif  # expected 200 image/gif
sha256sum <mods-dir>/discordify-0.1.0-alpha.2.jar  # must match release asset digest

### Final Checklist

- [ ] RED and GREEN CI IDs recorded
- [ ] Descriptive UA confirmed by curl
- [ ] Rebuilt jar installed, old jar preserved, one enabled jar
- [ ] Freeze and scroll cutoff remain explicitly out of scope

<!-- plan-persister: {"id":"discordify-wikimedia-user-agent","updatedAt":"2026-12-01T03:47:21.520Z","sessionId":"ses_dde8ae7caffe77CJz4JjfnZGHE","todoTotal":3,"todoCompleted":0} -->
