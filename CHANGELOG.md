# Changelog

## 0.3.4
- New section "أصوات بشرية": 100 real human voice clips (laughs, cries, cheers, claps, etc.), all CC0 (see SOUNDS_CREDITS.md).
- Editor sound picker now lists every library section with search (incl. "أصوات فيديوهاتي"); every row has a share button that opens the Android share sheet (WhatsApp, Telegram, any app).

## 0.3.3
- Sound library: search box, sections (ready sounds with categories, "أصوات فيديوهاتي").
- "أصوات فيديوهاتي": the audio of every clip you make is saved automatically and can be shared alone or deleted.
- Library can load an optional extra sound index (used only by private builds).

## 0.3.2
- Crop shapes: مربع / طولي / عرضي / حر; sticker is drawn into the 512x512 canvas with transparent padding, no distortion.
- Pinch zoom + pan rewritten: page scroll is locked while fingers are on the preview, smoother and clamped (up to 6x).
- Preview: pause/resume button stops both picture and sound; mic button (top corner) toggles sound; "صوت الفيديو" hidden for photos.
- Photo preview fixed (shown as a normal image instead of a video surface).

## 0.3.1
- Sound library: 58 original synthesized sounds in 7 categories (laugh, claps, alerts, surprise, sad, music, fun).
- Sticker from photo (gentle zoom animation) and from video, two buttons on home.
- Pickers open the phone gallery (Android photo picker).
- Sticker dialog: animated preview that restarts with the sound; simpler options and wording.
- About: developer photo; header shows app icon.
- Plain everyday Arabic wording across the app.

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
- Fix: "send to WhatsApp" delivered a still image. Root cause: WhatsApp treats a webp shared as a plain file (ACTION_SEND) as a photo and drops the animation; an animated sticker only goes out as a real sticker from a sticker pack. Now the sticker is delivered through the sticker-pack provider (the official WhatsApp flow): the app adds/updates the "طبطب ستيكرز" pack and he picks the sticker in WhatsApp's sticker tray. Packs need 3+ stickers, so 3 small original starter stickers pad the pack until he has 3 of his own.
- The sound is still sent as a separate audio message (stickers cannot carry audio).
- Live preview: the trimmed loop plays in the square crop (TextureView + MediaPlayer), with the chosen audio (video audio, or the library sound each loop), mute button. GIFs loop in the same preview.
- Fix: finished-sticker preview was blank (the preview file was written after the first draw). Now written before display.
- Faster build: frames extracted in 4 parallel workers, 12.5 fps base, 5 quality levels; progress shows real percentage, with a cancel button.
- Smoother output: keeps 12.5 fps whenever it fits under 500 KB at quality 30 or better, before dropping to 6 fps.
- About screen ("عن التطبيق"): "من تطوير الباشمهندس محمد سمير", WhatsApp button (wa.me with a prefilled message) and contact-card button.
- Sticker card: one-tap send-sound button on every sticker that has audio; "ستيكر + صوت" flow (sends the sound first, then he picks the sticker in WhatsApp). The sticker itself has no sound: this is a WhatsApp pack limit.
