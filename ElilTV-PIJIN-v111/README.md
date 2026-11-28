# எழில் TV — v1.1.1 | Brought by PIJIN

**Dual-mode Android release:** preserves the original Firestick/TV app and adds a touch-first, 1280 × 480 ultrawide interface with authorised offline downloads. For personal/private sideloading; no claim of service endorsement.

## Compatibility

- Application ID: `com.example.einthusantv` (unchanged to preserve in-place update, profiles, watch history and membership session).
- Version: 1.1.0 / `versionCode 26` (previous v1.0.3 was code 25).
- Java 17, compile SDK 35, min SDK 23, target SDK 28 (unchanged). Uses AndroidX Media3 1.5.1.
- Firestick TV remote: unchanged `MainActivity` cinematic UI, player and 240× D-pad scrubbing; adds Download to film details and Downloads menu.
- Android 15+ standalone touchscreen head unit: when detected as an ultrawide touchscreen (physical aspect ratio ≥ 2.25:1), opens the new `TouchHomeActivity` automatically. Explicit Settings > Display Mode can override to TV or Touchscreen. Tested design target: 1280 × 480, 8:3.
- Do not watch videos while driving; comply with any head-unit vehicle safety interlocks.

## v1.1 features

### Touch interface

- Compact navy/gold navigation bar for short ultrawide screens; swipe through film posters.
- Home rows (Continue Watching, My List, Recently Added, Popular, Featured); Movies categories, on-device search, My List, Profile switching and Settings.
- Film tap opens actions: Play/Resume, Download/Watch Offline, My List, synopsis.
- Touch player has on-screen Play/Pause, ±10 seconds, scrubbable SeekBar, Quality, Picture Size, Close. TV playback retains existing D-pad/fast-scrub behaviour and minimal overlay.
- Touch mode has an optional *encrypted remember-login* checkbox (off by default).

### Wider video on 1280 × 480 touchscreen head units (v1.1.1)

- Touchscreen player defaults to **Cinema** when the physical display ratio is at least 2.35:1, including 1280 × 480 (8:3). Cinema enlarges the video frame by 25% without changing its proportions, reducing redundant borders caused by video-internal black bands.
- While playing, **tap the picture -> Size** to choose **Fit** (1.00×, uncropped), **Cinema** (1.25×, best for letterboxed films), or **Fill** (fills display but can crop subtitles and video edges). The chosen touchscreen mode is saved for next playback.
- The playback-control overlay is separate from the zooming video, so buttons and seek bar remain their original size and location.
- **Fire TV always stays on Fit** and retains its existing D-pad experience; the on-screen Size button appears in touchscreen mode only.
- The 8:3 screen is naturally wider than many film aspect ratios. Some left/right black bars are unavoidable without distorting or cropping video. In streams with burnt-in subtitles close to a picture edge, prefer Fit.
- This is a *screen zoom* feature, not a resolution/bitrate upgrade. Test the behaviour on the physical head unit; different decoders/surface renderers may behave differently.

### Offline HLS downloads

- Download a film from details/actions. The app resolves its authorised stream using its existing signed-in session and starts Media3's official persistent background download service.
- Downloads screen shows progress and downloaded bytes, offline playback and Delete (cancels in-flight downloads too).
- Completed offline HLS segments and manifests are stored in the app-private internal files cache. Media3's DownloadIndex tracks the status. Offline playback uses a cache-only DataSource, so it cannot fall back to the internet.
- HTTP headers containing cookies are stored separately using Android Keystore AES-GCM (existing SecureAuthStore extended). Public metadata is in the download index. The stream URI must be retained in the index to identify cached content; be mindful of device privacy.
- Deletes remove cached files; watch history and My List remain. Uninstalling the app deletes downloaded media. In-place updates keep app storage.
- Does not decrypt/bypass DRM or authenticate against unavailable services. Some streams may fail if URLs, entitlements, keys, or format restrict offline access. A film may use substantial storage, particularly with variant HLS playlists. Download on a trusted, affordable connection before travelling. First test with one short, permitted movie.
- Background work relies on Android's foreground service policy; behavior must be checked on actual Firestick and Android 15 head unit.

## Important verification limits

The source has been statically checked and parsed, but has **not** been built with the Android SDK in this environment, signed, installed, or tested on the head unit/Firestick. Do not call this a tested APK. Build with GitHub Actions and post the build log if errors occur. The actual provider's authorised stream must be tested for complete offline download and playback on a device before treating the feature as production-ready.

## Building / updating

1. Upload the **complete** `ElilTV-PIJIN-v111/` project at repository root.
2. Add `.github/workflows/build-v111.yml` (included in the distribution ZIP and pasted in chat).
3. Keep these existing GitHub Actions secrets: `ELIL_KEYSTORE_BASE64`, `ELIL_KEYSTORE_PASSWORD`, `ELIL_KEY_PASSWORD`, alias `elil-tv`. **Never commit the keystore or credentials.**
4. Run **Build Signed Ezhil TV v1.1.1** via GitHub Actions (`workflow_dispatch`), inspect `apksigner` and `aapt` verification. To publish to the in-app updater, create tag `v1.1.1` from the same commit; the workflow publishes the signed asset as `Elil-TV.apk`.
5. Update in place. **Do not uninstall**, or stored profiles/watchlists/history and downloads will be removed.

## Test checklist

- Firestick: startup, sign-in, watch history, remote focus, D-pad 10-second taps, quick 240× hold and in-app updater still work.
- Firestick: film details show Download; Downloads navigation and delete confirmation behave correctly.
- Head unit: launch on 1280 × 480 display auto-opens touchscreen interface; horizontal film rows respond to swipe and tap.
- Head unit: select a film, play online, pause, drag timeline, skip ±10 seconds and close.
- During a film on the 1280 × 480 head unit, tap the screen > Size and verify Fit / Cinema / Fill, confirm subtitles remain readable.
- Download one authorised film, wait until **Ready offline**; switch device fully offline and verify it plays to completion with audio; try seeking near the end.
- Delete download, confirm storage freed and offline playback no longer offered.
- Switch modes under TV Settings > Display Mode or Touch Settings > Switch to TV mode.
- Check connection and provider entitlement restrictions with a real authorised account; we don't bypass any DRM.

## Attribution

Project build and UI by PIJIN. The website and films remain the property of their respective rights holders. Offline download is only intended for material the user is authorised to save. See EINTAMIL_SOURCE_LICENSE.txt for pre-existing source attributions.
