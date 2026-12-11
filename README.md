# ShadowPad v2.1.0

**Turn your Android tablet into a live screen surface and drawing input for your Windows PC.**

<p align="center"><b>made by sinner_shadow</b></p>

ShadowPad connects an Android tablet to a Windows computer. It streams a selected part of the Windows desktop to the tablet and sends touch or stylus movement back to Windows as mouse input. It is designed for annotating PDFs, writing on presentations, explaining lessons, and controlling a selected desktop area from a tablet.

This is the unified **v2.1.0** release. Android and Windows are two parts of the same ShadowPad release; they do not have separate product version numbers.

## Contents

- [What ShadowPad does](#what-shadowpad-does)
- [What's new in v2.1.0](#whats-new-in-v210)
- [How it works](#how-it-works)
- [Requirements](#requirements)
- [Install and run](#install-and-run)
- [Connect the tablet](#connect-the-tablet)
- [Choose or change the zone from Android](#choose-or-change-the-zone-from-android)
- [QUICK WORK](#quick-work)
- [Multiple monitors](#multiple-monitors)
- [Use the tablet as a pen surface](#use-the-tablet-as-a-pen-surface)
- [Windows shortcuts](#windows-shortcuts)
- [Build from source](#build-from-source)
- [Network and security](#network-and-security)
- [Troubleshooting](#troubleshooting)
- [Known limitations](#known-limitations)
- [Project layout](#project-layout)
- [Credits](#credits)

## What ShadowPad does

ShadowPad has two cooperating components:

### Windows companion

The Windows companion runs a small local WebSocket server. It:

- Captures the active writing zone from the desktop.
- Streams captured frames to the Android tablet.
- Provides a full virtual-desktop preview when the tablet opens the zone picker.
- Receives the zone selected on Android and maps it to real Windows desktop coordinates.
- Converts tablet touch and stylus movement into Windows mouse movement and left-button events.
- Supports global keyboard and mouse shortcuts for the desktop selection overlay.

### Android app

The Android app is the tablet-side display and input surface. It:

- Connects to the Windows companion using the PC address and pairing PIN.
- Displays the live captured zone.
- Sends touch and stylus coordinates to Windows.
- Provides an on-screen **ZONE** control to change the selected desktop area without returning to the PC.
- Provides an on-screen **FULL SCREEN / AUTO ZONE** control when **QUICK WORK** is on.
- Displays the entire virtual desktop in zone-selection mode, including connected monitors.

## What's new in v2.1.0

- **Quick Work FULL SCREEN toggle:** a new on-screen button pins the complete Windows virtual desktop as the active work surface. Tap **AUTO ZONE** to return to touch-to-create-zone behavior. The button is shown only while **QUICK WORK** is on, and it is hidden during zone selection.
- **Manual full-screen work:** taps and pen strokes are sent against the full desktop while FULL SCREEN is active. Automatic zone creation and the inactivity return are suspended until **AUTO ZONE** is selected.
- **Smoother mode changes:** the Android pad crossfades between the previous and the incoming frame for about 180 ms when Quick Work changes between overview, zone, and full-screen states, or when the frame aspect ratio changes.
- **More responsive overview:** the full-desktop preview target increased from 10 FPS to 15 FPS, with a smaller preview encode size (1920×1200) and lighter JPEG settings to reduce Wi-Fi delay.
- **Steadier live-frame bandwidth:** live frames now always use JPEG at quality 82, and the small-region PNG path is gone. This avoids PNG bandwidth spikes on small zones. Zone streaming remains targeted at 24 FPS.
- **Version numbers:** Android `versionCode` 210 and `versionName` 2.1.0; Windows `APP_VERSION` 2.1.0.
- Existing configurable zone size, inactivity timeout, PDF pen input, and desktop shortcuts are retained.

## How it works

```text
┌───────────────────────────────┐
│        Windows PC             │
│                               │
│  Screen capture / virtual     │
│  desktop / input translation  │
│  WebSocket server :8765       │
└──────────────┬────────────────┘
               │ Wi-Fi or USB tethering
               │ WebSocket
┌──────────────▼────────────────┐
│        Android tablet         │
│                               │
│  Live zone preview            │
│  Zone picker                  │
│  Touch / stylus input         │
└───────────────────────────────┘
```

The Windows side sends image frames to Android. Android sends normalized pen coordinates back. The Windows companion maps those coordinates into the currently selected desktop rectangle.

## Requirements

### Windows PC

- Windows 10 or Windows 11.
- Python 3.10 or newer for running from source.
- A supported network connection to the tablet.
- Windows Firewall permission for the local ShadowPad server.

### Android tablet

- Android 8.0 (API 26) or newer.
- Touchscreen.
- A stylus is recommended for handwriting and annotation. Basic touch input is also supported.

### Network

The devices must be able to reach each other over the same local network, or through Android USB tethering. ShadowPad does not require an internet connection for normal local use.

## Install and run

### Android app (APK from Releases)

1. Open the [Releases page](https://github.com/Sinnershadow/shadowpad/releases).
2. Open the latest release, **ShadowPad v2.1.0**.
3. Download `ShadowPad-2.1.0.apk` from the release assets.
4. Allow installs from your browser or file manager when Android asks.
5. Open the APK and install it. Android 8.0 (API 26) or newer is required.

The APK is signed with a standard Android debug key. If you installed an earlier build with a different key, uninstall it once before you install this version.

Each release also lists the workflow artifact while it is retained. The release asset is the file to use.

### Windows companion

1. Download the source (the `windows` folder of this repository, or the source archive of the release).
2. Open the `windows` folder.
3. Run `Run-ShadowPad.bat`.
4. On first run, the script installs the Python dependencies listed in `requirements.txt`.
5. Keep the Windows companion running while using the Android app.

To run manually from the `windows` folder:

```bat
py -3 -m pip install -r requirements.txt
py -3 windows\shadowpad.py
```

A prebuilt executable is not published. Build one with the steps in [Build from source](#build-from-source).

## Connect the tablet

1. Start the Windows companion.
2. Find the PC's reachable IPv4 address in the Windows app.
3. Note the six-digit pairing PIN shown by the Windows app.
4. Open ShadowPad on Android.
5. Enter the PC IP address and PIN, then tap **CONNECT**.
6. Once connected, the tablet displays the current writing zone. If no zone has been chosen yet, use **ZONE** to choose one.

The default WebSocket endpoint is:

```text
ws://<PC-IP-ADDRESS>:8765
```

## Choose or change the zone from Android

The connected screen has a small **ZONE** button and a gear button for **ZONE SETTINGS**.

1. Open **ZONE SETTINGS** and enable **Quick Zone**.
2. Return to the live writing surface and tap the screen five times quickly.
3. ShadowPad requests a full virtual-desktop preview from the Windows companion.
4. A cyan rectangle marks the active zone. Drag inside it to move it, drag the lower-right handle to resize it, or drag outside it to draw a new rectangle.
5. Release your finger to apply the zone automatically. You can also use **APPLY NOW** or **CANCEL**.

The selected rectangle is converted from preview coordinates into real Windows desktop coordinates. The tablet then returns to the normal live writing view. The five-tap gesture is recognized without sending those five taps as mouse clicks. Ordinary stationary taps are briefly buffered while ShadowPad checks whether they are part of the gesture; continuous strokes begin as soon as the pointer moves.

### ALIGNMENT setting

In **ZONE SETTINGS**, enable **ALIGNMENT** to keep the vertical center of the next zone aligned with the previous zone's horizontal line. This preference and the last applied alignment reference are saved on the tablet.

## QUICK WORK

Enable **QUICK WORK** in **ZONE SETTINGS** to show the full desktop on the tablet. Tap a point to create a centered automatic zone around it. The selected desktop zone is fitted to the tablet display (there is no separate zoom-level control).

- **Zone size:** adjustable from 20% to 80% of the desktop, saved between app launches; the default is 32%.
- **Writing:** press and move to draw; release to finish the stroke.
- **Single click:** a short tap inside an active zone sends a normal Windows left click.
- **Return:** after the configured inactivity interval, the app returns to the full-desktop view.
- **FULL SCREEN:** tap **FULL SCREEN** to use the whole virtual desktop as the work surface. Every tap or stroke is sent to the full desktop, and the inactivity return is paused. Tap **AUTO ZONE** to return to tap-to-create-zone behavior.

The **FULL SCREEN / AUTO ZONE** button sits next to **ZONE** and only appears while **QUICK WORK** is on. It is hidden during zone selection.

## Multiple monitors

ShadowPad v2.1.0 uses the Windows **virtual desktop** bounds for Android zone selection and for FULL SCREEN mode. This is the combined coordinate space containing all connected displays, rather than only the primary monitor.

Examples of supported layouts include:

- A second monitor positioned to the right or left.
- A monitor positioned above or below the primary display.
- A selection that spans across the boundary between two adjacent displays.

The virtual desktop can contain empty gaps when monitors are arranged with space between them. Those gaps are part of the desktop coordinate space and may appear black or empty in the preview. The selected area should ideally cover visible desktop content.

The capture area is limited to the virtual desktop reported by Windows. Display scaling, unusual mixed-DPI layouts, display rotation, or hot-plugging monitors while ShadowPad is running may affect coordinate mapping; reconnect or restart the Windows companion after changing the monitor layout if the preview does not match the desktop.

## Use the tablet as a pen surface

Once a zone is selected, or while FULL SCREEN is active:

- The selected Windows area is fitted inside the tablet display while preserving its aspect ratio.
- Touch or stylus movement is mapped proportionally to the selected Windows rectangle.
- Pressing the tablet surface sends a mouse-button-down event.
- Moving while pressed sends continuous movement.
- Releasing sends mouse-button-up.

For best results, keep the target Windows application visible inside the selected zone. PDF annotation and presentation tools that accept ordinary mouse input are the intended use cases.

## Windows shortcuts

The Windows companion also supports global shortcuts for opening its desktop selection overlay.

Default assignments:

| Action | Default |
|---|---|
| Select a new desktop area | Mouse Button 5 |
| Show / move the previous area | Mouse Button 4 |

You can record a keyboard key from the Windows app using **Record key**, then save the shortcut configuration. Press `ESC` while recording to cancel.

The Android **ZONE** picker is independent of these Windows shortcuts and is the recommended way to change the zone while using the tablet.

## Build from source

### Android APK

The Android project uses:

- Android Gradle Plugin 8.7.3.
- Gradle 8.9 in the included GitHub Actions workflow.
- JDK 17.
- Compile SDK 35.
- Minimum SDK 26.
- Java-WebSocket 1.5.7.

Build locally from the `android` directory:

```bash
gradle --no-daemon assembleDebug
```

The debug APK is generated at:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

To build the release APK that the release workflow publishes:

```bash
gradle --no-daemon assembleRelease
```

This writes `android/app/build/outputs/apk/release/app-release.apk`. The release build type is signed with the standard debug key, so it installs like a debug build and needs no private keystore.

### Automated APK build and release

`.github/workflows/android-apk.yml` builds the release APK. It runs on a push of a `v*` tag, on a published release, or by manual **workflow_dispatch**. The job reads the version from `VERSION`, builds with Gradle 8.9 and JDK 17, names the file `ShadowPad-<version>.apk`, uploads it as a workflow artifact, and—for a tag push—attaches it to the GitHub Release.

To publish a new version:

```bash
echo "2.1.1" > VERSION
git tag v2.1.1
git push origin main v2.1.1
```

Then create the release for tag `v2.1.1`. The workflow uploads the APK to that release.

### Windows executable

From the `windows` directory, run:

```bat
Build-Windows-EXE.bat
```

This installs PyInstaller and creates a standalone Windows executable in `windows/dist/`.

## Network and security

| Setting | Value |
|---|---|
| Protocol | WebSocket |
| Port | TCP 8765 |
| Bind address | `0.0.0.0` |
| Pairing | Six-digit PIN |

The Windows server listens on available network interfaces so the tablet can connect over Wi-Fi or USB tethering. Allow the application through Windows Firewall only on networks you trust.

**Security note:** v2.1.0 uses `ws://` without transport encryption. The six-digit PIN is a basic pairing check, not strong authentication or encryption. Use ShadowPad on a trusted private network. Do not expose port 8765 directly to the public internet or forward it from your router.

## Troubleshooting

### Android cannot connect

- Confirm that the PC and tablet can communicate on the selected network.
- Verify the PC IP address and six-digit PIN.
- Allow Python or the built executable through Windows Firewall on the appropriate private network.
- Confirm that the Windows companion is still running and listening on port 8765.
- For USB tethering, enable tethering on Android and use the IP address assigned to the PC's USB network adapter.

### The ZONE button does not show a desktop preview

- Confirm that the WebSocket connection is still active.
- Check the Windows companion console or debug log for capture errors.
- Make sure Windows is not in a locked or secure-desktop state.
- If monitors were connected or rearranged after starting ShadowPad, restart the Windows companion and reconnect.

### The FULL SCREEN button is missing

- The button shows only while **QUICK WORK** is on. Enable it in **ZONE SETTINGS**.
- The button is hidden during zone selection. Apply or cancel the selection first.
- Update the Windows companion too. Older companions do not understand the full-screen command.

### The selected zone does not line up with the monitors

- Check Windows Display Settings and confirm the monitor arrangement.
- Avoid changing display scaling or resolution while ShadowPad is running.
- Restart the Windows companion after changing monitor arrangement, scaling, or rotation.

### Pen input does not reach the target application

- Confirm that a zone is selected or FULL SCREEN is active, and the tablet is connected.
- Keep the target application visible within the selected zone.
- If the target application runs as Administrator, run ShadowPad at the same privilege level.
- Some applications require native Windows Ink or pressure-aware pen input; those features are not provided by the current mouse-input bridge.

### Mouse or keyboard hook errors

Close ShadowPad and restart the latest v2.1.0 build. If the Windows input stops responding, terminate the ShadowPad/Python process from Task Manager before trying again. Do not keep using a build that interferes with normal input.

## Known limitations

- Pen pressure, tilt, and native Windows Ink integration are not implemented; tablet input is translated into mouse events.
- The current WebSocket transport is not encrypted.
- Streaming latency and image quality depend on the PC, selected area, and network.
- Very small zones cannot show more detail than the original desktop pixels contain.
- FULL SCREEN mode sends input to the whole virtual desktop, so the Windows pointer follows the pen across every monitor.
- The multi-monitor picker uses the Windows virtual desktop rectangle. Large gaps between displays can appear as empty space.
- Changing monitor arrangement, scaling, rotation, or resolution while connected may require restarting the Windows companion and reconnecting.

## Project layout

```text
ShadowPad-v2.1.0/
├── .github/
│   └── workflows/
│       └── android-apk.yml
├── android/
│   ├── app/
│   ├── build.gradle
│   ├── gradle.properties
│   └── settings.gradle
├── windows/
│   ├── assets/
│   ├── windows/
│   │   └── shadowpad.py
│   ├── requirements.txt
│   ├── README-WINDOWS.md
│   ├── ShadowPad-Desktop.spec
│   ├── Run-ShadowPad.bat
│   └── Build-Windows-EXE.bat
├── README.md
├── RELEASE-NOTES-fa.md
└── VERSION
```

## Credits

**ShadowPad v2.1.0**
Made by **sinner_shadow**.

Your tablet. Your screen. Your workspace.
