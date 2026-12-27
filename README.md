# Radio

Internet radio for Android without ads: your favorite stations in a grid, one tap to
play.

[![CI](https://github.com/michaelkrisper/radio/actions/workflows/ci.yml/badge.svg)](https://github.com/michaelkrisper/radio/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/michaelkrisper/radio?label=release)](https://github.com/michaelkrisper/radio/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android 17+](https://img.shields.io/badge/Android-17%2B-3ddc84?logo=android&logoColor=white)

**[Download radio.apk](https://github.com/michaelkrisper/radio/releases/latest/download/radio.apk)**

<p align="center">
  <img src="docs/favorites.png" width="300" alt="Favorites as a grid of station logos, below a bar with cover, song title and pause button">
  &nbsp;&nbsp;
  <img src="docs/search.png" width="300" alt="Station search with filters for country and sort order and a heart next to each station">
</p>

## Features

- **Skips ads** that stations mark in their stream and fills the gap with music
- **Saves the songs** you hear, to play them again later, even without reception
- **Tens of thousands of stations** from the free directory
  [radio-browser.info](https://www.radio-browser.info), by name or country, sorted by
  clicks, votes or trend
- **Favorites in a grid** with station logos
- **Covers** of the current song, on the lock screen as well
- **Widget** to start and stop: 1x1, or wider with station and song
- **System media controls:** notification, lock screen, headphones, Android Auto
- **Keeps playing** through gaps in reception
- **Updates itself** from the GitHub releases, no store needed
- **No account, no tracking, no backend**

## Install

1. Open the [download link](https://github.com/michaelkrisper/radio/releases/latest/download/radio.apk)
   on your phone (Android 17 or newer).
2. Tap the downloaded file and choose _Install_. The first time, Android asks
   whether your browser may install apps.

From then on the app keeps itself up to date. It looks for a new version when opened
and once a day while the phone lies idle, and installs it right away. That closes the
app: if it was playing, press play again. For the first update Android asks once whether
the app may install updates. Google Play Protect may want to scan a version it does not
know yet.

## Usage

- Tap a station to play it, tap again to pause.
- _Find stations_ opens the search. A tap plays a station, the heart adds it to the
  favorites.
- Press and hold a favorite to move it to the front or remove it, or to play its saved
  songs offline.
- The note icon lists all saved songs. A tap plays one right away and goes on with
  others in random order, _Shuffle_ picks the first one as well. The heart puts a song on
  top and protects it from being cleared away, press and hold to delete it.
- For the widget, press and hold the home screen, choose _Widgets_, then _Radio_.
  Drag its edge to make it wider.

## Saved songs

Every song is saved while you listen, as received. A station announces its songs by
title: from one title to the next the app takes a song to be complete. As stations fade
songs into each other, a second or two of the next one or a few words of the host may be
on it. Songs you joined late, left early or that an ad cut off are marked _incomplete_
and replaced as soon as a more complete version is streamed.

They take up to 4 GB, about 1200 songs at 128 kbit/s. After that incomplete ones make
room, the shortest first, then the oldest. A song with a heart always stays. Songs from
stations that send no titles cannot be saved.

## How ads are skipped

Stations send the song title within the audio stream. The big ad systems mark their
ads in the same place, and the app drops everything between those markers. Three cases:

- **No ad at all:** whether ads are inserted on connecting depends on how a player
  identifies itself. For the way this app does, mostly none are.
- **Short gap:** some stations send an ad faster than real time. The music simply
  starts a moment later.
- **Long gap:** others send it in real time. Meanwhile the app plays a random saved song
  of the same station, then continues where the ad ended, a few minutes behind live.
  Until a first song has been saved, up to 30 seconds of silence remain.

Ads a station does not mark, such as those read by the host, cannot be recognized.

## Data usage and privacy

At 128 kbit/s an hour of listening takes about 60 MB. After half a minute of pause
the app disconnects from the station.

The app talks to these services only:

| Service | What for | What it receives |
| --- | --- | --- |
| the station and the host of its logo | audio stream, logo | a normal request |
| radio-browser.info | station search | search term, country |
| Apple iTunes search | covers | artist and title of the song |
| GitHub | updates | a normal request |

Saved songs stay on the phone and are for private use only. Uninstalling the app deletes
them.

## Build

JDK 25 or newer and the Android SDK (`sdk.dir` in `local.properties`):

```sh
./gradlew installDebug
```

Kotlin, Jetpack Compose and Media3, no libraries besides AndroidX. Debug builds do not
update themselves. For how changes get in, see [CONTRIBUTING.md](CONTRIBUTING.md).

## License

[MIT](LICENSE). This project is not affiliated with any station. Station names, logos
and covers belong to their owners; the app loads them from the web at runtime.
