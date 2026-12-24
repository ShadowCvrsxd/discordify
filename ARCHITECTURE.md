# Discordify Architecture

Client-side Fabric mod that renders linked GIFs/images inline in Minecraft chat. Version `0.1.0-alpha.3`. Single client entrypoint `com.discordify.DiscordifyMod`, registered via `fabric.mod.json`; `ClientLifecycleEvents.CLIENT_STOPPING` calls `EmbedManager.INSTANCE.closeAll()`.

CI only: local Gradle, build, and test runs are forbidden by `AGENTS.md`. GitHub Actions is the sole verifier.

## 1. Build and CI layout

`settings.gradle` reads `-Pmc=` first, else `gradle.properties` (`minecraft_version=1.21.11`), loads `versions/<mc>.properties`, and publishes values on `gradle.ext` (`mcVersion`, `loomPlugin`, `loomVersion`, `useMappings`, `javaRelease`, `loaderVersion`, `fabricApiVersion`, `minecraftDependency`, `jarSuffix`, `isV26`).

| MC | Properties file | Source set | Loom / Java | Mappings | Loader / Fabric API | JAR suffix |
| --- | --- | --- | --- | --- | --- | --- |
| 1.21.11 | `versions/1.21.11.properties` | `src/main` | `fabric-loom` 1.14-SNAPSHOT / Java 21 | official Mojang | 0.18.1 / 0.141.6+1.21.11 | `-mc1.21.11` |
| 26.3 | `versions/26.3.properties` | `src/v26` overlays `src/main` | `net.fabricmc.fabric-loom` 1.19.7 / Java 25 | none | 0.20.1 / 0.169.0+26.3 | `-mc26.3` |

- `build.gradle` for 26.3 registers `copyMain26`, excludes `ChatLineMixin.java`, `ChatComponentMixin.java`, and `chat/EmbedManager.java` from `src/main/java`, sets `sourceSets.main.java.srcDirs = ['src/v26/java', filteredMain]`, and replaces resources with `src/v26/resources` only.
- `build.gradle` uses `modImplementation` when `useMappings` is true, `implementation` otherwise; bundles OkHttp 4.12.0, Okio 3.6.0, and Kotlin stdlib via `include(...)`.
- JUnit runs with `systemProperty 'discordify.mc', project.gradle.ext.mcVersion`; `remapJar` is configured only if the task exists (Loom 1.19.x has none).
- `.github/workflows/build.yml`: triggers on PRs, pushes to `26.3` and `1.21.11`, and `v*` tags. Matrix runs `./gradlew build -Pmc=<mc> --info`, prints JUnit XML summaries, uploads `jar-<mc>` artifacts. The `publish` job downloads `jar-*` on `v*` tag pushes and calls `softprops/action-gh-release@v3` with `release/*.jar`.
- Branch `26.3` is the mainline; PRs target `dev`; merge commits only.

## 2. File ownership map

| Path | Responsibility |
| --- | --- |
| `src/main/java/com/discordify/DiscordifyMod.java` | Client entrypoint, shutdown hook |
| `src/main/java/com/discordify/chat/ResourceKind.java` | Enum `GIF`, `IMAGE`, `PAGE` |
| `src/main/java/com/discordify/chat/ResourceMatch.java` | Record `(kind, mediaUrl, originalUrl, hintWidth, hintHeight)` |
| `src/main/java/com/discordify/chat/ResourceDetector.java` | URL regex, extension/host classification, `stripRanges`, `stripStyled`, `hideUrl`, `findResourceUrls`, `findResources`, `findGifUrl`, `klipySlug`, `safeUrl` |
| `src/main/java/com/discordify/chat/GifUrlDetector.java` | Thin wrapper delegating `findGifUrl` to `ResourceDetector` |
| `src/main/java/com/discordify/chat/EmbedManager.java` | Central state: downloads, async decode, hide queue, layout/geometry, draw, closeAll |
| `src/main/java/com/discordify/gif/ResourceDownloader.java` | SSRF/DNS validation, redirects, cache, API share resolution, streaming body caps, magic-byte sniff, content-type check, async decode dispatch |
| `src/main/java/com/discordify/gif/GifDecoder.java` | GIF and static-image decode with byte/dimension/frame ceilings |
| `src/main/java/com/discordify/gif/DhyanGifDecoder.java` | Vendored single-file Apache-2.0 decoder (`DhyanB/Open-Imaging`) |
| `src/main/java/com/discordify/gif/GifPlayer.java` | Frame timing, `DynamicTexture` + `Identifier` GPU frame upload, `AutoCloseable` |
| `src/main/java/com/discordify/mixin/ChatComponentMixin.java` | `@Mixin(value = ChatComponent.class, priority = 1001)`: addMessage interception, background fill shift, hide drain, render prepare/draw |
| `src/main/java/com/discordify/mixin/ChatLineMixin.java` | `@Mixin(targets = "ChatComponent$1")`: opacity capture and `index` row shift |
| `src/main/resources/fabric.mod.json`, `discordify.mixins.json` | 1.21.11 metadata, `JAVA_21`, client mixins |
| `src/v26/java/com/discordify/chat/EmbedManager.java` | **Must stay in sync** with main copy; only `GuiMessage` / `GuiGraphicsExtractor` imports and `draw(...)` parameter differ |
| `src/v26/java/com/discordify/mixin/ChatComponentMixin.java` | **Must stay in sync** with main copy; 26.3 GUI/render hooks and `GuiMessage` types |
| `src/v26/java/com/discordify/mixin/ChatLineMixin.java` | **Must stay in sync** with main copy; `GuiMessage$Line` descriptor |
| `src/v26/resources/fabric.mod.json`, `discordify.mixins.json` | 26.3 metadata, `JAVA_25`, client mixins |
| `src/test/java/com/discordify/*` | JUnit contract/guard tests (`ResourceContractTest`, `MixinConfigTest`, `ChatComponentMixinGuardTest`) |
| `src/test/java/com/discordify/{chat,gif}/*` | Geometry, layout, detector, downloader, and async-decode unit tests |

All other `src/main/java` classes compile unchanged into both targets.

## 3. End-to-end data flow

```
ChatComponent.addMessage (sync mixin)
  -> ResourceDetector.findResourceUrls: regex https://\S+, up to MAX_LINKS_PER_MESSAGE (5)
  -> ResourceDetector.stripRanges + stripStyled: immediately strip PAGE links
  -> captureNewest() -> EmbedManager.onMessage(addedTime, prefix, urlWidth)
  -> ResourceDownloader.download(match, gameDir)  [4-thread daemon pool]
       PAGE share links (Tenor, klipy) resolved via HTML / KLIPY items API
       validateUrl(https, port 443, no userinfo/IP literal) + ssrfSafeDns + validateAddresses
       safeFetch: revalidate every redirect hop (<= 5), no Content-Disposition: attachment
       readStreamedBody: 16-byte prefix sniff, cap by kind, magic bytes, validateResponse
  -> .thenAccept(...) on Minecraft client thread: Embed created, async decode dispatched
  -> ResourceDownloader.decodeAsync(bytes, kind)  [2-thread daemon pool]
       GIF8 -> GifDecoder.decode (DhyanGifDecoder), else GifDecoder.decodeStatic (1 frame)
       -> GifPlayer(frames) on client thread
  -> prepare(): reserveForViewport -> fillCumulativeShift -> embedTopY/gifDrawRows/fitGifSize/gifLeftX
       queueHide(target.addedTime, target.originalUrl) when !target.hideQueued
  -> draw(): GifPlayer.advance(now), blit with vanilla line opacity
  -> drainHides() -> ChatComponentMixin: unique URL match -> ResourceDetector.hideUrl + refreshTrimmedMessages
```

Notes: only bytes are retained on download completion (`ponytail` comment: decoding every download turned 14 GIFs into ~1.7 GiB). `GifPlayer` caps texture uploads at 20 FPS (`MIN_FRAME_INTERVAL_MS = 50`) while real frame delays drive index selection. Animated WebP is unsupported; static first frame only.

## 4. ResourceKind routing

`ResourceMatch` holds `kind`, `mediaUrl`, `originalUrl` (used for hiding), and dimension hints. Extension hints drive early stripping and initial download caps; `ResourceDownloader.sniffKind` and `validateMagic` re-route the final kind from content bytes.

| Input | Kind | Rule |
| --- | --- | --- |
| `.gif` | `GIF` | Direct URL, `mediaUrl == originalUrl` |
| `.png`, `.jpg`, `.jpeg`, `.webp` | `IMAGE` | Direct URL |
| Extension-less last path segment | `PAGE` | Resolved async (klipy, etc.) |
| `*.tenor.com/view/...-gif-<10+ alnum>` | `PAGE` | Share link; downloader extracts `media1.tenor.com` URL from view page HTML |
| `giphy.com` / `www.giphy.com` + trailing 6+ alnum ID | `GIF` | Rewritten to `https://media.giphy.com/media/<id>/giphy.gif` |
| `/gifs/<slug>` or `/clips/<slug>` (`klipySlug`) | `PAGE` | Resolved via KLIPY items API using embedded public key; prefers `data.data[0].file.hd.gif.url`, then hd.webp, sd.gif |
| `cdn.discordapp.com`, `media.discordapp.net` | Extension hint | Direct media, sniff wins (signed links can serve static WebP for `.gif` paths) |

- `SKIP_EXTENSIONS`: `.mp4`, `.webm`, `.mov`, `.pdf`, `.zip`, `.exe`, `.avif` stay plain text.
- `LINK` matches `https://\S+`; trailing `[.,;:!?)\]}'"]+` trimmed. Only `https`, port 443, no `@` in authority, no IPv6 brackets, no IP literal host, and all resolved addresses must pass `isPublic` (blocks loopback, RFC1918, NAT64, 6to4, ULA, link-local, multicast).
- Caps: `MAX_GIF_BYTES` 8 MiB, `MAX_IMAGE_BYTES` 16 MiB, `MAX_TEXT_BYTES` 1 MiB (PAGE), `SNIFF_BYTES` 16, `MAX_REDIRECTS` 5, `REQUEST_TIMEOUT_MS` 10 s, `FETCH_DEADLINE_NANOS` 60 s. Disk cache under `gameDirectory` uses SHA-256 of URL and `CACHE_EXTENSIONS` (`gif`, `png`, `jpg`, `webp`, `avif`, `img`); a cooldown prevents hammering failing URLs.
- `GifDecoder`: `MAX_INPUT_BYTES` 16 MiB, `MAX_DIMENSION` 512, `MAX_FRAMES` 120; `MAX_STATIC_DIMENSION` 1024.

## 5. Hide lifecycle

Two paths queue `EmbedManager.HideRequest(int addedTime, String originalUrl)` into `pendingHides`:

1. Klipy early hide in `onMessage`: when `match.kind() == PAGE && ResourceDetector.klipySlug(match.originalUrl()) != null`, `queueHide(addedTime, match.originalUrl())` and `embed.hideQueued = true`.
2. Draw-site hide in `prepare()`: guarded **only** by `!target.hideQueued`, so every embed is hidden once when its first draw is prepared.

Separately, `ChatComponentMixin.stripResources` removes PAGE links immediately and synchronously on add via `ResourceDetector.stripRanges` + `stripStyled`. It does not call `queueHide` or touch `pendingHides`.

`drainHides()` is called at render HEAD by `ChatComponentMixin`. It schedules on the client thread, counts `GuiMessage` entries with matching `addedTime()` and `content().getString().contains(originalUrl)`, and proceeds only when `EmbedManager.shouldReplaceHideMatch(matches)` returns true (`matchCount == 1`). Replacement uses `ResourceDetector.hideUrl` (style-preserving flat index removal) and `refreshTrimmedMessages()`; `matches > 1` is logged as ambiguous and skipped.

`public static` members on `@Mixin` classes are forbidden at runtime: Mixin validates mixin classes on load and rejects public static members because they would surface on the injected target class / collide with its static members. Shared state lives in `EmbedManager` / `ResourceDetector`, and mixin fields are private instance fields.

## 6. Geometry and layout invariants

- `ChatLineMixin.reserveEmbedRows` shifts `index` (row slot from chat bottom, not pixels) by `EmbedManager.shiftRowsForSlot(index)`, keeping chat on the vanilla line grid.
- `reserveForViewport(reserve, slot, linesPerPage, earlierReserved)` clamps reserve to `linesPerPage - MIN_VISIBLE_LINES - slot - earlierReserved` (at least `MIN_VISIBLE_LINES = 3` chat rows remain reachable). `MAX_GIF_HEIGHT_LINES = 10`.
- `buildCumulativeShift` / `fillCumulativeShift`: running sum of per-slot reserves over `trimmed.size()` rows. Chat is bottom-anchored, so reserving after a message lifts that line and all older lines.
- `embedTopY(slot, cumulativeShift, beforeRows, lineHeight, chatBottomLocal) = chatBottomLocal - (slot + cumulativeShift - beforeRows) * lineHeight`; `beforeRows` accounts for earlier embeds in the same slot.
- `backgroundSpanRows(slot)` and `backgroundFillY(chatBottom, entryHeight, slot, shift, reserve, neighborBelow)` keep background strips aligned with reserved rows. `neighborBelow` (from `backgroundSpan(cumulativeShift, slot - 1) > 0`) pulls the bottom up one row to leave a one-row gap; `gifDrawRows(reserve, neighborBelow) = max(1, reserve - (neighborBelow ? 1 : 0))` mirrors it.
- `fitGifSize(frameW, frameH, targetH, availW, maxH)` uses uniform `s = min(1.0, availW/frameW, targetH/frameH, maxH/frameH)` and never upscales past 1.0. `gifLeftX(lineLocalX, scale, flushLeft)` aligns with the chat left margin. `drawWidth` computes width from `drawH`.
- **1.21.11 only (`src/main`)**: `shiftBackground` in `ChatComponentMixin` (`@ModifyArgs` on `ChatComponent$ChatGraphicsAccess.fill`, priority 1001, `expect = 1`) changes only y1/y2 so chat_heads' `index=2` edit on x2 survives, and publishes the modded `chatBottom` via `setChatBottomLocal` for `prepare()`.
- Opacity comes from vanilla `ChatLineMixin.captureOpacity` -> `onLineOpacity`; `lineOpacity` maps `<= 1.0E-4F` to `0.0F`. `isStaleLine` uses `STALE_LINE_TICKS = 2`; `markLineDrawn` records GUI ticks. `CHAT_CLOSE_HIDE_MS = 1500L` hides briefly on `justClosed` then resumes HUD rendering.
- Caps: `MAX_VISIBLE_EMBEDS = 3`, `MAX_DECODED_PLAYERS = 8`, `MAX_LINKS_PER_MESSAGE = 5`; decoded player cache uses LRU eviction by `lastDrawnTick`, capped at `MAX_DECODED_PLAYERS` (no TTL); 24-hour TTL applies only to `ResourceDownloader`'s disk cache.

## 7. MC 26.3 differences

- Mojang mappings are off (`use_mappings=false`); no `mappings` dependency. Fabric Loader/API are added with `implementation` instead of `modImplementation`.
- `net.minecraft.client.GuiMessage` / `GuiMessageTag` move to `net.minecraft.client.multiplayer.chat.GuiMessage` / `GuiMessageTag`, plus `GuiMessageSource` in `addMessage`.
- `ChatComponentMixin` injects `extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;...)` instead of `render(GuiGraphics;...)`; `draw(GuiGraphicsExtractor)` replaces `draw(GuiGraphics)`. Focus is `displayMode.foreground` rather than the `focused` render parameter.
- `ChatLineMixin` descriptor changes to `accept(Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;IF)V`.
- No `shiftBackground` / `setChatBottomLocal` hook in `src/v26` `ChatComponentMixin`: `moddedChatBottomLocal` is never set, so `chatBottomLocal` falls back to vanilla `floor((guiScaledHeight - 40) / scale)` in `prepare()`.
- `discordify.mixins.json` uses `compatibilityLevel: JAVA_25`; `fabric.mod.json` depends on `minecraft ~26.3`, `fabricloader >=0.20.1`.
- `ResourceContractTest` relaxes `GuiGraphicsExtractor` and `ResourceLocation` only on 26.3; `HudRenderCallback`, `PageUnfurl`, `isHtml`, `og:image`, `thumbnailUrl`, and `Jsoup` remain forbidden everywhere.

## 8. Constraints and gotchas

1. **No local build/test/Gradle.** CI only: commit and push, then `gh run list --branch <branch> --limit 5 --json conclusion,url` and `gh run view <id> --log`. Java 21 and 25 plus Minecraft/Loom are CI concerns.
2. **One writer per file.** No parallel agents editing the same file; never start the next edit before the previous result is verified.
3. **Verify with `cat`/read after every edit.** Trust file contents, not an agent's "done" message.
4. **Keep v26 duplicates in sync.** Changing `EmbedManager`, `ChatComponentMixin`, or `ChatLineMixin` means updating both `src/main` and `src/v26` copies consistently.
5. **Type safety:** no `any`-style escapes or unchecked casts hiding type errors. Mark intentional shortcuts with a `ponytail:` comment naming the ceiling and upgrade path.
