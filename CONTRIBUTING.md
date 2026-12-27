# Mitarbeit

## Ablauf

1. Jede Änderung beginnt mit einem Ticket (Issue): Fehlermeldung oder Idee.
2. Gearbeitet wird auf einem Branch zum Ticket. `gh issue develop <nr> --checkout`
   legt `<nr>-<titel>` an.
3. Pull Request gegen `main` öffnen. Der Check _Tickets_ verknüpft das Ticket
   (`Closes #<nr>`); ein Pull Request ohne Ticket schlägt fehl.
4. Die CI läuft bei jedem Pull Request. Sind alle Checks grün, merged
   _Auto-merge_ ihn per Squash. Solange er nicht fertig ist, als Entwurf
   (Draft) öffnen.
5. Der Merge schließt das Ticket. `main` ist immer der letztgültige Stand
   (trunk-based development).

## Versionen und Releases

- Versionen folgen [Semantic Versioning](https://semver.org) und existieren
  nur als Git-Tags (`vMAJOR.MINOR.PATCH`).
- Die CI versieht jeden Merge auf `main` mit der nächsten Patchversion.
- Ein Release fasst alles seit dem letzten zusammen:
  _Actions → Release → Run workflow_, dann `minor` oder `major` wählen. Der
  Workflow taggt `main` und veröffentlicht ein GitHub-Release mit den
  gemergten Pull Requests und geschlossenen Tickets.

## Entwicklung

JDK 25 oder neuer und das Android-SDK (`sdk.dir` in `local.properties`). Vor jedem
Commit, wie in der CI:

```sh
CI=true ./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

`CI=true` macht jede Kotlin-Warnung zum Fehler, Lint-Warnungen sind es immer
(`app/lint.xml`).
