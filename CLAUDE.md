# CLAUDE.md

Hinweise für Claude-Sessions in diesem Repository.

## Was das ist

Internetradio-App ohne Werbung, drei feste Sender (`Station.kt`). Kotlin + Compose
+ Media3, ein Modul `:app`, `minSdk 34`. Aufgebaut wie momo-apk. Kein Backend: der
Server liefert nur das APK. Die README beschreibt, was die App tut.

## Befehle

JDK 25 oder neuer und Android-SDK (`sdk.dir` in `local.properties`).

```sh
CI=true ./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug  # wie die CI, vor jedem Commit
RADIO_LIVE=1 ./gradlew :app:testDebugUnitTest --rerun --tests '*LiveTest*'  # fragt die Sender echt
./gradlew installDebug && adb logcat -s ExoPlayerImpl AndroidRuntime        # aufs angesteckte Handy
```

## Abhängigkeiten

- Nichts gepinnt: Plugins und Bibliotheken stehen auf `"+"`, ein Filter in den
  Build-Dateien lässt nur stabile Fassungen durch. Bricht eine neue Version etwas,
  wird der Code angepasst, nicht gepinnt.
- Außer AndroidX (samt Media3) keine Abhängigkeit; so lassen.

## Nicht im Repo (gitignored, nie committen)

- `app/src/main/assets/update.json`: Zugang zu radio.krisperapps.de für das
  Selbst-Update (`{"user","pass"}`). Ohne sucht die App keine Updates.

## Architektur

- `stream/AdCut`: nimmt den ICY-Strom auseinander, verwirft als Werbung markierte
  Blöcke und setzt ihn wieder zusammen; reine Logik, getestet.
- `stream/Songs`: Vorrat ganzer Songs je Sender (Cache), Ersatz für Werbung.
- `stream/AdCutDataSource`: hängt beides zwischen HTTP und ExoPlayer.
- `RadioService`: `MediaLibraryService` mit ExoPlayer (Hintergrund, Bluetooth,
  Android Auto). Die Oberfläche spricht nur über einen `MediaController` mit ihm.
- `RadioApp`: was beide teilen (Einschlafzeit, Werbung läuft, Updater).

## Fallen

- Werbung erkennt nur die Metadaten: FFH `adw_ad='true'`, Antenne Vorarlberg
  `AdCreativeId='...'` (Stand 2026-12). Beide schieben sie beim Verbinden ein,
  nicht jedes Mal. Neu verbinden hilft nur zufällig, nicht darauf bauen.
- Mit `Station.USER_AGENT` kam bei 18 von 18 Versuchen keine Werbung, mit Android-
  und Browser-Kennung meistens. Kann sich ändern: `LiveTest` prüft beide Wege.
- Der ExoPlayer verbindet einen Livestrom nach einem Abriss erst neu, wenn sein
  Puffer leer ist; der große Puffer überbrückt also auch Funklöcher.
- Der Player darf im Hintergrund nicht in `STATE_IDLE` fallen: der Dienst verlöre
  den Vordergrund und dürfte nicht wieder anlaufen. Daher `Stubborn`.
- Den Titel eines `MediaItem` leer lassen, sonst verdeckt er den Songtitel.
- Selbst-Update ohne Rückfrage braucht `UPDATE_PACKAGES_WITHOUT_USER_ACTION` im
  Manifest, zusätzlich zu `USER_ACTION_NOT_REQUIRED`.

## Ablauf

- Jede Änderung beginnt mit einem GitHub-Issue. Branch `<issue>-<slug>` von
  `main`, Pull Request mit `Closes #<issue>`. Nie direkt auf `main` pushen.
- Pull Requests (auch die von Dependabot) mergen automatisch (Squash), sobald CI
  und der Check „Linked ticket" grün sind; Entwürfe nicht.
- Versionen gibt es nur als Git-Tags `vX.Y.Z`. Jeder Merge auf `main` bekommt die
  nächste Patchversion; nie Versionsnummern in Dateien ändern. Minor/Major:
  Actions -> Release.
- Deploy: nach jedem Tag baut die CI (Job `publish`) das APK und legt es mit
  `version.json` nach radio.krisperapps.de (Basic-Auth, `/etc/caddy/radio-access`).
- Signiert wird immer mit demselben Schlüssel (Secret `SIGNING_KEYSTORE` =
  `~/.android/debug.keystore` des Laptops); ein anderer verlangt Deinstallieren.
- Details: CONTRIBUTING.md.
