# Full check

One run before every commit. It takes 25–40 minutes on the emulator.

```bash
SEEDS="881 882" zsh tools/check/check.sh > check.log 2>&1
grep -E "tests |uitests|FAIL|monkey=|crashes|SAME|DIFF|warnings=|release=|missing|graph=" check.log
```

What a clean run shows:

| Line | Meaning |
|---|---|
| `tests N failures 0` | unit tests |
| `uitests ('N', '0')` | UI tests (`uitest` build, own package) |
| `monkey=0`, `crashes 0` | random taps and swipes ([../monkey](../monkey)) with no crash |
| `DL_SAME` | the phone's Download folder is as it was |
| `LIST_SAME`, `CONTENT_SAME` | the debug app's data is back exactly as it was |
| `warnings=0` | no compiler warnings |
| `release=0` | the release build works |
| `missing_members=0` (twice) | no field or method the code uses is missing from the finished APKs ([missing_members.py](missing_members.py)): first the debug build, then release and uitest |
| `graph=0` | code graph updated (only when graphify is installed) |

## How it works

1. Unit tests, then the debug build.
2. `backup.sh` saves the debug app's data (databases, files, settings) with `run-as`. Then the new debug build is
   installed over it.
3. UI tests and the monkey run with the seeds from `SEEDS`. Then crashes from logcat, and the exceptions the app caught
   under its own log tag.
4. `restore.sh` removes the files the check added, puts the saved data back and compares both the file list and the
   contents with the backup.
5. Warnings (a forced Kotlin compile), the release build, the scan for missing fields and methods, the graph.

**Do not stop it midway.** Between steps 2 and 4 the debug app holds test data. If a run dies anyway, run
`zsh tools/check/restore.sh` by hand.

## Settings

All in [env.sh](env.sh) and can be set from outside: `ANDROID_SERIAL` (default `emulator-5554`), `APP` (the debug
package), `ADB`, `JAVA_HOME`, and `CHECK_DIR` for logs and the data backup (default `~/.cache/opum-browser-check`,
outside the build folders so a Gradle clean cannot remove the backup).

Use a new pair of seeds each run, so the monkey taps somewhere new.
