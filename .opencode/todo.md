# Tasks

## Discordify QA GREEN (2 production files)
- [x] DhyanGifDecoder: delete prevPx temp buffer; reuse CodeTable as GifImage field; keep beforePx before draw
- [x] GifPlayer: extract static writePixels helper using DataBufferInt; remove image.getRGB from uploadFrame
- [x] Verify: grep guards, lsp_diagnostics clean, no other files touched, no Gradle run
