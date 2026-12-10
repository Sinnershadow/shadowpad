# ShadowPad v2.0.1

**Turn your Android tablet into a live screen surface and drawing input for your Windows PC.**

<p align="center"><b>made by sinner_shadow</b></p>

ShadowPad connects an Android tablet to a Windows computer. It streams a selected part of the Windows desktop to the tablet and sends touch or stylus movement back to Windows as mouse input. It is designed for annotating PDFs, writing on presentations, explaining lessons, and controlling a selected desktop area from a tablet.

This is the unified **v2.0.1** release. Android and Windows are two parts of the same ShadowPad release; they do not have separate product version numbers.

## Contents

- [What ShadowPad does](#what-shadowpad-does)
- [What's new in v2.0.1](#whats-new-in-v201)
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
- Displays the entire virtual desktop in zone-selection mode, including connected monitors.

## What's new in v2.0.1

- **Adjustable Quick Work zone:** a new **Quick Work Zone Size** slider in **ZONE SETTINGS** sets the automatic zone from 20% to 80% of the desktop. The default is 32%, and the value is saved on the tablet.
- **Single tap is a click again:** inside an active Quick Work zone, a short tap sends a normal Windows left click. Dragging still writes, and releasing still finishes the stroke.
- **DPI-aware pointer:** the Windows companion now declares itself DPI-aware, so the capture area and the injected mouse position use the same physical-pixel space on scaled displays. Pointer offset on 125% and 150% scaling is smaller, and annotation lines land closer to the pen.
- **Smaller default zone:** the automatic Quick Work zone changed from 42% to 32% of the desktop, which shows more of the document around the writing point.
- **Unified release numbering:** both components are distributed as ShadowPad v2.0.1 (Android `versionCode` 201).
- The five-tap Quick Zone gesture, the full virtual-desktop preview, drag to move, corner to resize, release to apply, multi-monitor selection, the pairing PIN, and the configurable desktop shortcuts are unchanged.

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

### Windows

1. Download and extract the ShadowPad v2.0.1 source package.
2. Open the `windows` folder.
3. Run `Run-ShadowPad.bat`.
4. On first run, the script installs the Python dependencies listed in `requirements.txt`.
5. Keep the Windows companion running while using the Android app.

To run manually from the `windows` folder:

```bat
py -3 -m pip install -r requirements.txt
py -3 windows\shadowpad.py
```

### Android

**Ready-made APK:** open the [Releases page](https://github.com/Sinnershadow/shadowpad/releases), download `ShadowPad-2.0.1.apk` from release `v2.0.1`, then open the file on the tablet. Allow installation from unknown sources when Android asks for it.

**From source:** the Android project is in the `android` folder.

1. Open the `android` folder in Android Studio.
2. Let Gradle sync the project.
3. Build the `app` module.
4. Install the generated APK on the tablet.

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

1. Check that **Quick Zone** is on in **ZONE SETTINGS**. It is enabled by default.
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

## Multiple monitors

ShadowPad v2.0.1 uses the Windows **virtual desktop** bounds for Android zone selection. This is the combined coordinate space containing all connected displays, rather than only the primary monitor.

Examples of supported layouts include:

- A second monitor positioned to the right or left.
- A monitor positioned above or below the primary display.
- A selection that spans across the boundary between two adjacent displays.

The virtual desktop can contain empty gaps when monitors are arranged with space between them. Those gaps are part of the desktop coordinate space and may appear black or empty in the preview. The selected area should ideally cover visible desktop content.

The capture area is limited to the virtual desktop reported by Windows. Display scaling, unusual mixed-DPI layouts, display rotation, or hot-plugging monitors while ShadowPad is running may affect coordinate mapping; reconnect or restart the Windows companion after changing the monitor layout if the preview does not match the desktop.

## Use the tablet as a pen surface

Once a zone is selected:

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

Build an installable APK locally from the `android` directory:

```bash
gradle --no-daemon assembleRelease
```

The APK is generated at:

```text
android/app/build/outputs/apk/release/app-release.apk
```

The release build type uses the standard Android debug signing key, so the APK installs on a tablet by sideloading. It is not suitable for publishing to Google Play. Use `assembleDebug` if you want a debug build at `android/app/build/outputs/apk/debug/app-debug.apk`.

### GitHub Actions

`.github/workflows/android-apk.yml` builds the release APK on every `v*` tag push, and it can also be started by hand with **Run workflow**. On a tag push it attaches the APK to the GitHub Release for that tag as `ShadowPad-<version>.apk`, where the version comes from the `VERSION` file. Each run also uploads the APK as a workflow artifact.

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

**Security note:** v2.0.1 uses `ws://` without transport encryption. The six-digit PIN is a basic pairing check, not strong authentication or encryption. Use ShadowPad on a trusted private network. Do not expose port 8765 directly to the public internet or forward it from your router.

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

### The selected zone does not line up with the monitors

- Check Windows Display Settings and confirm the monitor arrangement.
- Avoid changing display scaling or resolution while ShadowPad is running.
- Restart the Windows companion after changing monitor arrangement, scaling, or rotation.

### Pen input does not reach the target application

- Confirm that a zone is selected and the tablet is connected.
- Keep the target application visible within the selected zone.
- If the target application runs as Administrator, run ShadowPad at the same privilege level.
- Some applications require native Windows Ink or pressure-aware pen input; those features are not provided by the current mouse-input bridge.

### Mouse or keyboard hook errors

Close ShadowPad and restart the latest v2.0.1 build. If the Windows input stops responding, terminate the ShadowPad/Python process from Task Manager before trying again. Do not keep using a build that interferes with normal input.

## Known limitations

- Pen pressure, tilt, and native Windows Ink integration are not implemented; tablet input is translated into mouse events.
- The current WebSocket transport is not encrypted.
- Streaming latency and image quality depend on the PC, selected area, and network.
- Very small zones cannot show more detail than the original desktop pixels contain.
- The multi-monitor picker uses the Windows virtual desktop rectangle. Large gaps between displays can appear as empty space.
- Changing monitor arrangement, scaling, rotation, or resolution while connected may require restarting the Windows companion and reconnecting.

## Project layout

```text
ShadowPad-v2.0.1/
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
│   ├── README-WINDOWS.md
│   ├── requirements.txt
│   ├── Run-ShadowPad.bat
│   └── Build-Windows-EXE.bat
├── README.md
├── RELEASE-NOTES-fa.md
└── VERSION
```

## Credits

**ShadowPad v2.0.1**  
Made by **sinner_shadow**.

Your tablet. Your screen. Your workspace.
