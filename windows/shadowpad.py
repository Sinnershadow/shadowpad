"""ShadowPad Windows bridge. Local-network only; pairs with the Android companion by PIN."""
from __future__ import annotations
import asyncio, base64, ctypes, json, secrets, socket, threading, time
import tkinter as tk
from tkinter import ttk, messagebox
from typing import Optional

import mss
from PIL import Image
import io
import websockets

HOST, PORT = "0.0.0.0", 8765
JPEG_QUALITY, STREAM_FPS = 65, 15
PIN = f"{secrets.randbelow(1_000_000):06d}"
clients = set()
state = {"rect": None, "drawing": False, "running": True}
loop_ref = None

# Win32 mouse input. Coordinates are physical desktop pixels.
user32 = ctypes.windll.user32
MOUSEEVENTF_MOVE = 0x0001
MOUSEEVENTF_LEFTDOWN = 0x0002
MOUSEEVENTF_LEFTUP = 0x0004

def mouse_event(flags: int, x: int, y: int):
    user32.SetCursorPos(int(x), int(y))
    if flags:
        user32.mouse_event(flags, 0, 0, 0, 0)

def local_ips():
    found = []
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if not ip.startswith("127.") and ip not in found:
                found.append(ip)
    except OSError:
        pass
    return found or ["<find this PC's IPv4 address>"]

async def handler(ws):
    authed = False
    try:
        async for raw in ws:
            try: msg = json.loads(raw)
            except Exception: continue
            if not authed:
                if msg.get("type") == "auth" and secrets.compare_digest(str(msg.get("pin", "")), PIN):
                    authed = True; clients.add(ws)
                    await ws.send(json.dumps({"type":"status","ok":True,"message":"Connected"}))
                else:
                    await ws.close(code=4001, reason="Invalid PIN"); return
                continue
            if msg.get("type") == "pen":
                rect = state.get("rect")
                if not rect: continue
                try:
                    nx = max(0.0, min(1.0, float(msg.get("x", 0))))
                    ny = max(0.0, min(1.0, float(msg.get("y", 0))))
                except (ValueError, TypeError): continue
                x = round(rect[0] + nx * rect[2]); y = round(rect[1] + ny * rect[3])
                action = msg.get("action")
                if action == "down":
                    mouse_event(0, x, y); mouse_event(MOUSEEVENTF_LEFTDOWN, x, y); state["drawing"] = True
                elif action == "move":
                    mouse_event(0, x, y)
                elif action == "up":
                    mouse_event(MOUSEEVENTF_LEFTUP, x, y); state["drawing"] = False
    except websockets.ConnectionClosed:
        pass
    finally:
        clients.discard(ws)
        if state.get("drawing"):
            mouse_event(MOUSEEVENTF_LEFTUP, 0, 0); state["drawing"] = False

async def stream_loop():
    with mss.mss() as sct:
        while state["running"]:
            rect = state.get("rect")
            if rect and clients:
                try:
                    shot = sct.grab({"left":rect[0],"top":rect[1],"width":rect[2],"height":rect[3]})
                    img = Image.frombytes("RGB", shot.size, shot.rgb)
                    # Limit bandwidth while retaining enough detail for handwriting.
                    img.thumbnail((1600, 1000), Image.Resampling.LANCZOS)
                    buf = io.BytesIO(); img.save(buf, format="JPEG", quality=JPEG_QUALITY, optimize=True)
                    packet = json.dumps({"type":"frame","w":img.width,"h":img.height,"jpg":base64.b64encode(buf.getvalue()).decode("ascii")}, separators=(",",":"))
                    dead=[]
                    for ws in tuple(clients):
                        try: await ws.send(packet)
                        except Exception: dead.append(ws)
                    for ws in dead: clients.discard(ws)
                except Exception as e:
                    print("Capture error:", e)
            await asyncio.sleep(1 / STREAM_FPS)

async def server_main():
    async with websockets.serve(handler, HOST, PORT, max_size=8*1024*1024, ping_interval=20):
        await stream_loop()

def start_server():
    global loop_ref
    def runner():
        loop = asyncio.new_event_loop(); loop_ref = loop; asyncio.set_event_loop(loop)
        loop.run_until_complete(server_main())
    threading.Thread(target=runner, daemon=True).start()

class App:
    def __init__(self, root):
        self.root=root; root.title("ShadowPad Desktop"); root.geometry("560x390"); root.resizable(False,False)
        root.configure(bg="#101827")
        style=ttk.Style(); style.theme_use("clam"); style.configure("TButton", padding=9)
        wrap= tk.Frame(root,bg="#101827",padx=22,pady=18); wrap.pack(fill="both",expand=True)
        tk.Label(wrap,text="SHADOWPAD",font=("Segoe UI",22,"bold"),fg="#f4f7fb",bg="#101827").pack(anchor="w")
        tk.Label(wrap,text="Tablet writing bridge for PDF Annotator",font=("Segoe UI",10),fg="#a9b8cc",bg="#101827").pack(anchor="w",pady=(0,16))
        self.info=tk.Label(wrap,text="Server starting…",font=("Segoe UI",10),fg="#7dd3fc",bg="#101827",justify="left",anchor="w"); self.info.pack(fill="x")
        self.pin=tk.Label(wrap,text=f"PAIRING PIN   {PIN}",font=("Consolas",17,"bold"),fg="#a7f3d0",bg="#1c2a3d",padx=12,pady=10); self.pin.pack(fill="x",pady=12)
        ttk.Button(wrap,text="Select writing area  (drag on screen)",command=self.select_area).pack(fill="x",pady=5)
        ttk.Button(wrap,text="Clear selected area",command=self.clear_area).pack(fill="x",pady=5)
        self.area=tk.Label(wrap,text="No area selected",fg="#d7e2ef",bg="#101827",font=("Segoe UI",10)); self.area.pack(anchor="w",pady=10)
        tk.Label(wrap,text="How to use: Open PDF Annotator → choose Pen → select an area here → connect the tablet using the IP and PIN. Keep the PDF view still while writing.",wraplength=510,justify="left",fg="#a9b8cc",bg="#101827",font=("Segoe UI",9)).pack(anchor="w",pady=6)
        self.update_info()
    def update_info(self):
        self.info.config(text="Connect both devices to the same Wi-Fi. Tablet address: " + ", ".join(local_ips()) + f"\nPort: {PORT}")
    def clear_area(self):
        state["rect"]=None; self.area.config(text="No area selected")
    def select_area(self):
        self.root.iconify()
        overlay=tk.Toplevel(self.root); overlay.attributes("-fullscreen",True); overlay.attributes("-topmost",True); overlay.attributes("-alpha",0.28); overlay.configure(bg="black")
        c=tk.Canvas(overlay,bg="#000000",highlightthickness=0,cursor="crosshair"); c.pack(fill="both",expand=True)
        c.create_text(30,25,anchor="nw",text="Drag to select the PDF writing area  •  ESC to cancel",fill="white",font=("Segoe UI",16,"bold"))
        start={}
        def down(e): start["x"],start["y"]=e.x_root,e.y_root; start["shape"]=c.create_rectangle(e.x,e.y,e.x,e.y,outline="#22d3ee",width=3,fill="#22d3ee",stipple="gray25")
        def move(e):
            if "shape" in start: c.coords(start["shape"],start["x"],start["y"],e.x_root,e.y_root)
        def up(e):
            if "shape" not in start: return
            x1,y1=start["x"],start["y"]; x2,y2=e.x_root,e.y_root
            l,t=sorted((x1,x2))[0],sorted((y1,y2))[0]; w,h=abs(x2-x1),abs(y2-y1)
            if w>=80 and h>=60:
                state["rect"]=(int(l),int(t),int(w),int(h)); self.area.config(text=f"Selected: {w} × {h} px  at ({l}, {t})")
            overlay.destroy(); self.root.deiconify(); self.root.lift()
        def cancel(_=None): overlay.destroy(); self.root.deiconify(); self.root.lift()
        c.bind("<ButtonPress-1>",down); c.bind("<B1-Motion>",move); c.bind("<ButtonRelease-1>",up); overlay.bind("<Escape>",cancel)

if __name__ == "__main__":
    try: user32.SetProcessDPIAware()
    except Exception: pass
    start_server(); root=tk.Tk(); App(root); root.mainloop(); state["running"]=False
