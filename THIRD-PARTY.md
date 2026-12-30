# What R36S Installer is built from

The app's own code and what it carries from others, at the versions `gradle/libs.versions.toml` and
`app/build.gradle.kts` name, with their licenses. Update this file with them.

## The app's own code

R36S Installer is by Jason3x, under the GNU General Public License, version 3 ([`LICENSE`](LICENSE)).
It was written with Claude (Anthropic). Its launcher icon is its own.

## EtchDroid

The app's USB writer and its screens (the card reader, the check before the write, the write and
the read-back) are EtchDroid's, changed by Jason3x: `app/src/main/java/eu/depau/etchdroid/`,
with the resources that came with it (its `strings.xml`, its drawables, its animation
`res/raw/animated_check.json`, identical to EtchDroid's file).

- **Source:** <https://github.com/EtchDroid/EtchDroid>
- **Copyright:** Davide Depau and the EtchDroid contributors
- **License:** GNU General Public License, version 3.

Its `massstorage/EtchDroidUsbMassStorageDevice.kt` is libaums's `UsbMassStorageDevice`, changed:
Copyright 2014-2019 magnusja, under the Apache License 2.0, with its notice in the file.

## Jason3x's changes to EtchDroid, and ZyperOS

- **`io/github/jason3x/zyperflasher/`** holds Jason3x's own additions to EtchDroid's writer, under GPL-3.0.
- **ZyperOS** is © Tarik Caramanico, GPL-3.0-only with the additional terms of its
  [`NOTICE`](https://github.com/tarikbc/ZyperOS/blob/main/NOTICE). The board list is read from ZyperOS's
  `r36s.rs` online, with a built-in copy for offline use. The names ZyperOS and Zyper, the
  mascot and the logos are trademarks; none of its artwork is in the app.

## Zenith

Zenith ([zenmode-adri/Zenith](https://github.com/zenmode-adri/Zenith)) is an unofficial fork of AURKNIX
(lcdyk0517 and KK / AveyondFly), itself a fork of ROCKNIX, under GPL-2.0 (see its `LICENSE.md` and
`CREDITS.md`). `app/src/main/assets/zenith_catalog.json` reproduces the list of consoles of its DTB
Selector (names and `.dtb` file names, 86 models), reduced to the English names. The DTB step follows
what that tool does (the `FDT` line of `extlinux.conf`); no code is copied. The images are downloaded
from Zenith's releases and never bundled.

## PaperPlane

PaperPlane ([PaperPlaneOS/paperplane](https://github.com/PaperPlaneOS/paperplane)) is GPL-3.0-or-later
(some parts GPL-2.0, see its `LICENSE` and `THIRD_PARTY.md`). The app only downloads its images from
its releases and never bundles them; no code or data of PaperPlane is in the app.

## X7 Game

X7 Game ([MarsInsanity/X7Game](https://github.com/MarsInsanity/X7Game)) is GPL-3.0 and is based on
NZEUS Deck (nzeuslab) and SiarheiVolkau's linux-hichip. The app only downloads its images from its
releases and never bundles them; no code or data of X7 Game is in the app.

## muOS

The unofficial muOS port for the R36S ([laurorual/MustardOS-R36S-port](https://github.com/laurorual/MustardOS-R36S-port))
has MIT code, and other components under their own licenses (see its `docs/LICENSING.md`): the
MustardOS name and themes are CC BY-NC 4.0, and some cores are non-commercial only, so the
firmware must not be sold. The MustardOS team did not make or approve the port. The app only
downloads its images from its releases and never bundles them. The model choice only reads the
card's own `models.txt` and does what the port's `select-model.sh` does; no code of the port is in the app.

## AndR36oid

The AndR36oid support (profile list on BOOT, profile files, hotfixes, kernel updates) follows the
logic of [andr36oid_sdflasher](https://github.com/andr36oid/andr36oid_sdflasher), by the andr36oid
team, GPL-3.0. No code is copied: it is rewritten in Kotlin from its source.

## Systems that are only downloaded

ArkOS4Clone and dArkOS4Clone (lcdyk0517), dArkOSen (djparentx), ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, muOS and AndR36oid
images are downloaded from their authors' releases and never bundled. Their licenses apply to
them, not to the app.

## Libraries in the app

| Library | Version | License |
|---|---|---|
| [libaums](https://github.com/magnusja/libaums) | 0.10.0 core, commit `d85e48c` via JitPack (SCSI retry buffer fix) | Apache 2.0 |
| [fat32-lib](https://github.com/waldheinz/fat32-lib), vendored in `app/src/main/java/de/waldheinz` | 0.6.5, with a fix for room for the volume label when the root directory grows | LGPL 2.1 |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) | 1.27.1 | Apache 2.0 |
| [XZ for Java](https://tukaani.org/xz/java.html) | 1.10 | Public domain (0BSD) |
| [Coil](https://github.com/coil-kt/coil) (compose, gif) | 2.7.0 | Apache 2.0 |
| [Lottie for Compose](https://github.com/airbnb/lottie-android) | 6.7.1 | Apache 2.0 |
| AndroidX: Activity, Core KTX, Lifecycle, LocalBroadcastManager, ConstraintLayout | see `libs.versions.toml` | Apache 2.0 |
| [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Windows / macOS app) | 1.13.0 | Apache 2.0 |
| Jetpack Compose (BOM 2026.06.00), Material 3, Material icons, Material Components | see `libs.versions.toml` | Apache 2.0 |
| kotlinx.coroutines | 1.11.0 | Apache 2.0 |
| Kotlin | 2.4.21 | Apache 2.0 |

The `gplay` flavor also carries Google Play review, Sentry and Firebase Crashlytics (their own
terms); the published `foss` build has none of them.

Tests only: JUnit, org.json (JSON License). They are not in the APK.

## TreeFrogUI tile (MIPS consoles)

- **TreeFrogUI** is © tzubertowski and its contributors, under CC BY-NC-SA 4.0 (non-commercial). The app does not
  carry it: it downloads the latest release of <https://github.com/tzubertowski/treefrog-ui> when the user asks,
  and copies it to the user's card. Its page: <https://github.com/tzubertowski/TreeFrogUI>.
- **Stock card backups** are made by others and listed in <https://github.com/Jason3x/R36S-MIPS-Assets>:
  R36HD and SF3000HD without HDMI by tzubertowski (<https://github.com/tzubertowski/H.OS_stock_backup>);
  SF3000, SF3000 HD, SF3100, SF3500 and GB350 by Q-ta-s (<https://github.com/Q-ta-s/q-ta-s.github.io/releases>);
  R36SX by SjslTech (<https://m.youtube.com/@SjslTech>).

## Project Arcadia tile (R36S V2.7 clone, HiChip E3100)

- **Project Arcadia** is © Mehul Jain, under GNU GPLv3 (<https://github.com/mehuljain866/Project-Arcadia>).
  The app does not carry it: when the user asks, it downloads `nzroot.img.gz` (release v2.1.5), `nzdata.img`
  (release v2.0) and the boot files (`arcadia-hichip-boot-v2.1.5.zip`, tag boot-v2.1.5) from the author's GitHub releases, checks their SHA-256
  against the values the author published, and copies them to the user's card. Only the R36S V2.7 clone with the
  HiChip E3100 chip is supported; the author asked that it is not used on RK3326 or Allwinner A33 boards.
- Project Arcadia is built on NZEUS Deck (<https://github.com/nzeuslab/nzeus-deck>), linux-hichip
  (<https://github.com/SiarheiVolkau/linux-hichip>) and nano_j2me (<https://github.com/lucinhu/nano_j2me>, MIT).
- The card layout and the scrambled sector 0 the console's bootloader needs are those described by the author
  (his `ArcadiaCard.psm1`); the code here is written independently.
