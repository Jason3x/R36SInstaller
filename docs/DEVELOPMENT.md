# R36S Installer: developer notes

## Flow

| Step | What |
|---|---|
| 1 | System: `data/OsTarget.kt` says where each system's releases live and which release files are card images |
| 2 | Image: `data/GitHub.kt` lists the newest release(s) and their checksums; `data/Downloader.kt` downloads (resumable); a local file can be picked instead |
| 3 | Write: `flash/FlashSession.kt` prepares the image and hands it to EtchDroid's writer; `flash/ImageProvider.kt` decompresses it on the fly (`data/ImageReader.kt`) so it is never unpacked on the phone |
| 4 | DTB and panel: `dtb/BootFs.kt` opens the card's FAT boot partition, `OsDetector` (in `dtb/Strategies.kt`) recognises the system, and one flow per system edits it |

`MainViewModel.kt` holds the state of both tabs; `ui/` is Jetpack Compose. Every write to a card
goes through `ask(...)` first, which shows what is about to be written.

## Desktop app (Windows / macOS)

`desktop/` is its own Gradle project (Compose Desktop, Gradle 8.14), not a module of the Android build.
`desktop/build.gradle.kts` copies at build time what both apps share: the Android-free files of `data/`, `dtb/`,
`usb/RawDisk.kt`, `de/waldheinz/`, `ui/Theme.kt`, `ui/DtbScreen.kt` (with its few Android lines swapped, see `syncShared`) and every
`values*/r36_strings.xml` (read at run time by `Strings.kt`; `R.string.x` constants are generated). **A change to those files in
the Android app is a change to the desktop app**; keep them free of `android.*` imports (the desktop build fails otherwise).

Desktop-only code, in `desktop/src/main/kotlin/`:

| File | What |
|---|---|
| `MainViewModel.kt` | Same state names as the Android one, so `DtbScreen` is shared; download, write job, mount lookup |
| `InstallScreen.kt`, `Main.kt` | The Install and About screens, the window |
| `Disks.kt` | Lists only USB / SD disks that are not boot or system disks (PowerShell `Get-Disk`, `diskutil`, `lsblk`) |
| `DiskWriter.kt` | Write (padded to 4 KiB) and read-back check; `WriterHelper` is the elevated process |
| `Elevation.kt` | UAC (`Start-Process -Verb RunAs`), `osascript ... with administrator privileges`, `pkexec`; finds the mounted boot partition |
| `DirBootFs` (in `dtb/`, shared) | `BootFs` over the folder the OS mounted, so the DTB step needs no elevation |

The GUI never writes to a disk. It saves a job file and starts the helper elevated (the installed app's own launcher with
`--writer-helper`); the helper checks again that the target is still in `Disks.list()`, cleans the disk (`diskpart clean` /
`diskutil unmountDisk`), writes and verifies, and reports through a progress file. The tests write to plain files
(`-Dr36.testFileDevice=true`). Nothing in the Windows and macOS paths could be run on a real disk where this was written.

## Adding a system

1. A value in `OsTarget` (repository, how to tell its images, accent colour).
2. How its card is recognised: `OsDetector.detect`.
3. Its flow in `dtb/Strategies.kt`, its panel in `ui/DtbScreen.kt`, its branch in `MainViewModel.chooseCardOs` (Android **and** `desktop/src/main/kotlin/MainViewModel.kt`).
4. Its strings in the six `res/values*/r36_strings.xml`, its credit in `README.md` and `THIRD-PARTY.md`.
5. A test on a card in `app/src/test/`.

## Tests

`./gradlew testFossDebugUnitTest`. Tests that need FAT cards read them from `TEST_CARDS`
(`tools/make-test-cards.sh` builds them from the systems' repositories) and are skipped without it.
Hardware (a USB reader, a real card, a console) is not covered: try each system on a spare card.

## Gotchas

- A FAT whose two copies differ is read anyway (Android marks the volume clean in FAT 0 only); the
  first write brings them back in step.
- dArkOSen has folders whose names differ only by case; `RawFat` reads them where fat32-lib refuses.
- Never close another image stream when a new one opens: EtchDroid reads the image more than once
  (write, then verification), and doing so ends the write with "Remote error: Superseded".
