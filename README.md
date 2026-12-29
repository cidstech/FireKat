<p align="center"><img src="docs/banner.png" alt="FireKat's Kit: a fox with chocolate-dipped ears, robot antennae and an Android-green collar, in seven poses"></p>

<h1 align="center">FireKat</h1>
<p align="center"><b>A modern Firefox-based browser for the Androids everyone else forgot.</b><br>
Made by <b>Cidstech</b> and <b>Claude Opus 5.6</b></p>

FireKat puts Mozilla's Gecko engine inside a 2012-style Holo browser, with its own TLS and certificates, so old phones
and tablets can open today's web. One APK covers ARMv7, ARM64 and x86.

> **This is a beta.** It has only been run on emulators so far. [TESTING.md](TESTING.md) says exactly what was and wasn't tested.

| | | |
|:---:|:---:|:---:|
| ![New tab page](docs/ntp.png) | ![Stacked tabs](docs/tabs.png) | ![uBlock Origin](docs/ubo.png) |
| ![Error page](docs/error.png) | ![Incognito](docs/incog.png) | ![About](docs/about.png) |

## Features

- **TLS 1.3 and current certificates built in**, whatever Android itself supports. The certificate list can be refreshed from Settings
- **uBlock Origin preinstalled**, in incognito too
- **Looks like Chrome did in 2012:** stacked tab cards on phones, a tab strip on tablets, Holo everywhere
- Incognito, bookmarks, history, downloads, find in page, desktop mode, night mode, PDF viewing, add-ons
- Tracking protection, secure DNS and HTTPS-only mode
- **Optional root extras:** add current certificates to the system store, or block ad hosts system-wide. Both can be undone
- **Kit**, Mozilla's fox, dressed for the KitKat era

## Will it run on my device?

| Device | Engine | Notes |
|---|---|---|
| ARM, Android 8.0+ | Gecko 162, from Mozilla | The best-tested one |
| ARMv7, Android 4.1-7.1 | Gecko 162, [ported by Basket5125](https://github.com/Basket5125/Gecko-Browser) | **Known problem: crashes soon after starting on our Android 4.4 emulator.** Not tried on a real device yet. Needs a processor with NEON |
| ARM64, Android 5.0-7.1 | Gecko 118 | No security fixes since 2023: avoid sensitive logins |
| x86, Android 4.1+ | Gecko 118 | Same warning |
| Android 4.0 and older, or no NEON (Tegra 2) | none | Doesn't work |

## Installing

1. Download the APK from this repository's **Releases** page and allow installing from unknown sources.
2. Keep about 500 MB free. The first start unpacks the engine your device needs, once. That took 8 minutes on a slow emulated phone.
3. The first page can be slow on old phones, because uBlock Origin is loading its filter lists.

Pages black or garbled? Set **Settings > Page drawing** to **Processor**. For a crash, open an issue with your device,
its Android version and the output of `adb logcat -d` taken straight afterwards. Read the log first: it can contain addresses you visited.

## How it works

No single Gecko build runs on all of these, so the APK carries three compressed ones and unpacks the right one.

| Slot | Contents |
|---|---|
| `g162` | Mozilla's official GeckoView 162.0.2 |
| `p162` | Native libraries and `omni.ja` from Basket5125's 1.0-beta.3 release, checked by SHA-256 (`tools/port.py`). **They were compiled by Basket5125, not by us or Mozilla.** The Java half is Mozilla's 162.0.2 source plus the port's patches and a few fixes marked `FireKat:`, compiled here from `app/src/p162/org` |
| `g115` | Mozilla's official GeckoView 118.0.2 |

`boot/App` runs first in every process, including Gecko's child processes. `Grafter` puts the chosen engine's code and
libraries at the front of the class loader, and Gecko is pointed at that engine's `omni.ja`. `EnterpriseRoots` hands Gecko
the bundled Mozilla certificate list. That only adds trust: roots Mozilla has since removed stay trusted by the older engine.

## Building

Needs JDK 21, Python 3 and the Android SDK (platform 35, build-tools 35.0.0). There is no Gradle.

    python3 art/make_kit.py                              # Kit, from Mozilla's originals
    node tools/render.js                                 # PNGs (needs @resvg/resvg-js)
    python3 tools/deps.py geckoview.pom DEPS             # an engine's library dependencies
    python3 tools/port.py PORT.apk AAR DEPS UBO OUT      # lays out the p162 engine
    python3 tools/build.py --engines ENGINES --out firekat.apk

`ENGINES/<slot>/` holds an unpacked GeckoView AAR plus `deps/` and `ubo/` (an unpacked uBlock Origin). The engines are
not in this repository. The first build creates `keys/`: back it up and never publish it, because updates need the same key.

`tools/apicheck.py` lists Android APIs newer than a given version that the code uses.

## Credits and licences

FireKat's own code is by Cidstech and Claude Opus 5.6, under the [Mozilla Public License 2.0](LICENSE). Bundled parts keep their own licences:

- **Mozilla**: Gecko, GeckoView and the original Kit artwork, [MPL 2.0](https://www.mozilla.org/MPL/2.0/). The files in `art/`,
  `app/src/roots` and `app/src/p162/org` derive from Mozilla's and stay under MPL 2.0
- **[Basket5125](https://github.com/Basket5125/Gecko-Browser/tree/v1.0-beta.3/engine)**: the engine port to Android 4.1+, MPL 2.0. None of that project's GPL app code is used
- **[Raymond Hill](https://github.com/gorhill/uBlock)**: uBlock Origin, GPL 3.0. Bundled unmodified, except that one manifest key Gecko 118 rejects is dropped there
- **XZ for Java**, and **curl** for its Mozilla certificate bundle
- **Google**: `desugar_jdk_libs`

FireKat is an independent project. It is not made, endorsed or supported by Mozilla or Google. Firefox is a trademark of
the Mozilla Foundation, and Android is a trademark of Google LLC.
