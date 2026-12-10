# ShadowPad Windows Companion 2.0.1

This is the Windows part of ShadowPad 2.0.1 and it uses the same version number as the Android app. New in 2.0.1: the companion is DPI-aware, the automatic Quick Work zone uses the size sent by the tablet (20-80%, default 32%), and the low-level pointer hooks stay as they were.

## What's fixed
- Fixed 64-bit Windows low-level hook pointer declarations that caused `OverflowError` in `CallNextHookEx` (previously lines 393/400) and could interfere with mouse movement.
- Explicitly typed hook installation, forwarding, message-loop and unhook Win32 APIs using pointer-sized parameters.
- Global keyboard shortcuts can now be assigned with **Record key** for both area actions. Mouse Button 4/5 remain supported.
- Keyboard and mouse low-level hooks run together; shortcuts are processed on the UI thread.
- Tiny capture areas are accepted down to 8x8 pixels.
- Small screen crops are sent as PNG to preserve fine text and pen edges without JPEG artifacts.
- Larger crops use high-quality JPEG (quality 92, 4:4:4 chroma) and are not reduced below the configured 2560x1600 ceiling.
- Android protocol is unchanged; no APK rebuild is required.

## Install
1. Close all old ShadowPad Desktop windows.
2. Extract this archive to a new folder.
3. Install Python 3.10+ and run `Run-ShadowPad.bat` (or use `Build-Windows-EXE.bat`).
4. Reconnect the Android app using the shown IP and PIN.
5. Use **Record key** and press a key (ESC cancels recording), or select Mouse Button 4/5 from the list.

## Notes
- The selected area is captured at native pixel size for small crops. Enlarging a physically tiny crop on the tablet cannot create detail that was not present in the original screen pixels; choose a larger area when you need more readable content.
- The bridge simulates mouse input, not native pressure-sensitive Windows Ink.
- If the target app runs as Administrator, run ShadowPad at the same privilege level.
