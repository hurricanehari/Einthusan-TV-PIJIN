# எழில் TV · Brought by PIJIN — v1.0.3

Fire TV-first app based on v0.9.9. Native Einthusan browsing/player and existing household profiles are retained.

## Previously included (v1.0.0 and later)

- Tamil brand **எழில்** on the cold-start splash, **எழில் TV** on the home header and Fire TV launcher artwork.
- Raster Tamil wordmark avoids device-dependent Tamil font rendering. New 1920×1080 splash, 1280×720 launcher banner, 512×512 icon and transparent header asset.
- Application label changed; Android package ID remains `com.example.einthusantv` to support in-place updates.
- The launcher activity explicitly declares a TV banner and rectangular activity icon. **Fire OS may still use a padded square tile for sideloaded apps; this cannot be guaranteed.**
- One Play/Resume control on film details; no separate Ultra HD button. Defaults to Auto: request Ultra HD if labelled and account is signed in, otherwise standard playback. If UHD resolution fails, Auto retries the standard stream.
- Default Playback Quality in Settings: Auto / Standard / Ultra HD (when available). Setting is saved on the Firestick.
- During playback, press the Firestick **Menu (☰)** button to open the minimal quality chooser. It requests a fresh authorised stream and resumes at the current timestamp; a brief buffer may occur.
- Film details opened after a search explicitly focus Play after the page animation, rather than the profile/header controls.
- Original v1.0.0 left core provider client, profiles, account storage and app updater unchanged; v1.0.2 and v1.0.3 subsequently improved scrubbing.

## Requirements & release

Existing `ELIL_KEYSTORE_BASE64`, `ELIL_KEYSTORE_PASSWORD`, and `ELIL_KEY_PASSWORD` GitHub Actions secrets.
Upload this folder as `ElilTV-PIJIN-v103`, add `.github/workflows/build-v103.yml` at the repository root, and run the workflow on `main`. A release tag `v1.0.3` triggers publication of the signed `Elil-TV.apk`. Keep the package ID and signing key unchanged for in-place installation.

## Important limitations

- No provider entitlement or DRM bypass. Ultra HD availability still depends on the real stream and membership; the Ultra HD label is not a guarantee of resolution or access.
- In-player quality changing requires the Fire TV Menu key and may briefly reload/buffer.
- Android source passes local parser checks; a full APK build and Firestick/head-unit device test remain required.
- Do not put your keystore or membership credentials in this repository.


## v1.0.1 — Fire TV sidebar and splash refinements
- Right while drawer is open closes it and restores prior film/content focus. OK/Enter activates the highlighted destination.
- Film details do not show the permanent icon rail or the overlay drawer; Back returns to the selected film.
- Narrow browsing rail remains a visual navigation hint and cannot steal focus.
- Opening splash image has one clean “BROUGHT BY PIJIN” caption.
- No changes to playback, authentication, profiles or updates; package ID and permanent signing key are unchanged.


## v1.0.2 — Reliable Firestick held-D-pad scrubbing

- Recognises held Left/Right by a 330 ms timer rather than relying solely on remote key-repeat events.
- Short taps remain exactly ±10 seconds.
- Scrub position is an integral of wall-clock held time: UI lag does not diminish seeking speed.
- Speed ramp: 5x (0–0.5s), 15x (0.5–1.5s), 30x (1.5–3s), 60x (3–4.5s), 120x (4.5–6.5s), 240x (>6.5s).
- A single seek is committed upon release; the player resumes its previous play/pause state.
- This is scrubbing of the timeline, not video decoding at 240x. Dedicated FF/RW remains unchanged.
- Player layout, app ID, signing setup, accounts and updater remain unchanged.


## v1.0.3 — Faster held-D-pad scrub ramp

- Tap **Right** / **Left**: advance/rewind precisely 10 seconds (unchanged).
- Hold for **0–0.5 seconds**: 15x timeline scrubbing.
- Hold for **0.5–1.0 seconds**: 60x.
- Hold for **1.0–1.5 seconds**: 120x.
- Hold for **1.5 seconds and longer**: 240x.
- Holding for three seconds from first button-down moves about **7m 37.5s** of film, provided sufficient duration remains.
- Elapsed time is measured from the first key-down; the 330 ms hold-detection timer does not reset the ramp. Scrub distance uses cumulative wall-clock time, not frame or repeat-event count.
- While held, the timestamp becomes larger and bold and the speed badge is larger; the controls return to their usual minimalist style on release.
- A single seek happens on release, restoring the previous play/pause state. These are *timeline seeking* speeds, not decoded video playback at 240x.
- Existing physical media fast-forward/rewind modes (2x / 4x / 8x), quality preferences, account data and updater remain unchanged.
- App ID `com.example.einthusantv` retained; versionCode **25**, versionName **1.0.3**. Install using your existing signing key for an in-place upgrade.
- Source-level validation alone is not proof of a successful Android build or Firestick test; build with the supplied GitHub Actions workflow and verify on device.
