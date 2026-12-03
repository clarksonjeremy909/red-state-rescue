# Red State Rescue

An Android host app that recovers MediaTek and UNISOC phones stuck in **red state**
(verified-boot failure) over a USB **OTG** cable — think *SP Flash Tool, on the phone*,
no PC and no root required.

You plug the broken device (powered off, volume keys held) into a working Android
phone over OTG. The app talks to the dead device's boot ROM / download mode, works
out *why* it is in red state, and repairs it.

## Supported targets

| Platform | Mode | Example test device |
|----------|------|---------------------|
| MediaTek | BROM / Preloader | Tecno KL7 (Spark 30 Pro, Helio G99 / MT6789) |
| UNISOC / Spreadtrum | Download (SPRD) | Tecno BG6 (Spark Go 2024, T606 / UMS9230) |

## How it works

1. **Connect** — USB Host (OTG), non-root USBFS-style bulk transport.
2. **Identify** — chipset + security config (MediaTek: SBC/SLA/DAA; UNISOC: boot-ROM version).
3. **Diagnose** — read the lock state (`seccfg`) and scan `boot`/`init_boot`/`vbmeta`
   for Magisk / KernelSU / APatch and AVB mismatches, then state the cause in plain Turkish.
4. **Repair** — back up first, then restore stock `boot`/`vbmeta` without wiping user
   data so verified boot passes again, and reboot.
5. **UNISOC unlock** — a separate, clearly-labelled action (wipes data on the T606).

## Status

Early development (v0.1). Working now: OTG connection, MediaTek handshake + chipset +
security detection, UNISOC boot-ROM sync, Turkish diagnosis UI with a live log.
Next: Download Agent / FDL upload → partition read/write → full repair and unlock flows.
These deeper paths are wired but gated and need real-device testing.

## Build

APKs are built in CI (see `.github/workflows/android.yml`) and attached to each run
as the `red-state-rescue-debug` artifact. Locally: `./gradlew :app:assembleDebug`
(needs the Android SDK).

## Credits & licences

Protocol work is informed by the open-source
[mtkclient](https://github.com/bkerler/mtkclient) (MediaTek, GPLv3) and
[unisoc-unlock](https://github.com/patrislav1/unisoc-unlock) (UNISOC) projects.

## ⚠️ Warning

Flashing and bootloader unlocking can brick a device or erase data. Always let the app
back up partitions first, use firmware that matches the exact model, and understand that
UNISOC unlock wipes user data. Use at your own risk.
