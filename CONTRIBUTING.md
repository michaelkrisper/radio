# Contributing

## Workflow

1. Every change starts with an issue: a bug report or an idea.
2. Work happens on a branch for that issue. `gh issue develop <no> --checkout`
   creates `<no>-<title>`.
3. Open a pull request against `main`. The _Tickets_ check links the issue
   (`Closes #<no>`); a pull request without an issue fails.
4. CI runs on every pull request. Once all checks are green, _Auto-merge_
   squash-merges it, except for pull requests from forks, which the maintainer
   merges by hand. Open unfinished work as a draft.
5. Merging closes the issue. `main` is always the current state (trunk-based
   development).

## Versions and releases

- Versions follow [Semantic Versioning](https://semver.org) and exist only as git
  tags (`vMAJOR.MINOR.PATCH`).
- CI gives every merge to `main` the next patch version and publishes it as a
  GitHub release with the signed APK. Installed apps update themselves from there.
- For a minor or major version run _Actions → Release → Run workflow_. It tags
  `main`, publishes a release listing the merged pull requests and closed issues,
  and has CI attach the APK.

## Development

JDK 25 or newer and the Android SDK (`sdk.dir` in `local.properties`). Before every
commit, as in CI:

```sh
CI=true ./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

`CI=true` turns every Kotlin warning into an error; lint warnings always are
(`app/lint.xml`).
