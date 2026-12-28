<div align="center">

<a href="https://efira.app/#gh-light-mode-only"><img src=".github/assets/banner-light.svg" alt="Efira — Your network, in plain sight." width="305"></a><a href="https://efira.app/#gh-dark-mode-only"><img src=".github/assets/banner-dark.svg" alt="Efira — Your network, in plain sight." width="305"></a>

A mobile network monitor for Android that reads straight from the modem.

[efira.app](https://efira.app) &nbsp;·&nbsp; [Download](https://github.com/reyzzxx/efira/releases/latest) &nbsp;·&nbsp; [Log viewer](viewer) &nbsp;·&nbsp; [What's new](CHANGELOG.md) &nbsp;·&nbsp; [Telegram](https://t.me/mtbtoolapp/2606)

<br>

<a href="https://efira.app/#gh-light-mode-only"><img src=".github/assets/phones-light.webp" alt="Efira with root: 5G SA carrier aggregation carrier by carrier, the NR and LTE cell tables, a drive on the map" width="100%"></a><a href="https://efira.app/#gh-dark-mode-only"><img src=".github/assets/phones-dark.webp" alt="Efira with root: 5G SA carrier aggregation carrier by carrier, the NR and LTE cell tables, a drive on the map" width="100%"></a>

</div>

> [!NOTE]
> Efira is in beta: some parts are unfinished, and you may run into bugs. Reports are welcome in
> [Issues](https://github.com/reyzzxx/efira/issues) or in the [Telegram discussion](https://t.me/mtbtoolapp/2606).

## This fork

[日本語版 README](README.ja.md)

This is a personal fork of [reyzzxx/efira](https://github.com/reyzzxx/efira) with custom modifications, kept on the
`fix/shannon-nr-dc-scg` branch. It is not an official build; debug APKs are attached to this fork's
[Releases](https://github.com/qpsk1234/efira/releases) (package `com.efira.app.debug`, installs beside the official app).

Custom changes:

- **Shannon NR-DC**: the secondary cell group (e.g. n257 mmWave on Pixel) is shown — SCG carriers from metrics
  55/42 gated by MAC setup flags, PSCell/SCell beam and levels from metrics 49/53, and PHY per-carrier summaries
  widened from four to eight carriers.
- **Detection filters**: rules per SIM/PLMN matching band, ARFCN range and PCI, firing on PCell/SCell/Neighbour,
  SIB5, SIB24/SIB4 or measurement objects. A hit leaves a `Detect` flag in the log timeline (also recomputed when
  a log is replayed, no raw DIAG needed), a journal line in the live log, and optionally a notification; repeats
  are suppressed while the carrier stays and for a cooldown after it leaves. Tapping the notification or an entry
  in the detection history opens the log at that moment.
- **Japanese localization** (`values-ja`) and a language setting (system / English / Japanese).

## What it reads

| With | On | Efira reads |
|---|---|---|
| **Root** | Qualcomm, Samsung Exynos, Google Tensor, MediaTek; UNISOC(?) | The modem's own diagnostics |
| **Shizuku**, no root | Samsung with Exynos or Snapdragon, UNISOC, MediaTek phones with a built-in modem logger (Xiaomi, vivo, Samsung) | The modem's own log, live: carriers, speeds, signalling and calls |
| | Other phones | The carriers in use and radio events |
| **Neither** | Any phone | What Android reports, through [NetMonster Core](https://github.com/mroczis/netmonster-core) |

Shizuku also gives network type, band and channel locks without root. Reading the log without root keeps the phone's own
logger running, so it uses more battery and storage.

## Features

- Serving and neighbour cells for 2G, 3G, LTE and 5G NSA and SA, with every aggregated carrier on its own row.
- With root or the modem's log, each carrier's configuration: bandwidth, bandwidth parts, TDD pattern, SSB, MIMO
  layers, modulation, MCS, BLER and throughput.
- LTE, NR and WCDMA RRC and NAS messages decoded field by field; handovers, radio link failures and RACH as events.
- Charts, session recording and playback.
- A map of the drive coloured by level or cell, with your own cell files ([CSV or CLF](android/docs/cell-file.md)) and
  indoor floor plans.
- Network type, band, channel and cell locks for each SIM, saved as templates.
- UE capability, carrier aggregation combinations with their peak rates, the modem's NV items and EFS.
- Speed tests (HTTP, FTP, iPerf, LibreSpeed) and scripted test sequences, calls included.
- Home-screen widgets, a car mode, and full-page screenshots with cell IDs hidden.

## Log viewer

[`viewer/`](viewer) opens Efira's modem logs and iPhone baseband traces in a browser on your computer, using the app's
own decoders.

```bash
docker run -p 127.0.0.1:8792:8792 ghcr.io/reyzzxx/efira-viewer
viewer/run.sh      # or from source: JDK 21, Python 3, the Android SDK
```

Then open http://127.0.0.1:8792/viewer. Details are in [`viewer/README.md`](viewer/README.md).

## Privacy

There is no account. Logs, tracks and cell files stay on the phone unless you share them. The app goes online only for
map tiles, speed tests, links you create and updates of official builds. A shared log can be an anonymous copy, with
cell IDs masked, locations removed and dates shifted.

## Build it

You need JDK 21, the Android SDK with platform 37, and the NDK, which builds the modem helpers.

```bash
git clone https://github.com/reyzzxx/efira.git
cd efira/android
./gradlew assembleDebug       # app/build/outputs/apk/debug/
./gradlew testDebugUnitTest
```

The SDK is found through `ANDROID_HOME` or `sdk.dir` in `android/local.properties`. Debug builds are a separate app,
`com.efira.app.debug`, so they install next to an official build. On an emulator a debug build can play a scripted
modem; see [android/README.md](android/README.md). Google satellite imagery is only in official builds; the other base
maps work in any build.

| Path | Contents |
|---|---|
| [`android/app`](android/app) | The app: Kotlin, Jetpack Compose, MapLibre |
| [`android/modemd`](android/modemd) | Helpers in C that read each modem family's diagnostics, as root or through Shizuku |
| [`android/docs`](android/docs) | File formats: cell files, TDD frames in peak rates |
| [`android/tools/asn1`](android/tools/asn1) | The 3GPP RRC schemas used by the signalling decoder |
| [`viewer`](viewer) | The web log viewer: a small Java service and its page |

## Licence

Efira is free software under the [GNU General Public License v3.0](LICENSE). Third-party libraries, data, fonts and
icons it includes are listed with their licences in [`android/app/src/main/assets/licenses`](android/app/src/main/assets/licenses).
