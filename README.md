# Linex

Run Linux distributions inside Android (`com.linex.app`) with a **Miuix** HyperOS-style interface, an independent command shell, and an embedded desktop viewer.

- **Latest prerelease**: [v0.8.1-dev](https://github.com/lupixele/linex/releases/tag/v0.8.1-dev) (`versionCode 27`)
- **Package**: `com.linex.app` (Android 8.0+ / minSdk `26`, targetSdk `34`, ARM64 + x86_64 native packaging)
- **License**: [GPL-3.0](LICENSE)

> **Status note:** `0.8.1-dev` passes all 226 JVM unit tests, Android lint (0 errors), APK signature/alignment/CRC checks, and pinned VM library verification. Earlier `0.8.0-dev` smoke tests ran the compiled importer and shell against Alpine 3.25.1 ARM64 under Linux PRoot and QEMU in WSL. Physical ARM64 Android verification for the Miuix UI and Wayland/GPU guest rendering is still pending.

---

## Key Features

- **Empty-library start & flexible distros** — Fresh installs start empty instead of forcing a single default container. Choose from built-in **Alpine Linux 3.25.1** (4 MB), **Ubuntu 22.04 Jammy Minimal** (172 MB), **Ubuntu 22.04 Jammy XFCE4** (1.9 GB), or **import your own trusted ARM64 root filesystem** (`.tar`, `.tar.gz`, `.tar.xz`, `.tar.bz2`).
- **Miuix UI (HyperOS style)** — System-aware light and dark themes powered by `top.yukonga.miuix.kmp:miuix:0.2.9`, collapsible large-title hub, grouped settings sheets, status badges, distribution avatars, and redesigned shell and session controls.
- **Separate Shell and Desktop modes** — Launch any PRoot installation as a persistent line-based **Shell** (`/bin/sh -s` over pipes) or as a graphical **Desktop** (XFCE + Xwayland over Wayland) sharing the same root filesystem. Switch modes from **Edit settings** while stopped.
- **Safe streaming archive import & verification** — Built-in downloads verify SHA-256 digests against pinned catalog hashes and reuse verified downloads via receipts. Local archives are picked with Android's Storage Access Framework, streamed into private staging, validated for an ARM64 ELF `/bin/sh` and path containment, and cleaned up after each attempt.
- **Background service lifecycle** — Downloads, extraction, cloning, and deletion run in a foreground service with notification progress, cancellation, retry, and restart recovery.
- **Per-instance diagnostics** — Isolated, persisted logs (`files/logs/instance_<id>.log`) with search, follow-output toggle, clear, copy, and share/export. Shell commands and shell output stay out of diagnostic logs.
- **Desktop controls & monitoring** — Fullscreen landscape mode, Back-button sidebar drawer, direct touch and virtual trackpad modes, hardware keyboard/mouse support, 15–144 FPS limits, manual resolutions, advisory RAM budgets, and an on-demand FPS/RAM/CPU text overlay.
- **Preserved legacy VM runtime** — Existing Debian 13 full virtual machine installations retain their runtime identity, settings, and disks; editing settings validates and preserves `runtime`, `distro`, and `vmImageId`.

---

## Architecture Overview

| Runtime | Status | How it runs | Guest graphics | Notes |
|---|---|---|---|---|
| **PRoot container** (default for new instances) | Active (`0.8.x`) | Native ARM64 binaries via PRoot on Android's Linux kernel | Wayland compositor (`libdroiddeckwayland`) + Xwayland bridge; Turnip/Zink env configured for Adreno `/dev/kgsl-3d0` (phone GPU use unverified) | Shares app permissions; no custom kernel or systemd guarantee; Android may reclaim processes |
| **Debian 13 QEMU VM** (existing instances) | Preserved (`0.6.x`) | Private Android service running `liblinex_qemu_aarch64.so` with real Linux kernel | Software guest rendering; host GLES presenter | Isolated from Android phantom-process limits; no audio or clipboard sync |

---

## Quick Start

1. Download `linex-v0.8.1-dev.apk` from the [latest release](https://github.com/lupixele/linex/releases/tag/v0.8.1-dev) and verify its SHA-256 digest against `SHA256SUMS.txt`.
2. **In-place upgrade:** `v0.8.1-dev` retains the development signing certificate (`3e4f665b952b7a741053bb9db6299687d92f444257b6a0c302b3d5c41dc96ecc`) used since `v0.3.1-dev` and upgrades in place without removing existing instances or VM disks.
3. **Built-in image:** Tap **New**, choose **Alpine Linux 3.25.1** (starts in **Shell**), **Ubuntu 22.04 Jammy Minimal** (starts in **Shell**), or **Ubuntu 22.04 Jammy XFCE4** (starts in **Desktop**), create the instance, and tap **Install**.
4. **Custom ARM64 rootfs import:** Tap **New → Import a Linux root filesystem → Shell**, create the instance, and tap **Choose archive** on the instance card.
5. **Launch:** Tap **Launch** once installed. In Shell mode, **Detach** keeps the session running and **Stop** ends it while keeping the filesystem intact.
6. **Switch modes:** Stop the instance, open the card menu → **Edit settings**, and choose **Shell** or **Desktop**. Desktop mode requires XFCE and Xwayland installed inside the guest.

### Rootfs archive requirements & limits

- Must be a trusted Linux **ARM64/AArch64** root filesystem tar containing `bin`, `etc`, and `usr` directly with an executable ELF `/bin/sh` (or symlink to one) plus its loader and libraries.
- Supported formats: `.tar`, `.tar.gz`, `.tar.xz`, `.tar.bz2`. ISO files, VM disks, Android ROMs, and x86 binaries are rejected.
- Small verified example: [Alpine 3.25.1 aarch64 minirootfs](https://dl-cdn.alpinelinux.org/alpine/v3.25/releases/aarch64/alpine-minirootfs-3.25.1-aarch64.tar.gz) ([publisher SHA-256](https://dl-cdn.alpinelinux.org/alpine/v3.25/releases/aarch64/alpine-minirootfs-3.25.1-aarch64.tar.gz.sha256)).
- Safety limits: 8 GiB archive size, 16 GiB expanded size, 1,000,000 entries, subject to available storage; sparse entries and writes through directory symlinks are rejected.
- Private staging copies created from Android's document picker are removed after each attempt, so cancelled or failed local imports must be reselected.

---

## Known Limitations

- **Line shell only (no PTY):** Runs `/bin/sh -s` over pipes. Working directory and shell variables persist within a session, input is visible, and there is no password masking or full-screen terminal emulation (e.g., `vim`, `htop`).
- **Security boundary:** PRoot shares the Android kernel and Linex's app permissions. Only import archives you trust.
- **Unverified hardware rendering:** Wayland presentation alone does not prove guest apps are accelerating through Turnip or Zink. Physical Snapdragon 732G / Adreno 618 benchmarks and Miuix visual QA remain pending.
- **Legacy VM limits:** Software guest CPU/graphics decoding; audio and clipboard sync are not implemented for the VM.
- **Android lifecycle:** Under memory pressure or OEM power policies, Android may still reclaim background processes.
- **Older Miuix version:** Uses `miuix:0.2.9` to stay compatible with Kotlin `2.0.0` and Compose BOM `2024.05.00`; newer Miuix (`0.9.4+`) requires a larger toolchain upgrade.

---

## Repository Structure

```text
app/                  Android application (Kotlin, Jetpack Compose, Miuix, NDK C/C++)
  src/main/java/      Hub UI, session UI, ShellSession, LocalArchive, storage, service, runtime managers
  src/main/assets/    Container init, PRoot launcher, and guest config scripts
  src/main/cpp/       Native Wayland compositor (droiddeckwayland), adrenotools, ddexec, JNI bridges
  src/test/           JVM unit tests (135 tests)
  src/androidTest/    Instrumented Android test sources
vm-engine/            Managed QEMU VM runtime module (77 unit tests)
vm-console/           Private Unix/EGL VM console library (10 unit tests)
vm-images/            Debian VM image catalog and verification (4 unit tests)
scripts/              Shell regression tests, VM build/verification tooling, pinned source metadata
.github/workflows/    CI workflows for VM engine, images, console, storage, DNS, and desktop proofs
```

---

## Build, Test, and Verify

**Requirements:** JDK 17, Android SDK 34 (`build-tools` 34.0.0 / 35.0.0), NDK `26.1.10909125`, CMake `3.22.1`. Configure `sdk.dir` in `local.properties` (untracked).

When `app/src/main/assets/vm/image.json` is present, Gradle verifies pinned SHA-256 digests for `arm64-v8a` and `x86_64` `liblinex_qemu_aarch64.so` under `-PvmNativeDir` (default configured in `gradle.properties` as `dist/vm-engine-production`).

```powershell
.\gradlew.bat testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug -PvmNativeDir=dist/vm-engine-production --no-daemon
.\gradlew.bat --stop
```

- Output APK: `app/build/outputs/apk/debug/app-debug.apk`
- Native VM rebuilding requires Linux and the pinned NDK/tool versions documented in `scripts/vm/native-sources.json` and `scripts/vm/build-tools.txt`.
- Latest verification (`0.8.1-dev`): `226/226` JVM tests passing (`app` 135, `vm-console` 10, `vm-engine` 77, `vm-images` 4), lint `0` errors / `48` warnings, APK signature/zipalign/CRC and both VM library hashes verified.

---

## Diagnostics and Storage

- **PRoot rootfs:** `files/instances/<id>/rootfs` (staged via `rootfs.installing` before swap; verified built-in downloads retained on extraction failure).
- **Instance logs:** `files/logs/instance_<id>.log` (serial background writer, bounded live buffer of 1,000 entries per instance, exported via Android FileProvider).

---

## Documentation

- [Changelog](CHANGELOG.md) — Version history from `0.4.0-dev` through `0.8.1-dev`
- [Current progress](PROGRESS.md) — Running state, decisions, and next verification steps
- [Desktop controls](DESKTOP_CONTROLS.md) — Keyboard, mouse, touchpad, and display controls
- [VM release evidence](VM-RELEASE-EVIDENCE.md) — Android 13 CI proof records for the VM runtime
- [VM startup audit](VM-STARTUP-AUDIT-20261009.md) — Diagnosis of black-frame startup delay
- [GPU crash audit](GPU_CRASH_AUDIT.md) · [Delayed crash audit](DELAYED_CRASH_AUDIT.md) · [Process budget](PROCESS_BUDGET.md)

Note: `SYSTEM_DESIGN.md` and `handoff.md` preserve historical design context and are not current feature inventories.

---

## Upstream Projects & Credits

- [Miuix](https://github.com/compose-miuix-ui/miuix) (Apache-2.0) — HyperOS-style Compose UI components
- [DroidDeck](https://github.com/Droid-Deck/DroidDeck) — Wayland compositor, AdrenoTools GPU hook, and Turnip/Zink pipeline integration
- [PRoot](https://github.com/termux/proot) — Rootless userspace chroot/mount runtime
- [Termux-X11](https://github.com/termux/termux-x11) — Native X11 display bridge
- [Udroid](https://github.com/RandomCoderOrg/fs-manager-udroid) — Ubuntu rootfs images

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
