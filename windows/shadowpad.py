"""ShadowPad low-latency Windows bridge for the Android writing tablet."""
from __future__ import annotations

import asyncio
import ctypes
import io
import json
import secrets
import socket
import threading
import time
from typing import Optional

import mss
import psutil
import websockets
from PIL import Image
import tkinter as tk
from tkinter import ttk

HOST, PORT = "0.0.0.0", 8765
JPEG_QUALITY, STREAM_FPS = 62, 20
MAX_FRAME_SIZE = (1600, 1000)
PIN = f"{secrets.randbelow(1_000_000):06d}"
clients = set()
state = {"rect": None, "drawing": False, "running": True}

user32 = ctypes.windll.user32
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004


def mouse_event(flags: int, x: int, y: int):
    user32.SetCursorPos(int(x), int(y))
    if flags:
        user32.mouse_event(flags, 0, 0, 0, 0)


def ipv4_interfaces():
    """Return usable IPv4 addresses with adapter names (including USB/RNDIS)."""
    found = []
    try:
        for adapter, addresses in psutil.net_if_addrs().items():
            for address in addresses:
                if address.family == socket.AF_INET:
                    ip = address.address
                    if not ip.startswith("127.") and not ip.startswith("169.254."):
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


def capture_jpeg(rect):
    """Capture/encode away from the asyncio event loop so pen input stays responsive."""
    with mss.mss() as screen:
        shot = screen.grab({"left": rect[0], "top": rect[1], "width": rect[2], "height": rect[3]})
    image = Image.frombytes("RGB", shot.size, shot.rgb)
    image.thumbnail(MAX_FRAME_SIZE, Image.Resampling.BILINEAR)
    output = io.BytesIO()
    image.save(output, format="JPEG", quality=JPEG_QUALITY, optimize=False, progressive=False, subsampling=1)
    return output.getvalue()


def apply_pen_point(action, nx, ny, rect):
    x = round(rect[0] + max(0.0, min(1.0, float(nx))) * rect[2])
    y = round(rect[1] + max(0.0, min(1.0, float(ny))) * rect[3])
    if action == "down":
        mouse_event(0, x, y)
        mouse_event(MOUSEEVENTF_LEFTDOWN, x, y)
        state["drawing"] = True
    elif action == "move":
        mouse_event(0, x, y)
    elif action == "up":
        mouse_event(MOUSEEVENTF_LEFTUP, x, y)
        state["drawing"] = False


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
            if not authed:
                if msg.get("type") == "auth" and secrets.compare_digest(str(msg.get("pin", "")), PIN):
                    authed = True
                    clients.add(ws)
                    await ws.send(json.dumps({"type": "status", "ok": True, "message": "Connected"}))
                else:
                    await ws.close(code=4001, reason="Invalid PIN")
                    return
                continue

            if msg.get("type") != "pen":
                continue
            rect = state.get("rect")
            if not rect:
                continue
            action = msg.get("action")
            try:
                if action == "stroke":
                    for point in msg.get("points", []):
                        if isinstance(point, list) and len(point) >= 2:
                            apply_pen_point("move", point[0], point[1], rect)
                elif action in ("down", "move", "up"):
                    apply_pen_point(action, msg.get("x", 0), msg.get("y", 0), rect)
            except (ValueError, TypeError, OverflowError):
                continue
    except websockets.ConnectionClosed:
        pass
    finally:
        clients.discard(ws)
        if state.get("drawing"):
            mouse_event(MOUSEEVENTF_LEFTUP, 0, 0)
            state["drawing"] = False


async def stream_loop():
    next_frame = time.perf_counter()
    while state["running"]:
        rect = state.get("rect")
        if rect and clients:
            try:
                # Capture and JPEG encoding run in a worker thread, not the network loop.
                frame = await asyncio.to_thread(capture_jpeg, rect)
                if clients:
                    await asyncio.gather(*(client.send(frame) for client in tuple(clients)), return_exceptions=True)
            except Exception as exc:
                print("Capture/stream error:", exc)
        next_frame += 1.0 / STREAM_FPS
        delay = max(0.0, next_frame - time.perf_counter())
        if delay == 0:
            next_frame = time.perf_counter()
        await asyncio.sleep(delay)


async def server_main():
    async with websockets.serve(
        handler, HOST, PORT,
        max_size=2 * 1024 * 1024,
        max_queue=1,
        ping_interval=20,
        compression=None,
        write_limit=64 * 1024,
    ):
        await stream_loop()


def start_server():
    def runner():
        loop = asyncio.new_event_loop()
        asyncio.set_event_loop(loop)
        loop.run_until_complete(server_main())
    threading.Thread(target=runner, daemon=True, name="ShadowPad-WebSocket").start()


class App:
    def __init__(self, root):
        self.root = root
        root.title("ShadowPad Desktop")
        root.geometry("620x500")
        root.minsize(560, 460)
        root.configure(bg="#101827")
        style = ttk.Style()
        style.theme_use("clam")
        style.configure("TButton", padding=9)

        wrap = tk.Frame(root, bg="#101827", padx=22, pady=18)
        wrap.pack(fill="both", expand=True)
        tk.Label(wrap, text="SHADOWPAD", font=("Segoe UI", 22, "bold"), fg="#f4f7fb", bg="#101827").pack(anchor="w")
        tk.Label(wrap, text="Low-latency tablet writing bridge for PDF Annotator", font=("Segoe UI", 10), fg="#a9b8cc", bg="#101827").pack(anchor="w", pady=(0, 12))

        self.info = tk.Label(wrap, text="Server starting…", font=("Segoe UI", 10), fg="#7dd3fc", bg="#101827", justify="left", anchor="w")
        self.info.pack(fill="x")
        self.pin = tk.Label(wrap, text=f"PAIRING PIN   {PIN}", font=("Consolas", 17, "bold"), fg="#a7f3d0", bg="#1c2a3d", padx=12, pady=10)
        self.pin.pack(fill="x", pady=10)

        ttk.Button(wrap, text="Select writing area  (left-drag)", command=self.select_area).pack(fill="x", pady=4)
        ttk.Button(wrap, text="Move selected area  (right-drag inside it)", command=self.move_area).pack(fill="x", pady=4)
        ttk.Button(wrap, text="Clear selected area", command=self.clear_area).pack(fill="x", pady=4)

        self.area = tk.Label(wrap, text="No area selected", fg="#d7e2ef", bg="#101827", font=("Segoe UI", 10))
        self.area.pack(anchor="w", pady=(8, 4))
        self.adapter_text = tk.Label(wrap, text="", fg="#d7e2ef", bg="#101827", font=("Segoe UI", 9), justify="left", anchor="w")
        self.adapter_text.pack(fill="x", pady=3)
        self.update_info()

        help_text = (
            "Mouse controls: LEFT-drag in the selection overlay to create a new rectangle. "
            "RIGHT-drag inside the current rectangle to move it without changing its size. ESC cancels.\n\n"
            "USB connection: connect the Tab A8 to this PC with a data-capable USB cable, "
            "then on the tablet open Settings → Connections → Mobile Hotspot and Tethering → USB tethering. "
            "Use the PC IPv4 address shown beside the USB/RNDIS adapter in the Android app. "
            "Wi-Fi remains available as a fallback.\n\n"
            "PDF Annotator: open the PDF, select its Pen tool, then select the writing area in ShadowPad."
        )
        tk.Label(wrap, text=help_text, wraplength=570, justify="left", fg="#a9b8cc", bg="#101827", font=("Segoe UI", 9)).pack(anchor="w", pady=(8, 0))

    def update_info(self):
        interfaces = ipv4_interfaces()
        lines = [f"{name}: {ip}" for name, ip in interfaces]
        self.info.config(text=f"Listening on all adapters  •  Port: {PORT}\nConnect both devices using one of these PC addresses:")
        self.adapter_text.config(text="\n".join(lines))

    def clear_area(self):
        state["rect"] = None
        self.area.config(text="No area selected")

    def _open_overlay(self, mode):
        self.root.iconify()
        overlay = tk.Toplevel(self.root)
        overlay.attributes("-fullscreen", True)
        overlay.attributes("-topmost", True)
        overlay.attributes("-alpha", 0.30)
        overlay.configure(bg="black")
        overlay.update_idletasks()
        origin_x, origin_y = overlay.winfo_rootx(), overlay.winfo_rooty()
        canvas = tk.Canvas(overlay, bg="#000000", highlightthickness=0, cursor="crosshair")
        canvas.pack(fill="both", expand=True)

        current = state.get("rect")
        instruction = ("LEFT-drag: select new area  •  RIGHT-drag inside selection: move it  •  ESC: cancel"
                       if mode == "select" else "RIGHT-drag inside the outlined area to move it  •  ESC: cancel")
        canvas.create_text(28, 24, anchor="nw", text=instruction, fill="white", font=("Segoe UI", 15, "bold"))
        selection_id = None
        if current:
            x, y, w, h = current
            selection_id = canvas.create_rectangle(x - origin_x, y - origin_y, x - origin_x + w, y - origin_y + h,
                                                   outline="#22d3ee", width=3, fill="#22d3ee", stipple="gray25")

        drag = {}

        def left_down(event):
            if mode != "select":
                return
            drag.clear()
            drag.update(kind="select", x=event.x, y=event.y, xr=event.x_root, yr=event.y_root)
            drag["shape"] = canvas.create_rectangle(event.x, event.y, event.x, event.y,
                                                      outline="#22d3ee", width=3, fill="#22d3ee", stipple="gray25")

        def left_move(event):
            if drag.get("kind") == "select":
                canvas.coords(drag["shape"], drag["x"], drag["y"], event.x, event.y)

        def left_up(event):
            if drag.get("kind") != "select":
                return
            x1, y1 = drag["xr"], drag["yr"]
            x2, y2 = event.x_root, event.y_root
            left, top = min(x1, x2), min(y1, y2)
            width, height = abs(x2 - x1), abs(y2 - y1)
            if width >= 80 and height >= 60:
                state["rect"] = (int(left), int(top), int(width), int(height))
                self.area.config(text=f"Selected: {width} × {height} px at ({left}, {top})")
                close_overlay()

        def right_down(event):
            nonlocal selection_id
            rect = state.get("rect")
            if not rect:
                return
            rx, ry, rw, rh = rect
            if rx <= event.x_root <= rx + rw and ry <= event.y_root <= ry + rh:
                drag.clear()
                drag.update(kind="move", start_x=event.x_root, start_y=event.y_root, rect=rect)

        def right_move(event):
            if drag.get("kind") != "move":
                return
            ox, oy, width, height = drag["rect"]
            dx, dy = event.x_root - drag["start_x"], event.y_root - drag["start_y"]
            new_x, new_y = ox + dx, oy + dy
            state["rect"] = (int(new_x), int(new_y), width, height)
            if selection_id is not None:
                canvas.coords(selection_id, new_x - origin_x, new_y - origin_y,
                              new_x - origin_x + width, new_y - origin_y + height)
            self.area.config(text=f"Area moved to ({int(new_x)}, {int(new_y)})  •  {width} × {height} px")

        def close_overlay():
            try:
                overlay.destroy()
            except tk.TclError:
                pass
            self.root.deiconify()
            self.root.lift()

        def cancel(_event=None):
            close_overlay()

        canvas.bind("<ButtonPress-1>", left_down)
        canvas.bind("<B1-Motion>", left_move)
        canvas.bind("<ButtonRelease-1>", left_up)
        canvas.bind("<ButtonPress-3>", right_down)
        canvas.bind("<B3-Motion>", right_move)
        canvas.bind("<ButtonRelease-3>", lambda event: drag.clear())
        overlay.bind("<Escape>", cancel)
        overlay.focus_force()

    def select_area(self):
        self._open_overlay("select")

    def move_area(self):
        if not state.get("rect"):
            self.area.config(text="Select an area first.")
            return
        self._open_overlay("move")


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
