# R36S Installer — Android, Windows and macOS

![Platform](https://img.shields.io/badge/Platform-Android%20%7C%20Windows%20%7C%20macOS-green)

<p>
  <img src="https://img.shields.io/badge/-Supported%20systems-555555?style=flat" alt="Supported systems"><br>
  <img src="https://img.shields.io/badge/-ArkOS4Clone-blue?style=flat" alt="ArkOS4Clone"> <img src="https://img.shields.io/badge/-dArkOS4Clone-blue?style=flat" alt="dArkOS4Clone"> <img src="https://img.shields.io/badge/-dArkOSen-blue?style=flat" alt="dArkOSen"><br>
  <img src="https://img.shields.io/badge/-ROCKNIX-blue?style=flat" alt="ROCKNIX"> <img src="https://img.shields.io/badge/-ZyperOS-blue?style=flat" alt="ZyperOS"> <img src="https://img.shields.io/badge/-Zenith-blue?style=flat" alt="Zenith"><br>
  <img src="https://img.shields.io/badge/-PaperPlane-blue?style=flat" alt="PaperPlane"> <img src="https://img.shields.io/badge/-X7%20Game-blue?style=flat" alt="X7 Game"> <img src="https://img.shields.io/badge/-muOS-blue?style=flat" alt="muOS"> <img src="https://img.shields.io/badge/-AndR36oid-blue?style=flat" alt="AndR36oid"> <img src="https://img.shields.io/badge/-TreeFrogUI-blue?style=flat" alt="TreeFrogUI"> <img src="https://img.shields.io/badge/-Project%20Arcadia-blue?style=flat" alt="Project Arcadia">
</p>

![Writer](https://img.shields.io/badge/Android%20writer-EtchDroid-orange)
![License](https://img.shields.io/badge/License-GPL--3.0-lightgrey)

Put **ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS or AndR36oid** on a microSD card straight from your phone, then set your console's DTB or screen panel on the card: the steps of each system's own tool, with no computer and no root.
All you need is a USB card reader. The same app also exists for **Windows and macOS**.

[🇫🇷 Version française](README.fr.md)

---

## ✨ Features

- 🎮 **Twelve systems** — ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS and AndR36oid, with the card images for the R36S family
- ⬇️ **Latest release, checked** — downloaded from the system's GitHub repository (resumable), SHA-256 verified when the release publishes one
- 💾 **Write over USB (OTG)** — no root, written and read back to catch a faulty card or reader (the check can be switched off)
- 📦 **Image never unpacked on the phone** — `.img`, `.img.xz`, `.img.gz`, `.zip`, `.7z` and split archives (`.7z.001`, …) are decompressed on the fly, so only the download needs room (4.3 GB for ArkOS4Clone instead of 17 GB)
- 🖥️ **DTB and screen, right after the write** — the app opens the card's boot partition, recognises the system and offers that system's own flow. It also works on a card that is already written
- 🧪 **Pre-releases** — ZyperOS and AndR36oid can show them with a switch, and Zenith, PaperPlane and X7 Game show their **beta versions** with their own switch
- 🛡️ **Every change is confirmed** — a message names what is about to be written
- 🧰 **Repair the card** — removes the files a cut-short write left damaged (`cluster N is free`)
- 🔌 **Unplug-proof** — unplugging and replugging the reader is recovered from
- 🧹 **Self-cleaning cache** — downloaded files are deleted afterwards, leftovers older than 12 h at launch
- 🧭 **Pick your console first** — R36S and RK3326 clones, or MIPS clones (R36SX, SF3000, GB350): the Consoles tab then shows only the systems made for it, with an "All systems" choice if you are not sure (Android)
- 🐸 **TreeFrogUI tile** (Consoles tab) — for Hichip MIPS handhelds (R36SX, R36HD, SF3000 family, GB350), not the RK3326 R36S: restores the console's stock card backup, then downloads the latest [TreeFrogUI](https://github.com/tzubertowski/TreeFrogUI) and copies it to the card (Android only)
- 🕹️ **Project Arcadia tile** (Consoles tab) — only for the R36S V2.7 clone with the HiChip E3100 chip (not RK3326, not Allwinner A33): installs [Project Arcadia](https://github.com/mehuljain866/Project-Arcadia) (Debian system, GPLv3) on the console's own card or on a new card, downloading its files from the author's GitHub releases, then update it, add your games, download covers, collect logs, check the card or go back to the console's own system (Android only). The extra PC features of the author's Windows app (USB 2nd screen, Stream Deck macro editor, web/cinema bundler, Store) need that app; the console itself, wired Xbox 360 XInput and MTP work without it
- 🌍 **41 languages** — follows your phone's language, the same list as EtchDroid

---

## 📱 Screenshots

<p align="center">
  <img src="docs/screenshots/install-systems.png" width="200" alt="Choose a system">
  <img src="docs/screenshots/dtb-rocknix.png" width="200" alt="ROCKNIX">
  <img src="docs/screenshots/dtb-zyperos.png" width="200" alt="ZyperOS">
  <img src="docs/screenshots/dtb-darkosen.png" width="200" alt="dArkOSen">
</p>
<p align="center">
  <img src="docs/screenshots/dtb-arkos4clone.png" width="200" alt="ArkOS4Clone">
  <img src="docs/screenshots/dtb-darkos4clone.png" width="200" alt="dArkOS4Clone">
  <img src="docs/screenshots/dtb-andr36oid.png" width="200" alt="AndR36oid">
  <img src="docs/screenshots/install-systems-2.png" width="200" alt="Systems list">
</p>

From left to right: system choice, then the DTB and screen tab for ROCKNIX, ZyperOS, dArkOSen, ArkOS4Clone, dArkOS4Clone and AndR36oid, and the rest of the systems list.

---

## 🚀 Installation

1. Download **`R36SInstaller.apk`** from the [releases page](../../releases/latest) and open it on your phone (allow installs from unknown sources)
2. Plug a USB card reader with your microSD card into the phone
3. Open **R36S Installer**, pick a system and follow the steps

Needs Android 8.0 or newer and USB OTG. The phone's own card slot can't be written without root: it has to be a USB reader.

### 🖥️ Windows and macOS

1. Download **`R36SInstaller-Windows-portable.zip`** (Windows 10/11), or **`R36SInstaller-macOS-AppleSilicon.dmg`** / **`R36SInstaller-macOS-Intel.dmg`** (macOS, by processor) from the [releases page](../../releases/latest)
2. On Windows, unzip it anywhere (a USB stick works): there is no installer, the app carries its own Java. On macOS, open the `.dmg` and drag **R36S Installer** to Applications. Plug in the card reader
3. Pick a system, an image and **your card** (only USB / SD readers are listed, never the disk the computer runs from), confirm the erase warning and let the write run (on Windows, **the app must be started as administrator**: right-click `R36S Installer.exe` → **Run as administrator**; on macOS it asks for your password when the write starts)
4. The DTB / screen tab then works on the card's boot partition as your computer shows it

Settings and downloads stay in your user profile, not next to the app.

The apps are **not code-signed**: Windows SmartScreen says "Windows protected your PC" (More info → Run anyway); on macOS, right-click the app → Open the first time (or System Settings → Privacy & Security → Open Anyway). Writing a card needs administrator rights on both systems. On Windows, always start the app with **right-click → Run as administrator**; on macOS, the system asks for your password.

---

## 📋 Systems

| System | Repository | What the app does with the card |
|--------|------------|---------------------------------|
| **ArkOS4Clone / dArkOS4Clone** | `lcdyk0517/arkos4clone` | `dtbTools`' flow: console picked from a list → kernel **4.4** → battery driver → optional overclock. It cleans the root, copies the console's folder, the kernel `Image` and the logo, and patches `boot.ini`. The 5.10 kernel is not offered: the console stays on a blinking cursor with it |
| **dArkOSen** | `djparentx/dArkOSen-R36S` | Variant (R36S, Clone, Soy Sauce) → board from `dtb/<variant>/`, boot pictures from `dtb/images/<resolution>` and a marker file, as `select_device` does. The files it replaces are saved in `select_device backup` |
| **ZyperOS** | `tarikbc/ZyperOS` | Recognised by its partition name (`R36SBOOT`). The console is picked from tiles grouped by family (original R36S, R36S Plus, brands, clones) and written as `zy_panel=`, `zy_clone=`, `zy_handheld=` and `zy_board=` in `r36s-boot.txt`. The list is read online (built-in copy offline) and checked against the card's `overlays/` |
| **Zenith** | `zenmode-adri/Zenith` | Image `.img.gz` of the RK3326 card (the `.tar` next to it is for the console's own updater). The latest build is flagged as a pre-release, so the **beta versions** switch shows it. The card boots the R36 Ultra's device tree: the console is picked by brand from Zenith's own list of 86 models, and only the `FDT` line of `extlinux/extlinux.conf` changes (old copy kept in `extlinux/backups`). Other `.dtb` files found on the card are offered too |
| **PaperPlane** | `PaperPlaneOS/paperplane` | One image per console, so there is nothing to set in the DTB tab: pick the image of your console in the list. Only the RK3326 images (A10 Mini V4, R36S, R36S universal, R36H Pro Max) are shown; the Allwinner H700 ones (Anbernic RG…) are hidden. The first release is a beta, shown with the **beta versions** switch. *R36S universal is for genuine R36S boards with Panel 4: on a clone its image can damage the device* |
| **X7 Game** | `MarsInsanity/X7Game` | For the **R36SX** clones (SF3000 / GB350 chip), not for the RK3326 consoles. It starts from the TF1 card and never touches the console's internal memory. Each release has two images, `x7game-r36sx-…img.zip` (V2.6 firmware) and `x7game-r36sx-v27protected-…img.zip` (V2.7 / V3.0): start with the first one, the wrong one does no harm. Nothing to set in the DTB tab. All its releases are release candidates, shown with the **beta versions** switch |
| **muOS** | `laurorual/MustardOS-R36S-port` | **Unofficial port** of MustardOS (muOS) to the R36S / R35S, not made or supported by the MustardOS team (questions go to the port's own issues). Image `.img.xz`; the `.p2.img.gz` next to it is the firmware update the console installs by itself, so it is not offered. Without a choice it starts for the **Panel 0** screen. The DTB tab reads the card's own `models.txt` and does what the port's `select-model` script does: it copies the model's U-Boot file and writes `model.txt`. Models other than Panel 0 are experimental. Its code is MIT, but the MustardOS name and themes and some cores are non-commercial: the firmware must not be sold |
| **AndR36oid** | `andr36oid/releases` | Console, then profile, from the card's own `andr36oid-profiles.txt`: the profile's device trees and boot pictures go to the root of BOOT. **Hotfixes** and **kernel updates** are fetched for the card's exact build, checked against their SHA-256 and read back |
| **ROCKNIX** | `ROCKNIX/distribution` | ROCKNIX detects the console by itself, so only the **screen** is chosen. The panel files are fetched when the page opens and shown as tiles (R36S original, R36S clones, other brands); the chosen one is written as `overlays/mipi-panel.dtbo`, the old one kept as `.orig`. A `.dtbo` of your own can also be picked |
| **TreeFrogUI** | `tzubertowski/TreeFrogUI` | For the Hichip **MIPS** consoles (R36SX, R36HD, SF3000 family, GB350), not for RK3326. Pick the model; the app can first restore the console's stock backup, then puts TreeFrogUI on the card. |
| **Project Arcadia** | `mehuljain866/Project-Arcadia` | Only for the **R36S V2.7 clone** (HiChip E3100). Installs on the console's own card or on a new card, then update, add games, download covers, collect logs, check the card, or go back to the console's own system. |

The app sends nothing about you or your phone. It downloads the systems' releases from GitHub, the console lists from their repositories, and the AndR36oid hotfixes and kernels from andr36oid's.

Not here yet: updating an AndR36oid card in place with the new partition layout (andr36oid's own [Android flasher](https://github.com/andr36oid/andr36oid_sdflasher) does it; a mistake there erases saves, so it is not ported without a spare card to test on).

---

## 💡 Tips

**Black screen on ROCKNIX?** Pick your screen again in the DTB tab: the 2024 R36S models need a `mipi-panel.dtbo` that matches their panel.

**Black screen on ZyperOS?** Pick your console (or its board) again in the DTB tab; a card made for another handheld is flagged.

**`cluster N is free` error?** A write was cut short and left a damaged file. Use **Repair the card**, then run the step again.

**The boot partition doesn't show up?** Re-plug the reader after the write so Android mounts it, then choose its root.

---

## 📂 Repository content

| Path | Contents |
|------|----------|
| `app/src/main/java/com/jason3x/r36sinstaller/` | The app: screens (`ui/`), releases, download and image reading (`data/`), the image served to the writer and the write session (`flash/`), the card reader (`usb/`) |
| `…/dtb/` | The card's FAT boot partition (`BootFs`, with `RawFat` for folders whose names differ by case only) and each system's flow (`Strategies.kt`, AndR36oid's hotfixes and kernels in `AndrExtras.kt`) |
| `app/src/main/java/eu/depau/etchdroid/` | EtchDroid's USB writer and its screens |
| `app/src/main/java/io/github/jason3x/zyperflasher/` | Jason3x's additions to EtchDroid's writer (options such as the verification switch) |
| `app/src/main/java/de/waldheinz/` | fat32-lib, with one fix (see [THIRD-PARTY.md](THIRD-PARTY.md)) |
| `app/src/main/res/values*/r36_strings.xml` | The app's texts in 41 languages |
| `desktop/` | The Windows / macOS app (Compose Desktop): it **reuses the Android app's code** (`data/`, `dtb/`, the DTB screen, the texts) by copying it at build time, and adds the disk list, the administrator writer and the install screen |
| `docs/` | [Development notes](docs/DEVELOPMENT.md) |

---

## 🔧 Build and test

```bash
./gradlew assembleFossOptimized    # app/build/outputs/zyper/fossOptimized/R36SInstaller.apk
./tools/make-test-cards.sh         # FAT test cards built from the systems' repositories
TEST_CARDS=$PWD/testcards ./gradlew testFossDebugUnitTest
```

Windows / macOS app (JDK 21; its own Gradle project in `desktop/`):

```bash
cd desktop
./gradlew test             # writer, disk lists, texts
./gradlew run              # opens the app
./gradlew packageMsi       # on Windows (needs WiX 3)  -> build/compose/binaries/main/msi
./gradlew packageDmg       # on macOS                   -> build/compose/binaries/main/dmg
```

The unit tests run on the JVM (unpacking, FAT handling, each system's flow on test cards); the ones that need cards are skipped without `TEST_CARDS`. `.github/workflows/build.yml` runs the tests and the build on every push, and a weekly workflow refreshes the bundled ArkOS4Clone console list.

**Release:** pushing a tag `v*` builds the APK and creates the release with `R36SInstaller.apk` and its SHA-256; `.github/workflows/desktop.yml` adds the Windows zip and the two macOS `.dmg` files to the same release. The `optimized` build is signed with the debug key so that it installs as is; Android only updates an app over the same key, so set your own keystore in `app/build.gradle.kts` before a release you mean to keep updating, and keep it outside the repository.

---

## 🌍 Languages

The app follows your **system language** automatically: 41 languages, the same list as EtchDroid. Any other language falls back to English. To add or fix one, edit `app/src/main/res/values-xx/r36_strings.xml`.

---

## 📜 Licenses

R36S Installer is free software released under the **[GPL-3.0](LICENSE)**.

| Component | License | Notes |
|-----------|---------|-------|
| R36S Installer (this app) | GPL-3.0 | Derived from EtchDroid, so it must stay GPL-3.0 |
| [EtchDroid](https://github.com/EtchDroid/EtchDroid) | GPL-3.0 | USB writing engine, © Depau and contributors |
| [libaums](https://github.com/magnusja/libaums) | Apache-2.0 | USB mass storage access |
| [fat32-lib](https://github.com/waldheinz/fat32-lib) | LGPL-2.1 | Vendored, with one fix |
| [XZ for Java](https://tukaani.org/xz/java.html) | 0BSD / public domain | `.img.xz` decompression |
| Jetpack Compose, Material 3, AndroidX, Coil, Lottie | Apache-2.0 | UI (Android) |
| Compose Multiplatform | Apache-2.0 | UI (Windows / macOS) |

Everything the app is built from is listed in [THIRD-PARTY.md](THIRD-PARTY.md).

**The systems are not in the app.** ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS and AndR36oid images are downloaded from their authors' releases, and their own licenses and terms apply to them.

> The names ZyperOS and Zyper, and the Zyper mascot and logos, belong to Tarik Caramanico ([NOTICE](https://github.com/tarikbc/ZyperOS/blob/main/NOTICE)). This app names ZyperOS only to say what it installs, and ships none of its artwork. The app's icon is its own.

---

## 🙏 Thanks

- [tarikbc](https://github.com/tarikbc) for [ZyperOS](https://github.com/tarikbc/ZyperOS) and its board list
- [Davide Depau](https://github.com/depau) and the [EtchDroid](https://github.com/EtchDroid/EtchDroid) contributors for the USB writer all of this stands on
- [lcdyk0517](https://github.com/lcdyk0517) for ArkOS4Clone, dArkOS4Clone and `dtbTools`, whose flow the app follows
- [djparentx (Dave)](https://github.com/djparentx) for dArkOSen and its `select_device`
- Christian Haitian for ArkOS and dArkOS, which the clone systems descend from
- [zenmode-adri](https://github.com/zenmode-adri) for [Zenith](https://github.com/zenmode-adri/Zenith), and [lcdyk0517 and AveyondFly](https://github.com/AveyondFly/distribution_rocknix) for AURKNIX, which it builds on
- [PaperPlaneOS](https://github.com/PaperPlaneOS/paperplane) for PaperPlane
- [laurorual](https://github.com/laurorual/MustardOS-R36S-port) for the unofficial muOS port for the R36S, and the [MustardOS](https://muos.dev) team for muOS
- [MarsInsanity](https://github.com/MarsInsanity/X7Game) for X7 Game, built on [NZEUS Deck](https://github.com/nzeuslab/nzeus-deck) and SiarheiVolkau's [linux-hichip](https://github.com/SiarheiVolkau/linux-hichip)
- [tzubertowski](https://github.com/tzubertowski) for [TreeFrogUI](https://github.com/tzubertowski/TreeFrogUI) and the [R36HD and SF3000HD stock backups](https://github.com/tzubertowski/H.OS_stock_backup), [Q-ta-s](https://github.com/Q-ta-s/q-ta-s.github.io/releases) for the SF3000, SF3100, SF3500 and GB350 stock backups, and [SjslTech](https://m.youtube.com/@SjslTech) for the R36SX stock backups (TreeFrogUI tile; TreeFrogUI is CC BY-NC-SA 4.0, non-commercial)
- [Mehul Jain](https://github.com/mehuljain866) for [Project Arcadia](https://github.com/mehuljain866/Project-Arcadia) (built on NZEUS Deck, linux-hichip and nano_j2me)
- The [ROCKNIX](https://github.com/ROCKNIX/distribution) team and the [andr36oid](https://github.com/andr36oid) team (AndR36oid and andr36oid_sdflasher)
- [magnusja](https://github.com/magnusja) (libaums) and [waldheinz](https://github.com/waldheinz) (fat32-lib)
- The retro handheld community for the testing and the bug reports that shaped each fix
- [Claude](https://claude.ai) by Anthropic for the help writing the code and this page

---

## ☕ Support the project

[![Ko-fi](https://img.shields.io/badge/☕_Buy_me_a_coffee-jason3x-red?style=for-the-badge)](https://ko-fi.com/jason3x)
