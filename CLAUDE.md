# CLAUDE.md

Notes for Claude sessions in this repository.

## What this is

Internet radio for Android without ads: favorites in a grid, search via
radio-browser.info, three stations to start with (`Station.DEFAULTS`). Kotlin +
Compose + Media3, one module `:app`, `minSdk 37`. No backend. The README describes
what the app does. Everything is in English: code, comments, app, issues.

## Commands

JDK 25 or newer and the Android SDK (`sdk.dir` in `local.properties`).

```sh
CI=true ./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug  # as in CI, before every commit
RADIO_LIVE=1 ./gradlew :app:testDebugUnitTest --rerun --tests '*LiveTest*'  # asks the real stations
./gradlew installDebug && adb logcat -s ExoPlayerImpl AndroidRuntime        # onto the connected phone
```

## Dependencies

- Nothing is pinned: plugins and libraries are on `"+"`, a filter in the build files
  lets only stable versions through. If a new version breaks something, adapt the
  code instead of pinning.
- No dependencies besides AndroidX (including Media3); keep it that way.

## Architecture

- `stream/AdCut`: takes the ICY stream apart, drops blocks marked as ads and puts it
  back together; pure logic, tested.
- `stream/Recorder`: records the songs of one connection in memory and hands each to
  `Songs` once it is over, marked as complete or not.
- `stream/AdCutDataSource`: puts both between HTTP and ExoPlayer; files pass through.
- `Songs`: the saved songs (`filesDir/songs`), for offline playback and in place of ads.
  Their `mediaId` starts with `song:`; the service then plays files instead of a stream.
- `stream/TitleRenderer`: reports the song titles, instead of Media3's `MetadataRenderer`.
- `RadioService`: `MediaLibraryService` with ExoPlayer (background, Bluetooth,
  Android Auto). The UI only talks to it through a `MediaController`.
- `Stations`: favorites (`filesDir/favorites.json`) and the latest search hits; the
  service looks up the station for a `mediaId` there. `Directory` is the search.
- `Covers`: cover for a song title via the iTunes search; the service sets it as
  `artworkUri`, so it also shows on the lock screen. `ui/Picture` loads images.
- `Widget`: `RemoteViews` in two widths, redrawn by the service on changes only; its
  button sends the play/pause key to the service.
- `Updater`: self-update from GitHub releases; disabled in debug builds. `UpdateJob`
  runs it once a day while the phone lies idle.
- `RadioApp`: what they share (stations, ad being skipped, updater).

## Pitfalls

- After connecting, some stations send their own name for up to 20 seconds of audio and
  only then the title of the song that is already playing (as of 2026-12). Hence
  `Recorder.SETTLE_S`: no song counts as heard from its start before that.
- During news and talk many stations send "Station - Slogan" as the title for minutes.
- Ads are recognizable by metadata only: AdsWizz `adw_ad='true'`, streaMonkey
  `AdCreativeId='...'` (as of 2026-12). Both insert them on connecting, though not
  every time. Reconnecting helps only by chance, do not rely on it.
- With `Station.USER_AGENT` no ad came in 18 of 18 attempts, with Android and browser
  user agents mostly one did. This may change: `LiveTest` checks both.
- The declared bitrate is only approximate for AAC: do not derive time from bytes
  over long periods.
- After a disconnect ExoPlayer reconnects a live stream only once its buffer is
  empty; so the large buffer also bridges gaps in reception.
- While playing in the background the player must not fall into `STATE_IDLE`: the
  service would lose the foreground and could not start again. Hence `Stubborn`.
- While paused, data keeps flowing even if the player no longer reads: the kernel
  accepts megabytes. Only `player.stop()` disconnects; the service does so after
  30 seconds.
- Any renderer that keeps the default `getDurationToProgressUs` makes the player wake up
  every 10 ms despite dynamic scheduling. Hence `TitleRenderer`: 4.3 instead of 6.8 s of
  CPU per minute (Pixel 11 Pro, screen off).
- Media3 lets a controller only read unless it can see its app and finds it trusted;
  without `<queries>` in the manifest the watch shows the song but cannot pause.
- The search leaves out HLS stations: their streams carry neither titles nor ad
  markers, and the player would need another module.
- Leave the title of a `MediaItem` empty, otherwise it hides the song title.
- After a self-update the app cannot go on playing by itself: Android 17 ignores the audio
  focus request of a service started from `MY_PACKAGE_REPLACED` (tried 2026-12).
- Self-update without a prompt needs `UPDATE_PACKAGES_WITHOUT_USER_ACTION` in the
  manifest in addition to `USER_ACTION_NOT_REQUIRED`.

## Workflow

- Every change starts with a GitHub issue. Branch `<issue>-<slug>` from `main`, pull
  request with `Closes #<issue>`. Never push to `main` directly.
- Pull requests (Dependabot's too) merge automatically (squash) once CI and the
  "Linked ticket" check are green; drafts and forks do not.
- Versions exist only as git tags `vX.Y.Z`. Every merge to `main` gets the next patch
  version; never change version numbers in files. Minor/major: Actions -> Release.
- After every tag the CI job `publish` attaches the APK and `version.json` to the
  GitHub release. The app reads both, so keep their names.
- The APK is always signed with the same key (secret `SIGNING_KEYSTORE`); with another
  one users would have to uninstall first.
- Details: CONTRIBUTING.md.
