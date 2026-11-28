# Changelog

## 0.1 (first build)
- New app: Tabtab Stickers (طبطب ستيكرز).
- Pick a video (up to 10 s), trim, crop square, make an animated WebP sticker (512x512, under 500 KB).
- Separate audio clip (video audio, or from the built-in original sound pack, or none).
- Original sound pack (12 synthesized sounds, no third-party audio).
- Add pack to WhatsApp, or send a single sticker / its sound directly.

## 0.2
- GIF input (decoded with android.graphics.Movie).
- Optional caption text drawn on every frame (white with black outline, auto-fit).

## 0.3
- Max sticker length is now 5 seconds (default and cap). WhatsApp's sticker-pack docs allow 10 s, but they do not cover sharing a sticker file directly, and in-app WhatsApp limits are reported as shorter, so 5 s is the safe value everywhere.
