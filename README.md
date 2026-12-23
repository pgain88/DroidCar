<p align="center">
  <img src="docs/images/icon.svg" width="120" alt="DroidCar icon">
</p>

<h1 align="center">DroidCar</h1>

<p align="center">
  Connect an Android phone to a wireless CarPlay head unit—no dongle and no root required.
</p>

---

DroidCar lets an Android phone take the iPhone's place in wireless CarPlay: the head unit connects over Bluetooth and Wi-Fi as usual and displays DroidCar's car dashboard, maps, media controls, and phone apps—controlled via the vehicle's touchscreen, steering-wheel controls, or knob. No root is required, only [Shizuku](https://shizuku.rikka.app/). Support for Baidu CarLife, ICCOA CarLink, and wireless Android Auto head units is included as experimental.

> **Unofficial project**: Not affiliated with Apple Inc. or any vehicle manufacturer, not authorized or certified, and **not an MFi product**. CarPlay and AirPlay are trademarks of Apple Inc., referenced solely to describe compatibility.
>
> **Driving safety**: Connect, pair, and adjust settings only while parked. Wireless links can drop at any time; always keep factory navigation available as a backup. See [DISCLAIMER.md](DISCLAIMER.md) for full terms.

## What's in This Build

This fork/build focuses on **English-only localization** and **portrait & high-resolution head-unit polish** (including Ram Uconnect 5 portrait displays):

- **100% English UI, logs, and notifications** — All Chinese resource bundles, pickers, hardcoded log lines, dialogs, notifications, and the iAP2 session greeting (`en-US`) have been unified to English.
- **Card-based dashboard layout** — Uniform corner radius (`20` scaled base) and clean outer/inter-card spacing (`12` scaled base) across both the map card and the media card, with concentric corner clipping on both tiles and matching phone-side layout previews.
- **Car/tablet map layout DPI** — Portrait map virtual displays downscale density (`140×` canvas short-side scale, targeting ~780–800 dp logical width) while keeping media panes at `200×`, pushing navigation apps like Google Maps past Android's tablet breakpoint instead of rendering cramped phone bottom navigation bars.
- **Proper portrait dock & status bar sizing** — The bottom dock scales from the canvas short-side design baseline rather than low stream-density overrides, keeping icons, clock, and status indicators properly proportioned on `1024×1410` and `1600×2560` portrait displays.
- **Blank-screen & reconnection recovery** — Stream canvases clamp to the head unit's native setup dimensions, `VideoConfig` + IDR re-priming works in direct CarPlay mode for both H.264 and HEVC, screen-ownership transitions trigger automatic decoder refresh, and Shizuku reconnects automatically retry restoring dock/desktop virtual displays and unlocking gestures.
- **Idle media card polish** — Shows **No media active** / **Tap to choose media** alongside a muted rounded music icon instead of blank space or debug-style text.
- **Full Terminate action on notification** — The ongoing connection notification includes a **Terminate** button that disconnects the session, reaps background user services, clears app tasks, stops the foreground service, and exits the process cleanly until reopened or triggered again.
- **Condensed, cleaner settings UI** — Tighter vertical spacing across shared settings cards, sliders, segments, and section headers while preserving `48 dp` minimum touch targets, plus grammar and phrasing cleanup throughout.

## Core Features

- **Dashboard**: Interactive map + media split view (top/bottom on portrait screens, side-by-side on landscape screens) with customizable ratio, pan/swipe access to the app grid, and full-screen map expansion.
- **Navigation apps**: Runs any installed navigation app; patched Google Maps and Waze builds can render their native Android Auto car UI through the bundled Car App Library host.
- **Customizable dock**: Side or bottom placement, optional floating pill style, adjustable scale, clock and status icon sizing/positioning, dimming, and frosted glass blur.
- **Per-car profiles**: Remembers resolution, safe-area insets, corner radii, layout ratio, map scale, app scale, and protocol compatibility settings per head unit.
- **Audio & microphone**: Streams playback audio to the car and routes the vehicle's microphone for calls and voice assistants (with configurable call/voice ducking or pausing).
- **Cluster / HUD support**: Sends turn-by-turn guidance and now-playing metadata to supported instrument clusters, HUDs, or secondary displays.
- **Car notifications & calls**: Optional privacy-aware notification banners and dashboard call controls (answer, decline, mute, hang up).
- **Automation & diagnostics**: Tasker-compatible connect/disconnect Intents, live logs, log copy/export, Bluetooth capture analysis, and car screen capture.
- **Locked-phone operation**: Keeps streaming when locked, with optional fake-lock dimming and double-tap wake.
- **Phone UI**: Material Design 3 Jetpack Compose interface following system light/dark mode (with optional pure black OLED dark mode).

## Requirements

- **Android 12+ phone** (*Force landscape* requires Android 14+).
- **[Shizuku](https://shizuku.rikka.app/)** installed and running via wireless debugging (no root). Required for trusted virtual displays, touch injection, and audio capture.
- A head unit supporting **wireless CarPlay** paired over Bluetooth (or experimental Baidu CarLife, ICCOA CarLink, or wireless Android Auto).

## Quick Start

1. Install DroidCar and accept the disclaimer on first launch.
2. Start **Shizuku** and grant permission from the DroidCar home screen.
3. Pair your phone with the vehicle's Bluetooth and enable wireless CarPlay on the head unit.
4. Tap **Connect** in DroidCar.
5. Once connected, customize layout, safe area, dock, wallpaper, and map/app sizing from the **Car** tab.
6. To fully shut down DroidCar and stop all background tasks, tap **Terminate** on its ongoing notification.

## Optional: Android Auto Car Screen for Maps

Store versions of Google Maps and Waze only expose their Android Auto UI to Google's host. When patched to accept third-party hosts, DroidCar can render their car UI directly and forward turn-by-turn guidance to supported clusters:

- **Google Maps**: patch with a bundle providing *Native navigation for any Android Auto host* (e.g., [JohnInNL's patches](https://gitlab.com/johninnld/nl-morphe-patches)).
- **Waze**: patch with a bundle providing *Accept AARE as car host* (e.g., [Forsigh's patches](https://github.com/Forsigh/waze-patches)).

Apps that do not expose a car host interface automatically fall back to their standard phone/tablet activity.

## Protocol Support

| Protocol | Status |
| --- | --- |
| Apple CarPlay (wireless) | Primary / active |
| Android Auto (wireless / USB) | Experimental (wireless verified on select head units; strict units require Google's certificate) |
| Baidu CarLife | Experimental |
| ICCOA CarLink | Experimental |

## Building from Source

Requires **JDK 17** and the **Android SDK** (`compileSdk 35`, `minSdk 31`, `targetSdk 34`).

From the project root:

```bash
./gradlew :app:assembleDebug
```

Run local unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

If `keystore.properties` is absent, release builds automatically fall back to `debugConfig` signing for local/sideloaded builds. Do not pass `-Pdroidcar.buildNumber` unless signing with a real release keystore.

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Stop the running app before installing an update over ADB so Android's installer dialog does not appear on the car screen:

```bash
adb shell am force-stop com.ram.draidcar
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Credits & Attribution

DroidCar is built on and inspired by the open-source community. Full license texts and notices are preserved in [NOTICE](NOTICE) and [LICENSE](LICENSE).

- **DroidCar upstream**: [ezn24/DroidCar](https://github.com/ezn24/DroidCar) (GPL-3.0) — Copyright (C) 2026 ezn24.
- **CarDeck (original fork base)**: [shaonialife/cardeck](https://github.com/shaonialife/cardeck) (MIT) — Copyright (c) 2026 lizhihua.
- **Wireless CarPlay adapter support**: [zz85/cardeck](https://github.com/zz85/cardeck) (MIT).
- **Baidu CarLife & ICCOA CarLink ports**: [FT](https://github.com/OneAboveAll1964/ft-app) by [OneAboveAll1964](https://github.com/OneAboveAll1964) (Apache-2.0). This product includes software developed by OneAboveAll1964; notice and link retained per section 4 of the Apache License, Version 2.0.
- **Android Auto Projection & Car App Library host**: [AARE](https://github.com/prototux/AARE) (GPL-3.0), with protocol buffer definitions from [aasdk](https://github.com/opencardev/aasdk) (GPL-3.0-or-later, Copyright (C) 2018 f1x.studio / Michal Szwaj and the OpenCarDev community).
- **Phone UI components & motion patterns**: Adapted from [Morphe Manager](https://github.com/MorpheApp/morphe-manager) (GPL-3.0). No Morphe name, logo, or branding is used.
- **Vector icons**: [Material Symbols / Material Icons](https://github.com/google/material-design-icons) — Copyright Google LLC (Apache-2.0).

### Protocol & Ecosystem References

The projects below were consulted for protocol behavior, timing, and testing references:

| Project | Role |
| --- | --- |
| [shilapi/xcertplay](https://github.com/shilapi/xcertplay) (GPL-3.0) | iAP2 link layer, Bonjour, AirPlay pairing |
| [shihabal3amri/DiPlay](https://github.com/shihabal3amri/DiPlay) (GPL-3.0) | Android CarPlay receiver test bench |
| [catplay-labs/catplay](https://github.com/catplay-labs/catplay) | Sender-side session order and stream formats |
| [HaToan/carplay-wifi-extractor](https://github.com/HaToan/carplay-wifi-extractor) | Wireless control timing |
| [Nitsuya/AADisplay](https://github.com/Nitsuya/AADisplay) (GPL-3.0) | Virtual-display launcher & Wi-Fi iAP2 tunnel timing |
| [amineross/showcase](https://github.com/amineross/showcase) (GPL-3.0), [wiomoc/iap2](https://github.com/wiomoc/iap2) | iAP2 message cross-referencing |
| [Genymobile/scrcpy](https://github.com/Genymobile/scrcpy) (Apache-2.0) | Turning off phone panel while virtual displays stay active |
| [MeshHun/carlife_pc_tool](https://github.com/MeshHun/carlife_pc_tool) | CarLife head-unit simulator |
| [xhcoding1998/Carlink](https://github.com/xhcoding1998/Carlink) | ICCOA CarLink network and channel behavior |
| [PiggyBackBayonet/MiAuto](https://github.com/PiggyBackBayonet/MiAuto) (AGPL-3.0) | ICCOA head-unit behavior notes |
| [cfraz89/slipstream](https://github.com/cfraz89/slipstream) | Bluetooth initiation and HEVC compatibility notes |
| [fw867/hypercar](https://github.com/fw867/hypercar) (GPL-3.0) | BMW Bluetooth and pairing behavior |
| [wangxso/mcarplay](https://github.com/wangxso/mcarplay) | Wi-Fi tunnel and VW session quirks |

### Key Libraries

- [Shizuku](https://github.com/RikkaApps/Shizuku) — Shell-level access for virtual displays and input injection
- [Bouncy Castle](https://www.bouncycastle.org/) — SRP pairing and stream encryption
- [Haze](https://github.com/chrisbanes/haze) (Apache-2.0) — Frosted glass blur behind the floating navigation pill
- [AndroidX](https://developer.android.com/jetpack/androidx) & Jetpack Compose

## License

Licensed under the [GNU General Public License v3.0](LICENSE). Upstream notices and third-party attributions are retained in [NOTICE](NOTICE). Please review [DISCLAIMER.md](DISCLAIMER.md) before use.
