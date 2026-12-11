"""ShadowPad Windows bridge with configurable global mouse-button shortcuts."""
from __future__ import annotations

import asyncio
import ctypes
import ctypes.wintypes
import io
import json
import queue
import sys
import secrets
import socket
import threading
import time
from pathlib import Path

import mss
import psutil
import websockets
from PIL import Image
import tkinter as tk
from tkinter import ttk

APP_VERSION = "2.1.0"
# Keep screen-capture coordinates and SendInput coordinates in the same
# physical-pixel coordinate space on high-DPI / scaled Windows displays.
try:
    ctypes.windll.user32.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4))
except Exception:
    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(2)
    except Exception:
        pass

HOST, PORT = "0.0.0.0", 8765
JPEG_QUALITY, STREAM_FPS = 82, 24
PREVIEW_FPS = 15
MAX_FRAME_SIZE = (1920, 1200)
PIN = f"{secrets.randbelow(1_000_000):06d}"
clients = set()
selection_clients = set()
state = {"rect": None, "drawing": False, "running": True, "quick_work": False, "quick_idle": 3, "quick_zone_percent": 32, "quick_fullscreen": False, "last_pen": 0.0}
CONFIG_PATH = Path(__file__).with_name("shadowpad-settings.json")

user32 = ctypes.windll.user32
WM_XBUTTONDOWN = 0x020B
XBUTTON1 = 0x0001  # commonly Mouse Button 4
XBUTTON2 = 0x0002  # commonly Mouse Button 5
WH_MOUSE_LL = 14
WH_KEYBOARD_LL = 13
WM_KEYDOWN = 0x0100
WM_SYSKEYDOWN = 0x0104


# Use SendInput rather than SetCursorPos for pen movement. Some annotation
# applications consume the injected mouse stream and do not reliably treat a
# cursor warp as a continuous drag.
INPUT_MOUSE = 0
MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004
MOUSEEVENTF_ABSOLUTE = 0x8000
MOUSEEVENTF_VIRTUALDESK = 0x4000

class MOUSEINPUT(ctypes.Structure):
    _fields_ = [
        ("dx", ctypes.wintypes.LONG), ("dy", ctypes.wintypes.LONG),
        ("mouseData", ctypes.wintypes.DWORD), ("dwFlags", ctypes.wintypes.DWORD),
        ("time", ctypes.wintypes.DWORD), ("dwExtraInfo", ctypes.c_size_t),
    ]

class INPUT_UNION(ctypes.Union):
    _fields_ = [("mi", MOUSEINPUT)]

class INPUT(ctypes.Structure):
    _anonymous_ = ("u",)
    _fields_ = [("type", ctypes.wintypes.DWORD), ("u", INPUT_UNION)]

user32.SendInput.argtypes = (ctypes.wintypes.UINT, ctypes.POINTER(INPUT), ctypes.c_int)
user32.SendInput.restype = ctypes.wintypes.UINT


def mouse_event(flags: int, x: int, y: int):
    left = user32.GetSystemMetrics( SM_XVIRTUALSCREEN )
    top = user32.GetSystemMetrics( SM_YVIRTUALSCREEN )
    width = max(1, user32.GetSystemMetrics(SM_CXVIRTUALSCREEN) - 1)
    height = max(1, user32.GetSystemMetrics(SM_CYVIRTUALSCREEN) - 1)
    nx = max(0, min(65535, round((int(x) - left) * 65535 / width)))
    ny = max(0, min(65535, round((int(y) - top) * 65535 / height)))
    move_flags = MOUSEEVENTF_MOVE | MOUSEEVENTF_ABSOLUTE | MOUSEEVENTF_VIRTUALDESK
    events = [INPUT(type=INPUT_MOUSE, mi=MOUSEINPUT(nx, ny, 0, move_flags, 0, 0))]
    if flags:
        events.append(INPUT(type=INPUT_MOUSE, mi=MOUSEINPUT(0, 0, 0, flags, 0, 0)))
    array = (INPUT * len(events))(*events)
    sent = user32.SendInput(len(events), array, ctypes.sizeof(INPUT))
    if sent != len(events):
        # Do not silently fall back to cursor warping for pen strokes:
        # a warp moves the pointer but does not reliably preserve a drag.
        raise OSError(f"SendInput accepted {sent}/{len(events)} mouse events")

SM_XVIRTUALSCREEN = 76
SM_YVIRTUALSCREEN = 77
SM_CXVIRTUALSCREEN = 78
SM_CYVIRTUALSCREEN = 79


def ipv4_interfaces():
    found = []
    try:
        for adapter, addresses in psutil.net_if_addrs().items():
            for address in addresses:
                if address.family == socket.AF_INET:
                    ip = address.address
                    if not ip.startswith(("127.", "169.254.")):
                        found.append((adapter, ip))
    except Exception:
        pass
    if not found:
        try:
            for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
                ip = info[4][0]
                if not ip.startswith("127.") and all(item[1] != ip for item in found):
                    found.append(("Network", ip))
        except OSError:
            pass
    return found or [("Network", "Find this PC's IPv4 address")]


def monitor_count():
    with mss.mss() as screen:
        return max(1, len(screen.monitors) - 1)


def desktop_bounds():
    """Return the complete Windows virtual desktop, including every monitor."""
    with mss.mss() as screen:
        monitor = screen.monitors[0]
        return (int(monitor["left"]), int(monitor["top"]),
                int(monitor["width"]), int(monitor["height"]))


def encode_capture(rect, preview=False):
    with mss.mss() as screen:
        shot = screen.grab({"left": rect[0], "top": rect[1], "width": rect[2], "height": rect[3]})
    image = Image.frombytes("RGB", shot.size, shot.rgb)
    output = io.BytesIO()
    if preview:
        # Full virtual-desktop preview is scaled for a responsive zone picker.
        image.thumbnail((1920, 1200), Image.Resampling.LANCZOS)
        image.save(output, format="JPEG", quality=78, optimize=False, progressive=False, subsampling=1)
    else:
        # Use JPEG consistently for live frames. Small PNG frames caused
        # sudden bandwidth spikes and uneven frame delivery on Wi-Fi.
        image.thumbnail(MAX_FRAME_SIZE, Image.Resampling.LANCZOS)
        image.save(output, format="JPEG", quality=JPEG_QUALITY, optimize=False,
                   progressive=False, subsampling=1)
    return output.getvalue()


def capture_jpeg(rect):
    return encode_capture(rect, preview=False)


def capture_desktop_preview():
    return encode_capture(desktop_bounds(), preview=True)


def apply_pen_point(action, nx, ny, rect):
    x = round(rect[0] + max(0.0, min(1.0, float(nx))) * max(0, rect[2] - 1))
    y = round(rect[1] + max(0.0, min(1.0, float(ny))) * max(0, rect[3] - 1))
    if action == "down":
        # Send cursor positioning and button-down in one SendInput batch.
        # Splitting these into two calls can create a one-frame jump in apps
        # that sample the pointer between the calls (notably PDF annotators).
        mouse_event(MOUSEEVENTF_LEFTDOWN, x, y)
        state["drawing"] = True
        state["last_pen"] = time.monotonic()
    elif action == "move":
        mouse_event(0, x, y)
        state["last_pen"] = time.monotonic()
    elif action == "up":
        mouse_event(MOUSEEVENTF_LEFTUP, x, y)
        state["drawing"] = False
        state["last_pen"] = time.monotonic()


async def handler(ws):
    authed = False
    try:
        async for raw in ws:
            if isinstance(raw, bytes):
                continue
            try:
                msg = json.loads(raw)
            except (ValueError, TypeError):
                continue
            kind = msg.get("type")
            if not authed:
                if kind == "auth" and secrets.compare_digest(str(msg.get("pin", "")), PIN):
                    authed = True
                    clients.add(ws)
                    await ws.send(json.dumps({"type": "status", "ok": True, "message": "Connected"}))
                else:
                    await ws.close(code=4001, reason="Invalid PIN")
                    return
                continue

            if kind == "quick_work_config":
                state["quick_work"] = bool(msg.get("enabled", False))
                try:
                    state["quick_idle"] = max(1, min(30, int(msg.get("idle_seconds", 3))))
                except (TypeError, ValueError):
                    state["quick_idle"] = 3
                try:
                    state["quick_zone_percent"] = max(20, min(80, int(msg.get("zone_percent", 32))))
                except (TypeError, ValueError):
                    state["quick_zone_percent"] = 32
                state["quick_fullscreen"] = False
                state["rect"] = None if state["quick_work"] else state.get("rect")
                await ws.send(json.dumps({"type": "quick_zone_state", "active": False}))
                await ws.send(json.dumps({"type": "quick_fullscreen_state", "active": False}))
                continue
            if kind == "quick_fullscreen" and state.get("quick_work"):
                enabled = bool(msg.get("enabled", False))
                state["quick_fullscreen"] = enabled
                state["rect"] = desktop_bounds() if enabled else None
                state["last_pen"] = time.monotonic()
                await ws.send(json.dumps({"type": "quick_fullscreen_state", "active": enabled}))
                await ws.send(json.dumps({"type": "quick_zone_state", "active": enabled}))
                continue
            if kind == "quick_touch" and state.get("quick_work") and not state.get("quick_fullscreen"):

                bounds = desktop_bounds()
                try:
                    nx = max(0.0, min(1.0, float(msg.get("x", 0.5))))
                    ny = max(0.0, min(1.0, float(msg.get("y", 0.5))))
                    left, top, dw, dh = bounds
                    zone_scale = state["quick_zone_percent"] / 100.0
                    rw, rh = max(240, round(dw * zone_scale)), max(180, round(dh * zone_scale))
                    rw, rh = min(rw, dw), min(rh, dh)
                    cx, cy = left + round(nx * dw), top + round(ny * dh)
                    x = max(left, min(cx - rw // 2, left + dw - rw))
                    y = max(top, min(cy - rh // 2, top + dh - rh))
                    state["rect"] = (x, y, rw, rh)
                    state["last_pen"] = time.monotonic()
                    await ws.send(json.dumps({"type": "quick_zone_state", "active": True}))
                except (TypeError, ValueError, OverflowError):
                    await ws.send(json.dumps({"type": "error", "message": "Could not create Quick Work zone."}))
                continue

            if kind == "select_mode":
                bounds = desktop_bounds()
                selection_clients.add(ws)
                await ws.send(json.dumps({"type": "desktop_info", "left": bounds[0], "top": bounds[1],
                                          "width": bounds[2], "height": bounds[3], "monitors": monitor_count()}))
                continue
            if kind == "cancel_select":
                selection_clients.discard(ws)
                await ws.send(json.dumps({"type": "selection_cancelled"}))
                continue
            if kind == "set_region":
                try:
                    bounds = desktop_bounds()
                    x, y = int(msg["x"]), int(msg["y"])
                    width, height = int(msg["width"]), int(msg["height"])
                    left, top, desktop_w, desktop_h = bounds
                    x = max(left, min(x, left + desktop_w - 8))
                    y = max(top, min(y, top + desktop_h - 8))
                    width = max(8, min(width, left + desktop_w - x))
                    height = max(8, min(height, top + desktop_h - y))
                    state["rect"] = (x, y, width, height)
                    state["last_pen"] = time.monotonic()
                    selection_clients.discard(ws)
                    await ws.send(json.dumps({"type": "region_set", "rect": state["rect"]}))
                    print(f"Android selected area: {width}x{height} at ({x},{y})")
                except (KeyError, ValueError, TypeError, OverflowError):
                    await ws.send(json.dumps({"type": "error", "message": "Invalid screen region."}))
                continue

            if kind != "pen":
                continue
            rect = state.get("rect")
            if not rect or ws in selection_clients:
                continue
            action = msg.get("action")
            try:
                if action == "stroke":
                    for point in msg.get("points", []):
                        if isinstance(point, list) and len(point) >= 2:
                            apply_pen_point("move", point[0], point[1], rect)
                elif action in ("down", "move", "up"):
                    apply_pen_point(action, msg.get("x", 0), msg.get("y", 0), rect)
            except (ValueError, TypeError, OverflowError, OSError):
                continue
    except websockets.ConnectionClosed:
        pass
    finally:
        clients.discard(ws)
        selection_clients.discard(ws)
        if state.get("drawing"):
            mouse_event(MOUSEEVENTF_LEFTUP, 0, 0)
            state["drawing"] = False


async def stream_loop():
    next_frame = time.perf_counter()
    while state["running"]:
        active = tuple(clients)
        if state.get("quick_work") and not state.get("quick_fullscreen") and state.get("rect") and not state.get("drawing"):
            if time.monotonic() - float(state.get("last_pen", 0.0)) >= float(state.get("quick_idle", 3)):
                state["rect"] = None
                for client in active:
                    try:
                        await client.send(json.dumps({"type": "quick_zone_state", "active": False}))
                    except Exception:
                        pass
        preview_targets = tuple(client for client in active if client in selection_clients)
        pad_targets = tuple(client for client in active if client not in selection_clients)
        quick_overview_targets = tuple(client for client in pad_targets if state.get("quick_work") and not state.get("rect"))
        if preview_targets or quick_overview_targets:
            try:
                frame = await asyncio.to_thread(capture_desktop_preview)
                targets = tuple(dict.fromkeys(preview_targets + quick_overview_targets))
                await asyncio.gather(*(client.send(frame) for client in targets), return_exceptions=True)
            except Exception as exc:
                print("Desktop preview error:", exc)
        rect = state.get("rect")
        if rect and pad_targets:
            try:
                frame = await asyncio.to_thread(capture_jpeg, rect)
                await asyncio.gather(*(client.send(frame) for client in pad_targets), return_exceptions=True)
            except Exception as exc:
                print("Capture/stream error:", exc)
        target_fps = PREVIEW_FPS if (preview_targets or quick_overview_targets) else STREAM_FPS
        next_frame += 1.0 / target_fps
        delay = max(0.0, next_frame - time.perf_counter())
        if delay == 0:
            next_frame = time.perf_counter()
        await asyncio.sleep(delay)


async def server_main():
    async with websockets.serve(
        handler, HOST, PORT, max_size=2 * 1024 * 1024, max_queue=1,
        ping_interval=20, compression=None, write_limit=64 * 1024,
    ):
        await stream_loop()


def start_server():
    def runner():
        loop = asyncio.new_event_loop()
        asyncio.set_event_loop(loop)
        loop.run_until_complete(server_main())
    threading.Thread(target=runner, daemon=True, name="ShadowPad-WebSocket").start()


class POINT(ctypes.Structure):
    _fields_ = [("x", ctypes.c_long), ("y", ctypes.c_long)]


ULONG_PTR = ctypes.c_size_t


class MSLLHOOKSTRUCT(ctypes.Structure):
    _fields_ = [
        ("pt", POINT), ("mouseData", ctypes.c_uint), ("flags", ctypes.c_uint),
        ("time", ctypes.c_uint), ("dwExtraInfo", ULONG_PTR),
    ]


class KBDLLHOOKSTRUCT(ctypes.Structure):
    _fields_ = [("vkCode", ctypes.c_uint), ("scanCode", ctypes.c_uint),
                ("flags", ctypes.c_uint), ("time", ctypes.c_uint),
                ("dwExtraInfo", ULONG_PTR)]


# Low-level hook callbacks use pointer-sized WPARAM/LPARAM values.  Using
# c_void_p for LPARAM and leaving CallNextHookEx untyped makes ctypes default
# to 32-bit C ints on 64-bit Windows, causing "OverflowError" in the hook.
HOOKPROC = ctypes.WINFUNCTYPE(
    ctypes.c_ssize_t, ctypes.c_int, ctypes.c_size_t, ctypes.c_ssize_t
)
user32.SetWindowsHookExW.argtypes = (ctypes.c_int, HOOKPROC, ctypes.c_void_p, ctypes.wintypes.DWORD)
user32.SetWindowsHookExW.restype = ctypes.c_void_p
user32.UnhookWindowsHookEx.argtypes = (ctypes.c_void_p,)
user32.UnhookWindowsHookEx.restype = ctypes.wintypes.BOOL
user32.CallNextHookEx.argtypes = (ctypes.c_void_p, ctypes.c_int, ctypes.c_size_t, ctypes.c_ssize_t)
user32.CallNextHookEx.restype = ctypes.c_ssize_t
user32.GetMessageW.argtypes = (ctypes.POINTER(ctypes.wintypes.MSG), ctypes.c_void_p, ctypes.wintypes.UINT, ctypes.wintypes.UINT)
user32.GetMessageW.restype = ctypes.c_int
user32.TranslateMessage.argtypes = (ctypes.POINTER(ctypes.wintypes.MSG),)
user32.TranslateMessage.restype = ctypes.wintypes.BOOL
user32.DispatchMessageW.argtypes = (ctypes.POINTER(ctypes.wintypes.MSG),)
user32.DispatchMessageW.restype = ctypes.c_ssize_t


class App:
    def __init__(self, root):
        self.root = root
        self.root.title("ShadowPad Desktop")
        self.root.geometry("700x650")
        self.brand_icon = None
        try:
            asset_root = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent.parent))
            icon_path = asset_root / "assets" / "shadowpad_ui_icon.png"
            if not icon_path.exists():
                icon_path = Path(__file__).resolve().parent.parent / "assets" / "shadowpad_ui_icon.png"
            self.brand_icon = tk.PhotoImage(file=str(icon_path))
            self.root.iconphoto(True, self.brand_icon)
        except Exception:
            pass
        self.root.minsize(620, 590)
        self.root.configure(bg="#101827")
        self.events = queue.SimpleQueue()
        self.overlay = None
        self.recording_target = None
        self.hook_status = "Starting global mouse shortcut listener…"
        self.bindings = self.load_bindings()

        style = ttk.Style()
        style.theme_use("clam")
        style.configure("TButton", padding=8)
        style.configure("TCombobox", padding=5)

        wrap = tk.Frame(root, bg="#101827", padx=22, pady=16)
        wrap.pack(fill="both", expand=True)
        header = tk.Frame(wrap, bg="#101827")
        header.pack(fill="x")
        if self.brand_icon is not None:
            tk.Label(header, image=self.brand_icon, bg="#101827").pack(side="left", padx=(0, 12))
        heading = tk.Frame(header, bg="#101827")
        heading.pack(side="left", fill="y", pady=5)
        tk.Label(heading, text="SHADOWPAD", font=("Segoe UI", 22, "bold"), fg="#f4f7fb", bg="#101827").pack(anchor="w")
        tk.Label(heading, text="made by sinner_shadow", font=("Segoe UI", 9, "bold"), fg="#22d3ee", bg="#101827").pack(anchor="w")
        tk.Label(wrap, text=f"v{APP_VERSION} • Wi-Fi optimized • Quick Work • Full Screen toggle • multi-monitor", font=("Segoe UI", 10), fg="#a9b8cc", bg="#101827").pack(anchor="w", pady=(6, 10))

        self.info = tk.Label(wrap, text="Server starting…", font=("Segoe UI", 10), fg="#7dd3fc", bg="#101827", justify="left", anchor="w")
        self.info.pack(fill="x")
        self.pin = tk.Label(wrap, text=f"PAIRING PIN   {PIN}", font=("Consolas", 17, "bold"), fg="#a7f3d0", bg="#1c2a3d", padx=12, pady=9)
        self.pin.pack(fill="x", pady=9)

        tk.Label(wrap, text="GLOBAL SHORTCUTS", font=("Segoe UI", 10, "bold"), fg="#f4f7fb", bg="#101827").pack(anchor="w", pady=(6, 3))
        binds = tk.Frame(wrap, bg="#101827")
        binds.pack(fill="x")
        tk.Label(binds, text="New selection", fg="#d7e2ef", bg="#101827", width=18, anchor="w").grid(row=0, column=0, sticky="w", pady=4)
        self.select_var = tk.StringVar(value=self.bindings["select"])
        self.select_combo = ttk.Combobox(binds, textvariable=self.select_var, state="readonly", values=("Mouse Button 4", "Mouse Button 5", "Disabled"), width=20)
        self.select_combo.grid(row=0, column=1, sticky="w", padx=5)
        ttk.Button(binds, text="Record key", command=lambda: self.begin_recording("select")).grid(row=0, column=2, padx=4)
        tk.Label(binds, text="Show/move old area", fg="#d7e2ef", bg="#101827", width=18, anchor="w").grid(row=1, column=0, sticky="w", pady=4)
        self.move_var = tk.StringVar(value=self.bindings["move"])
        self.move_combo = ttk.Combobox(binds, textvariable=self.move_var, state="readonly", values=("Mouse Button 4", "Mouse Button 5", "Disabled"), width=20)
        self.move_combo.grid(row=1, column=1, sticky="w", padx=5)
        ttk.Button(binds, text="Record key", command=lambda: self.begin_recording("move")).grid(row=1, column=2, padx=4)
        ttk.Button(binds, text="Save", command=self.save_bindings).grid(row=0, column=3, rowspan=2, padx=8)
        tk.Label(wrap, text="Default: Button 5 = draw a new area • Button 4 = show/move the previous area", fg="#93c5fd", bg="#101827", font=("Segoe UI", 9)).pack(anchor="w", pady=(4, 7))

        ttk.Button(wrap, text="Select new writing area", command=lambda: self.open_overlay("select")).pack(fill="x", pady=3)
        ttk.Button(wrap, text="Show / move current area", command=lambda: self.open_overlay("move")).pack(fill="x", pady=3)
        ttk.Button(wrap, text="Clear current area", command=self.clear_area).pack(fill="x", pady=3)

        self.area = tk.Label(wrap, text="No area selected", fg="#d7e2ef", bg="#101827", font=("Segoe UI", 9), anchor="w")
        self.area.pack(fill="x", pady=(7, 2))
        self.adapter_text = tk.Label(wrap, text="", fg="#d7e2ef", bg="#101827", font=("Segoe UI", 9), justify="left", anchor="w")
        self.adapter_text.pack(fill="x", pady=3)

        tk.Label(wrap, text="DEBUG / STATUS", font=("Segoe UI", 9, "bold"), fg="#f4f7fb", bg="#101827").pack(anchor="w", pady=(7, 2))
        self.debug = tk.Text(wrap, height=5, bg="#0b1220", fg="#a7f3d0", insertbackground="white", relief="flat", font=("Consolas", 8), wrap="word")
        self.debug.pack(fill="x")
        self.log("App started. SendInput pen stream enabled; waiting for Android connection.")
        self.log(f"Pairing PIN: {PIN}")
        self.update_info()
        self.start_mouse_hook()
        self.poll_events()
        self.root.protocol("WM_DELETE_WINDOW", self.on_close)

    def log(self, message):
        stamp = time.strftime("%H:%M:%S")
        try:
            self.debug.insert("end", f"[{stamp}] {message}\n")
            self.debug.see("end")
        except tk.TclError:
            pass

    def load_bindings(self):
        defaults = {"select": "Mouse Button 5", "move": "Mouse Button 4"}
        try:
            if CONFIG_PATH.exists():
                saved = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
                for key in defaults:
                    value = saved.get(key)
                    if value in ("Mouse Button 4", "Mouse Button 5", "Disabled") or (isinstance(value, str) and value.startswith("Key: ")):
                        defaults[key] = value
        except Exception:
            pass
        return defaults

    def save_bindings(self):
        self.bindings = {"select": self.select_var.get(), "move": self.move_var.get()}
        if self.bindings["select"] != "Disabled" and self.bindings["select"] == self.bindings["move"]:
            self.log("Shortcut conflict: choose different buttons for selection and move.")
            return
        try:
            CONFIG_PATH.write_text(json.dumps(self.bindings, indent=2), encoding="utf-8")
            self.log(f"Shortcuts saved: new area={self.bindings['select']}; move area={self.bindings['move']}")
        except OSError as exc:
            self.log(f"Could not save shortcuts: {exc}")

    def begin_recording(self, target):
        self.recording_target = target
        label = "New selection" if target == "select" else "Show/move old area"
        self.log(f"Press a keyboard key now to bind it to: {label}. ESC cancels.")

    @staticmethod
    def key_name(vk, scan):
        if 0x41 <= vk <= 0x5A or 0x30 <= vk <= 0x39:
            return chr(vk)
        if 0x70 <= vk <= 0x87:
            return f"F{vk - 0x6F}"
        names = {0x08:"Backspace", 0x09:"Tab", 0x0D:"Enter", 0x1B:"ESC",
                 0x20:"Space", 0x21:"PageUp", 0x22:"PageDown", 0x23:"End",
                 0x24:"Home", 0x25:"Left", 0x26:"Up", 0x27:"Right", 0x28:"Down",
                 0x2D:"Insert", 0x2E:"Delete", 0x5B:"LeftWin", 0x5C:"RightWin"}
        return names.get(vk, f"VK_{vk:02X}")

    def start_mouse_hook(self):
        def hook_thread():
            mouse_callback = HOOKPROC(self._mouse_hook_callback)
            keyboard_callback = HOOKPROC(self._keyboard_hook_callback)
            self._hook_callback = mouse_callback
            self._keyboard_hook_callback_ref = keyboard_callback
            mouse_handle = user32.SetWindowsHookExW(WH_MOUSE_LL, mouse_callback, None, 0)
            keyboard_handle = user32.SetWindowsHookExW(WH_KEYBOARD_LL, keyboard_callback, None, 0)
            if not mouse_handle:
                self.events.put(("log", "Global mouse hook failed."))
            if not keyboard_handle:
                self.events.put(("log", "Global keyboard hook failed."))
            if mouse_handle or keyboard_handle:
                self.events.put(("log", "Global mouse + keyboard shortcuts active."))
            msg = ctypes.wintypes.MSG()
            while state["running"]:
                result = user32.GetMessageW(ctypes.byref(msg), None, 0, 0)
                if result <= 0:
                    break
                user32.TranslateMessage(ctypes.byref(msg))
                user32.DispatchMessageW(ctypes.byref(msg))
            if mouse_handle:
                user32.UnhookWindowsHookEx(mouse_handle)
            if keyboard_handle:
                user32.UnhookWindowsHookEx(keyboard_handle)
        threading.Thread(target=hook_thread, daemon=True, name="ShadowPad-InputHook").start()

    def _mouse_hook_callback(self, n_code, w_param, l_param):
        if n_code >= 0 and w_param == WM_XBUTTONDOWN:
            data = ctypes.cast(l_param, ctypes.POINTER(MSLLHOOKSTRUCT)).contents
            button = (data.mouseData >> 16) & 0xFFFF
            if button == XBUTTON1:
                self.events.put(("hotkey", "Mouse Button 4"))
            elif button == XBUTTON2:
                self.events.put(("hotkey", "Mouse Button 5"))
        return user32.CallNextHookEx(None, n_code, w_param, l_param)

    def _keyboard_hook_callback(self, n_code, w_param, l_param):
        if n_code >= 0 and w_param in (WM_KEYDOWN, WM_SYSKEYDOWN):
            data = ctypes.cast(l_param, ctypes.POINTER(KBDLLHOOKSTRUCT)).contents
            name = self.key_name(int(data.vkCode), int(data.scanCode))
            self.events.put(("keyboard", f"Key: {name}"))
        return user32.CallNextHookEx(None, n_code, w_param, l_param)

    def poll_events(self):
        try:
            while True:
                kind, value = self.events.get_nowait()
                if kind == "log":
                    self.log(value)
                elif kind == "hotkey":
                    self.handle_hotkey(value)
                elif kind == "keyboard":
                    if self.recording_target:
                        if value == "Key: ESC":
                            self.log("Key recording cancelled.")
                            self.recording_target = None
                        else:
                            target = self.recording_target
                            variable = self.select_var if target == "select" else self.move_var
                            variable.set(value)
                            self.recording_target = None
                            self.save_bindings()
                            self.log(f"Recorded {value}.")
                    elif value in (self.bindings.get("select"), self.bindings.get("move")):
                        self.handle_hotkey(value)
        except queue.Empty:
            pass
        if state["running"]:
            self.root.after(35, self.poll_events)

    def handle_hotkey(self, button):
        if self.overlay is not None:
            return
        if button == self.bindings.get("select"):
            self.log(f"{button} pressed: new-area selection mode.")
            self.open_overlay("select", restore_main=False)
        elif button == self.bindings.get("move"):
            if state.get("rect"):
                self.log(f"{button} pressed: show/move previous area.")
                self.open_overlay("move", restore_main=False)
            else:
                self.log("Move shortcut pressed, but no area exists yet. Use the new-area shortcut first.")

    def update_info(self):
        interfaces = ipv4_interfaces()
        self.info.config(text=f"Listening on all adapters  •  Port: {PORT}\nConnect using one of these PC addresses:")
        self.adapter_text.config(text="\n".join(f"{name}: {ip}" for name, ip in interfaces))

    def clear_area(self):
        state["rect"] = None
        selection_clients.clear()
        self.area.config(text="No area selected")
        self.log("Writing area cleared.")

    def open_overlay(self, mode, restore_main=True):
        if self.overlay is not None:
            return
        if mode == "move" and not state.get("rect"):
            self.log("No previous area to move.")
            return
        self.root.iconify()
        overlay = tk.Toplevel(self.root)
        self.overlay = overlay
        overlay.attributes("-fullscreen", True)
        overlay.attributes("-topmost", True)
        overlay.attributes("-alpha", 0.30)
        overlay.configure(bg="black")
        overlay.update_idletasks()
        origin_x, origin_y = overlay.winfo_rootx(), overlay.winfo_rooty()
        canvas = tk.Canvas(overlay, bg="#000000", highlightthickness=0, cursor="crosshair")
        canvas.pack(fill="both", expand=True)
        current = state.get("rect")
        instruction = ("DRAG: draw a NEW rectangle  •  ESC: cancel" if mode == "select"
                       else "DRAG INSIDE the outlined rectangle to MOVE it  •  ESC: close")
        canvas.create_text(28, 24, anchor="nw", text=instruction, fill="white", font=("Segoe UI", 15, "bold"))
        selection_id = None
        if current:
            x, y, w, h = current
            selection_id = canvas.create_rectangle(x-origin_x, y-origin_y, x-origin_x+w, y-origin_y+h,
                                                   outline="#22d3ee", width=3, fill="#22d3ee", stipple="gray25")
        drag = {}

        def close_overlay():
            if self.overlay is overlay:
                self.overlay = None
            try:
                overlay.destroy()
            except tk.TclError:
                pass
            # A global shortcut should not bring the main ShadowPad window
            # back after the user deliberately minimized it. Button-driven
            # overlay actions keep the previous restore behavior.
            if restore_main:
                self.root.deiconify()
                self.root.lift()

        def left_down(event):
            if mode == "select":
                drag.clear()
                drag.update(kind="select", x=event.x, y=event.y, xr=event.x_root, yr=event.y_root)
                drag["shape"] = canvas.create_rectangle(event.x, event.y, event.x, event.y,
                                                         outline="#22d3ee", width=3, fill="#22d3ee", stipple="gray25")
            else:
                rect = state.get("rect")
                if not rect:
                    return
                rx, ry, rw, rh = rect
                if rx <= event.x_root <= rx+rw and ry <= event.y_root <= ry+rh:
                    drag.clear()
                    drag.update(kind="move", start_x=event.x_root, start_y=event.y_root, rect=rect)

        def left_move(event):
            if drag.get("kind") == "select":
                canvas.coords(drag["shape"], drag["x"], drag["y"], event.x, event.y)
            elif drag.get("kind") == "move":
                ox, oy, width, height = drag["rect"]
                dx, dy = event.x_root-drag["start_x"], event.y_root-drag["start_y"]
                nx, ny = ox+dx, oy+dy
                state["rect"] = (int(nx), int(ny), width, height)
                if selection_id is not None:
                    canvas.coords(selection_id, nx-origin_x, ny-origin_y, nx-origin_x+width, ny-origin_y+height)

        def left_up(event):
            if drag.get("kind") == "select":
                x1, y1 = drag["xr"], drag["yr"]
                x2, y2 = event.x_root, event.y_root
                left, top = min(x1, x2), min(y1, y2)
                width, height = abs(x2-x1), abs(y2-y1)
                if width >= 8 and height >= 8:
                    state["rect"] = (int(left), int(top), int(width), int(height))
                    self.area.config(text=f"Selected: {width} × {height} px at ({left}, {top})")
                    self.log(f"New area selected: {width}x{height} at ({left},{top}).")
                    close_overlay()
                else:
                    self.log("Selection too small; minimum is 8x8 pixels.")
            elif drag.get("kind") == "move":
                rect = state.get("rect")
                if rect:
                    self.area.config(text=f"Area: {rect[2]} × {rect[3]} px at ({rect[0]}, {rect[1]})")
                    self.log(f"Area repositioned to ({rect[0]},{rect[1]}).")
                close_overlay()
            drag.clear()

        canvas.bind("<ButtonPress-1>", left_down)
        canvas.bind("<B1-Motion>", left_move)
        canvas.bind("<ButtonRelease-1>", left_up)
        overlay.bind("<Escape>", lambda _e: close_overlay())
        overlay.focus_force()
        self.log("Selection overlay opened." if mode == "select" else "Previous-area overlay opened.")

    def on_close(self):
        state["running"] = False
        if state.get("drawing"):
            mouse_event(MOUSEEVENTF_LEFTUP, 0, 0)
        try:
            self.root.destroy()
        except tk.TclError:
            pass


if __name__ == "__main__":
    try:
        user32.SetProcessDPIAware()
    except Exception:
        pass
    start_server()
    root = tk.Tk()
    App(root)
    root.mainloop()
    state["running"] = False
