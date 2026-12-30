# R36S Installer — Android, Windows et macOS

![Plateforme](https://img.shields.io/badge/Plateforme-Android%20%7C%20Windows%20%7C%20macOS-green)

<p>
  <img src="https://img.shields.io/badge/-Syst%C3%A8mes%20pris%20en%20charge-555555?style=flat" alt="Systèmes pris en charge"><br>
  <img src="https://img.shields.io/badge/-ArkOS4Clone-blue?style=flat" alt="ArkOS4Clone"> <img src="https://img.shields.io/badge/-dArkOS4Clone-blue?style=flat" alt="dArkOS4Clone"> <img src="https://img.shields.io/badge/-dArkOSen-blue?style=flat" alt="dArkOSen"><br>
  <img src="https://img.shields.io/badge/-ROCKNIX-blue?style=flat" alt="ROCKNIX"> <img src="https://img.shields.io/badge/-ZyperOS-blue?style=flat" alt="ZyperOS"> <img src="https://img.shields.io/badge/-Zenith-blue?style=flat" alt="Zenith"><br>
  <img src="https://img.shields.io/badge/-PaperPlane-blue?style=flat" alt="PaperPlane"> <img src="https://img.shields.io/badge/-X7%20Game-blue?style=flat" alt="X7 Game"> <img src="https://img.shields.io/badge/-muOS-blue?style=flat" alt="muOS"> <img src="https://img.shields.io/badge/-AndR36oid-blue?style=flat" alt="AndR36oid"> <img src="https://img.shields.io/badge/-TreeFrogUI-blue?style=flat" alt="TreeFrogUI"> <img src="https://img.shields.io/badge/-Project%20Arcadia-blue?style=flat" alt="Project Arcadia">
</p>

![Écriture](https://img.shields.io/badge/%C3%89criture%20Android-EtchDroid-orange)
![Licence](https://img.shields.io/badge/Licence-GPL--3.0-lightgrey)

Installez **ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS ou AndR36oid** sur une carte microSD directement depuis votre téléphone, puis réglez le DTB ou l'écran de votre console sur la carte : les étapes de l'outil de chaque système, sans ordinateur et sans root.
Il suffit d'un lecteur de carte USB. La même application existe aussi pour **Windows et macOS**.

[🇬🇧 English version](README.md)

---

## ✨ Fonctionnalités

- 🎮 **Douze systèmes** — ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS et AndR36oid, avec les images de carte de la famille R36S
- ⬇️ **Dernière version, vérifiée** — téléchargée depuis le dépôt GitHub du système (reprise possible), SHA-256 vérifié quand la release en publie un
- 💾 **Écriture par USB (OTG)** — sans root, écrite puis relue pour repérer une carte ou un lecteur défectueux (la vérification peut être désactivée)
- 📦 **Image jamais décompressée sur le téléphone** — `.img`, `.img.xz`, `.img.gz`, `.zip`, `.7z` et archives découpées (`.7z.001`, …) sont décompressées au vol : seul le téléchargement prend de la place (4,3 Go pour ArkOS4Clone au lieu de 17 Go)
- 🖥️ **DTB et écran juste après l'écriture** — l'app ouvre la partition de démarrage, reconnaît le système et propose son propre déroulé. Elle marche aussi sur une carte déjà écrite
- 🧪 **Pré-versions** — ZyperOS et AndR36oid peuvent les afficher avec un interrupteur, et Zenith, PaperPlane et X7 Game affichent leurs **versions bêta** avec leur propre interrupteur
- 🛡️ **Chaque modification est confirmée** — un message dit ce qui va être écrit
- 🧰 **Réparer la carte** — supprime les fichiers laissés abîmés par une écriture interrompue (`cluster N is free`)
- 🔌 **Résiste au débranchement** — débrancher puis rebrancher le lecteur est rattrapé
- 🧹 **Cache autonettoyant** — les fichiers téléchargés sont supprimés ensuite, les restes de plus de 12 h au lancement
- 🧭 **Choisissez d'abord votre console** — R36S et clones RK3326, ou clones MIPS (R36SX, SF3000, GB350) : l'onglet Consoles n'affiche alors que les systèmes prévus pour elle, avec « Tous les systèmes » si vous hésitez (Android)
- 🐸 **Tuile TreeFrogUI** (onglet Consoles) — pour les consoles MIPS Hichip (R36SX, R36HD, famille SF3000, GB350), pas la R36S RK3326 : restaure la sauvegarde d'usine de la console, puis télécharge la dernière version de [TreeFrogUI](https://github.com/tzubertowski/TreeFrogUI) et la copie sur la carte (Android seulement)
- 🕹️ **Tuile Project Arcadia** (onglet Consoles) — uniquement pour le clone R36S V2.7 avec la puce HiChip E3100 (ni RK3326, ni Allwinner A33) : installe [Project Arcadia](https://github.com/mehuljain866/Project-Arcadia) (système Debian, GPLv3) sur la carte d'origine de la console ou sur une carte neuve, en téléchargeant ses fichiers depuis les releases GitHub de l'auteur, puis la mettre à jour, ajouter vos jeux, télécharger les jaquettes, récupérer les journaux, vérifier la carte ou revenir au système d'origine (Android seulement. Les fonctions PC en plus de l'application Windows de l'auteur (2ᵉ écran USB, éditeur de macros Stream Deck, bundler web/cinéma, Store) demandent cette application ; la console elle-même, la manette Xbox 360 filaire (XInput) et le MTP marchent sans elle)
- 🌍 **41 langues** — suit la langue du téléphone, la même liste qu'EtchDroid

---

## 📱 Captures d'écran

<p align="center">
  <img src="docs/screenshots/install-systems.png" width="200" alt="Choix du système">
  <img src="docs/screenshots/dtb-rocknix.png" width="200" alt="ROCKNIX">
  <img src="docs/screenshots/dtb-zyperos.png" width="200" alt="ZyperOS">
  <img src="docs/screenshots/dtb-darkosen.png" width="200" alt="dArkOSen">
</p>
<p align="center">
  <img src="docs/screenshots/dtb-arkos4clone.png" width="200" alt="ArkOS4Clone">
  <img src="docs/screenshots/dtb-darkos4clone.png" width="200" alt="dArkOS4Clone">
  <img src="docs/screenshots/dtb-andr36oid.png" width="200" alt="AndR36oid">
  <img src="docs/screenshots/install-systems-2.png" width="200" alt="Liste des systèmes">
</p>

De gauche à droite : choix du système, puis l'onglet DTB et écran pour ROCKNIX, ZyperOS, dArkOSen, ArkOS4Clone, dArkOS4Clone et AndR36oid, et la suite de la liste des systèmes.

---

## 🚀 Installation

1. Téléchargez **`R36SInstaller.apk`** sur la [page des versions](../../releases/latest) et ouvrez-le sur votre téléphone (autorisez les sources inconnues)
2. Branchez un lecteur de carte USB avec votre carte microSD au téléphone
3. Ouvrez **R36S Installer**, choisissez un système et suivez les étapes

Il faut Android 8.0 ou plus récent et l'USB OTG. Le lecteur de carte du téléphone ne peut pas être écrit sans root : il faut un lecteur USB.

### 🖥️ Windows et macOS

1. Téléchargez **`R36SInstaller-Windows-portable.zip`** (Windows 10/11), ou **`R36SInstaller-macOS-AppleSilicon.dmg`** / **`R36SInstaller-macOS-Intel.dmg`** (macOS, selon le processeur) sur la [page des versions](../../releases/latest)
2. Sous Windows, décompressez-le où vous voulez (une clé USB convient) : il n'y a rien à installer, l'application embarque son propre Java. Sous macOS, ouvrez le `.dmg` et glissez **R36S Installer** dans Applications. Branchez le lecteur de carte
3. Choisissez un système, une image et **votre carte** (seuls les lecteurs USB / SD sont listés, jamais le disque de l'ordinateur), confirmez l'avertissement d'effacement et laissez l'écriture se faire (sous Windows, **l'application doit être lancée en administrateur** : clic droit sur `R36S Installer.exe` → **Exécuter en tant qu'administrateur** ; sous macOS, le mot de passe est demandé au début de l'écriture)
4. L'onglet DTB / écran travaille ensuite sur la partition de démarrage de la carte telle que l'ordinateur la montre

Les réglages et téléchargements restent dans votre profil utilisateur, pas à côté de l'application.

Les applications **ne sont pas signées** : Windows SmartScreen affiche « Windows a protégé votre ordinateur » (Informations complémentaires → Exécuter quand même) ; sous macOS, clic droit sur l'app → Ouvrir la première fois (ou Réglages Système → Confidentialité et sécurité → Ouvrir quand même). Écrire une carte demande les droits administrateur sur les deux systèmes. Sous Windows, lancez toujours l'application par **clic droit → Exécuter en tant qu'administrateur** ; sous macOS, le système demande votre mot de passe.

---

## 📋 Systèmes

| Système | Dépôt | Ce que l'app fait sur la carte |
|---------|-------|--------------------------------|
| **ArkOS4Clone / dArkOS4Clone** | `lcdyk0517/arkos4clone` | Déroulé de `dtbTools` : console choisie dans une liste → noyau **4.4** → pilote de batterie → overclock optionnel. Elle nettoie la racine, copie le dossier de la console, le noyau `Image` et le logo, et modifie `boot.ini`. Le noyau 5.10 n'est pas proposé : la console reste sur un curseur clignotant avec lui |
| **dArkOSen** | `djparentx/dArkOSen-R36S` | Variante (R36S, Clone, Soy Sauce) → carte depuis `dtb/<variante>/`, images de démarrage depuis `dtb/images/<résolution>` et fichier marqueur, comme `select_device`. Les fichiers remplacés sont sauvés dans `select_device backup` |
| **ZyperOS** | `tarikbc/ZyperOS` | Reconnu par le nom de sa partition (`R36SBOOT`). La console se choisit sur des tuiles groupées par famille (R36S d'origine, R36S Plus, marques, clones) et s'écrit en `zy_panel=`, `zy_clone=`, `zy_handheld=` et `zy_board=` dans `r36s-boot.txt`. La liste est lue en ligne (copie intégrée hors ligne) et comparée aux `overlays/` de la carte |
| **Zenith** | `zenmode-adri/Zenith` | Image `.img.gz` de la carte RK3326 (le `.tar` à côté sert à la mise à jour depuis la console). La version la plus récente est marquée comme pré-version : l'interrupteur **versions bêta** l'affiche. La carte démarre avec le device tree de la R36 Ultra : la console se choisit par marque dans la liste de 86 modèles de Zenith, et seule la ligne `FDT` de `extlinux/extlinux.conf` change (l'ancienne copie reste dans `extlinux/backups`). Les autres fichiers `.dtb` trouvés sur la carte sont proposés aussi |
| **PaperPlane** | `PaperPlaneOS/paperplane` | Une image par console, donc rien à régler dans l'onglet DTB : choisissez l'image de votre console dans la liste. Seules les images RK3326 (A10 Mini V4, R36S, R36S universal, R36H Pro Max) sont affichées ; celles de l'Allwinner H700 (Anbernic RG…) sont masquées. La première version est une bêta, affichée avec l'interrupteur **versions bêta**. *R36S universal est pour les vraies cartes R36S avec écran Panel 4 : sur un clone, son image peut abîmer la console* |
| **X7 Game** | `MarsInsanity/X7Game` | Pour les clones **R36SX** (puce SF3000 / GB350), pas pour les consoles RK3326. Il démarre depuis la carte TF1 et ne touche jamais à la mémoire interne de la console. Chaque version a deux images, `x7game-r36sx-…img.zip` (firmware V2.6) et `x7game-r36sx-v27protected-…img.zip` (V2.7 / V3.0) : commencez par la première, la mauvaise ne fait aucun mal. Rien à régler dans l'onglet DTB. Toutes ses versions sont des release candidates, affichées avec l'interrupteur **versions bêta** |
| **muOS** | `laurorual/MustardOS-R36S-port` | **Port non officiel** de MustardOS (muOS) pour R36S / R35S, ni fait ni supporté par l'équipe MustardOS (les questions vont dans les issues du port). Image `.img.xz` ; le `.p2.img.gz` à côté est la mise à jour que la console installe elle-même, il n'est donc pas proposé. Sans choix, la carte démarre pour l'écran **Panel 0**. L'onglet DTB lit le `models.txt` de la carte et fait ce que fait le script `select-model` du port : il copie le fichier U-Boot du modèle et écrit `model.txt`. Les modèles autres que Panel 0 sont expérimentaux. Son code est MIT, mais le nom et les thèmes MustardOS et certains cores sont non commerciaux : le firmware ne doit pas être vendu |
| **AndR36oid** | `andr36oid/releases` | Console, puis profil, d'après le `andr36oid-profiles.txt` de la carte : les device trees et images de démarrage du profil vont à la racine de BOOT. Les **correctifs** et **mises à jour du noyau** sont récupérés pour la version exacte de la carte, vérifiés par SHA-256 et relus |
| **ROCKNIX** | `ROCKNIX/distribution` | ROCKNIX détecte la console tout seul : seul l'**écran** se choisit. Les fichiers d'écran sont récupérés à l'ouverture de la page et affichés en tuiles (R36S d'origine, clones de R36S, autres marques) ; celui choisi s'écrit en `overlays/mipi-panel.dtbo`, l'ancien gardé en `.orig`. On peut aussi choisir un `.dtbo` à soi |
| **TreeFrogUI** | `tzubertowski/TreeFrogUI` | Pour les consoles Hichip **MIPS** (R36SX, R36HD, famille SF3000, GB350), pas pour RK3326. Choisis le modèle ; l'app peut d'abord restaurer la sauvegarde d'origine de la console, puis met TreeFrogUI sur la carte. |
| **Project Arcadia** | `mehuljain866/Project-Arcadia` | Uniquement pour le **clone R36S V2.7** (HiChip E3100). S'installe sur la carte d'origine de la console ou sur une nouvelle carte, puis mise à jour, ajout de jeux, jaquettes, journaux, vérification de la carte, ou retour au système d'origine. |

L'app n'envoie rien sur vous ni sur votre téléphone. Elle télécharge les versions des systèmes depuis GitHub, les listes de consoles depuis leurs dépôts, et les correctifs et noyaux AndR36oid depuis ceux d'andr36oid.

Pas encore là : mettre à jour sur place une carte AndR36oid avec le nouveau partitionnement (le [flasheur Android](https://github.com/andr36oid/andr36oid_sdflasher) d'andr36oid le fait ; une erreur y efface les sauvegardes, donc ce n'est pas repris sans carte de secours pour tester).

---

## 💡 Astuces

**Écran noir sur ROCKNIX ?** Choisissez à nouveau votre écran dans l'onglet DTB : les R36S de 2024 demandent un `mipi-panel.dtbo` qui correspond à leur dalle.

**Écran noir sur ZyperOS ?** Choisissez à nouveau votre console (ou sa carte) dans l'onglet DTB ; une carte faite pour une autre console est signalée.

**Erreur `cluster N is free` ?** Une écriture a été interrompue et a laissé un fichier abîmé. Utilisez **Réparer la carte**, puis refaites l'étape.

**La partition de démarrage n'apparaît pas ?** Rebranchez le lecteur après l'écriture pour qu'Android la monte, puis choisissez sa racine.

---

## 📂 Contenu du dépôt

| Chemin | Contenu |
|--------|---------|
| `app/src/main/java/com/jason3x/r36sinstaller/` | L'app : écrans (`ui/`), versions, téléchargement et lecture d'image (`data/`), l'image servie à l'écriture et la session d'écriture (`flash/`), le lecteur de carte (`usb/`) |
| `…/dtb/` | La partition FAT de démarrage (`BootFs`, avec `RawFat` pour les dossiers dont les noms ne diffèrent que par la casse) et le déroulé de chaque système (`Strategies.kt`, correctifs et noyaux AndR36oid dans `AndrExtras.kt`) |
| `app/src/main/java/eu/depau/etchdroid/` | L'écriture USB d'EtchDroid et ses écrans |
| `app/src/main/java/io/github/jason3x/zyperflasher/` | Les ajouts de Jason3x à l'écriture d'EtchDroid (options comme l'interrupteur de vérification) |
| `app/src/main/java/de/waldheinz/` | fat32-lib, avec une correction (voir [THIRD-PARTY.md](THIRD-PARTY.md)) |
| `app/src/main/res/values*/r36_strings.xml` | Les textes de l'app en 41 langues |
| `desktop/` | L'application Windows / macOS (Compose Desktop) : elle **réutilise le code de l'app Android** (`data/`, `dtb/`, l'écran DTB, les textes) en le copiant à la compilation, et ajoute la liste des disques, l'écriture en administrateur et l'écran d'installation |
| `docs/` | [Notes de développement](docs/DEVELOPMENT.md) |

---

## 🔧 Compiler et tester

```bash
./gradlew assembleFossOptimized    # app/build/outputs/zyper/fossOptimized/R36SInstaller.apk
./tools/make-test-cards.sh         # cartes FAT de test construites depuis les dépôts des systèmes
TEST_CARDS=$PWD/testcards ./gradlew testFossDebugUnitTest
```

Application Windows / macOS (JDK 21 ; son propre projet Gradle dans `desktop/`) :

```bash
cd desktop
./gradlew test             # écriture, liste des disques, textes
./gradlew run              # ouvre l'application
./gradlew packageMsi       # sous Windows (WiX 3 requis)  -> build/compose/binaries/main/msi
./gradlew packageDmg       # sous macOS                   -> build/compose/binaries/main/dmg
```

Les tests unitaires tournent sur la JVM (décompression, FAT, déroulé de chaque système sur des cartes de test) ; ceux qui demandent des cartes sont ignorés sans `TEST_CARDS`. `.github/workflows/build.yml` lance les tests et la compilation à chaque push, et un workflow hebdomadaire rafraîchit la liste de consoles ArkOS4Clone embarquée.

**Publier :** pousser un tag `v*` compile l'APK et crée la release avec `R36SInstaller.apk` et son SHA-256 ; `.github/workflows/desktop.yml` ajoute à la même release le zip Windows et les deux `.dmg` macOS. Le build `optimized` est signé avec la clé de debug pour s'installer tel quel ; Android ne met à jour une app qu'avec la même clé, donc mettez votre propre keystore dans `app/build.gradle.kts` avant une version à maintenir, et gardez-la hors du dépôt.

---

## 🌍 Langues

L'app suit automatiquement la **langue du système** : 41 langues, la même liste qu'EtchDroid. Toute autre langue retombe sur l'anglais. Pour en ajouter ou en corriger une, modifiez `app/src/main/res/values-xx/r36_strings.xml`.

---

## 📜 Licences

R36S Installer est un logiciel libre publié sous **[GPL-3.0](LICENSE)**.

| Composant | Licence | Notes |
|-----------|---------|-------|
| R36S Installer (cette app) | GPL-3.0 | Dérivée d'EtchDroid, donc doit rester en GPL-3.0 |
| [EtchDroid](https://github.com/EtchDroid/EtchDroid) | GPL-3.0 | Moteur d'écriture USB, © Depau et contributeurs |
| [libaums](https://github.com/magnusja/libaums) | Apache-2.0 | Accès au stockage de masse USB |
| [fat32-lib](https://github.com/waldheinz/fat32-lib) | LGPL-2.1 | Intégrée, avec une correction |
| [XZ for Java](https://tukaani.org/xz/java.html) | 0BSD / domaine public | Décompression `.img.xz` |
| Jetpack Compose, Material 3, AndroidX, Coil, Lottie | Apache-2.0 | Interface (Android) |
| Compose Multiplatform | Apache-2.0 | Interface (Windows / macOS) |

Tout ce dont l'app est faite est listé dans [THIRD-PARTY.md](THIRD-PARTY.md).

**Les systèmes ne sont pas dans l'app.** Les images d'ArkOS4Clone, dArkOS4Clone, dArkOSen, ROCKNIX, ZyperOS, Zenith, PaperPlane, X7 Game, TreeFrogUI, Project Arcadia, muOS et AndR36oid sont téléchargées depuis les versions de leurs auteurs, et leurs propres licences et conditions s'appliquent.

> Les noms ZyperOS et Zyper, ainsi que la mascotte et les logos Zyper, appartiennent à Tarik Caramanico ([NOTICE](https://github.com/tarikbc/ZyperOS/blob/main/NOTICE)). Cette app nomme ZyperOS uniquement pour dire ce qu'elle installe, et n'embarque aucune de ses illustrations. L'icône de l'app est la sienne.

---

## 🙏 Remerciements

- [tarikbc](https://github.com/tarikbc) pour [ZyperOS](https://github.com/tarikbc/ZyperOS) et sa liste de cartes
- [Davide Depau](https://github.com/depau) et les contributeurs d'[EtchDroid](https://github.com/EtchDroid/EtchDroid) pour l'écriture USB sur laquelle tout repose
- [lcdyk0517](https://github.com/lcdyk0517) pour ArkOS4Clone, dArkOS4Clone et `dtbTools`, dont l'app suit le déroulé
- [djparentx (Dave)](https://github.com/djparentx) pour dArkOSen et son `select_device`
- Christian Haitian pour ArkOS et dArkOS, dont descendent les systèmes clones
- [zenmode-adri](https://github.com/zenmode-adri) pour [Zenith](https://github.com/zenmode-adri/Zenith), et [lcdyk0517 et AveyondFly](https://github.com/AveyondFly/distribution_rocknix) pour AURKNIX, sur lequel il s'appuie
- [PaperPlaneOS](https://github.com/PaperPlaneOS/paperplane) pour PaperPlane
- [laurorual](https://github.com/laurorual/MustardOS-R36S-port) pour le port non officiel de muOS pour R36S, et l'équipe [MustardOS](https://muos.dev) pour muOS
- [MarsInsanity](https://github.com/MarsInsanity/X7Game) pour X7 Game, bâti sur [NZEUS Deck](https://github.com/nzeuslab/nzeus-deck) et le [linux-hichip](https://github.com/SiarheiVolkau/linux-hichip) de SiarheiVolkau
- [tzubertowski](https://github.com/tzubertowski) pour [TreeFrogUI](https://github.com/tzubertowski/TreeFrogUI) et les [sauvegardes d'usine R36HD et SF3000HD](https://github.com/tzubertowski/H.OS_stock_backup), [Q-ta-s](https://github.com/Q-ta-s/q-ta-s.github.io/releases) pour celles des SF3000, SF3100, SF3500 et GB350, et [SjslTech](https://m.youtube.com/@SjslTech) pour celles des R36SX (tuile TreeFrogUI ; TreeFrogUI est sous CC BY-NC-SA 4.0, non commercial)
- [Mehul Jain](https://github.com/mehuljain866) pour [Project Arcadia](https://github.com/mehuljain866/Project-Arcadia) (basé sur NZEUS Deck, linux-hichip et nano_j2me)
- L'équipe [ROCKNIX](https://github.com/ROCKNIX/distribution) et l'équipe [andr36oid](https://github.com/andr36oid) (AndR36oid et andr36oid_sdflasher)
- [magnusja](https://github.com/magnusja) (libaums) et [waldheinz](https://github.com/waldheinz) (fat32-lib)
- La communauté des consoles rétro pour les tests et les rapports de bugs qui ont façonné chaque correction
- [Claude](https://claude.ai) d'Anthropic pour l'aide à écrire le code et cette page

---

## ☕ Soutenir le projet

[![Ko-fi](https://img.shields.io/badge/☕_Buy_me_a_coffee-jason3x-red?style=for-the-badge)](https://ko-fi.com/jason3x)
