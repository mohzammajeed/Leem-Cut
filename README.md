# LeemCut — 100% Free Native Android Video Editor

No Pro. No Subscription. No Watermark. No Ads.

## Features
- **First-Launch 5-Language Picker** with authentic bundled Google Noto fonts:
  - Urdu (`اردو`) — `Noto Nastaliq Urdu` (RTL)
  - Arabic (`العربية`) — `Noto Sans Arabic` (RTL)
  - Hindi (`हिन्दी`) — `Noto Sans Devanagari`
  - Bengali (`বাংলা`) — `Noto Sans Bengali`
  - English — System Sans-Serif
- **Home Screen**: New Project, auto-saved Drafts, Trending Templates + Search, Projects list (rename, duplicate, delete), and external-only "Support us" link (`https://leemcut.vercel.app/support`).
- **Multi-Track Timeline Editor**: Main Video, Overlay, Text, Stickers, Effects, Adjustment Layers, Audio.
- **Timeline Tools**: Split, Duplicate, Delete, Reverse, Freeze Frame, Extract Audio, Mute/Unmute, Undo/Redo (50 steps), Zoom, Magnetic Timeline, Snap.
- **Speed**: 0.25x–4x slider + Speed Curve presets (Normal, Montage, Hero, Bullet, Jump Cut, Flash In, Flash Out).
- **Transform & Keyframes**: Rotate, Flip H/V, Scale, Opacity, Keyframes with easing curves (Linear, Ease In, Ease Out, Ease In-Out, Bounce).
- **OpenGL ES 2.0 Shaders + Media3 Transformer**: 14 Filters with intensity slider, 11 Color Adjustments (Brightness, Contrast, Saturation, Exposure, Highlights, Shadows, Temperature, Vignette, Sharpen, Hue, Fade), 11 GPU Video Effects, zero-watermark MP4 Export (480p / 720p / 1080p / 4K, 30 / 60 fps).
- **Small APK**: On-demand remote asset cache (`RemoteAssetCache.kt`) avoids bundling heavy packs.

## How to Rebuild the APK
1. Install JDK 17+ (JDK 21 supported) and Android SDK (API 35).
2. Update `local.properties` with your `sdk.dir=/path/to/android-sdk`.
3. Run:
   ```bash
   ./gradlew assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
