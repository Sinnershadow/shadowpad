package com.shadowpad.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.content.Context;
import android.widget.*;
import android.graphics.drawable.GradientDrawable;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private EditText hostInput, pinInput;
    private TextView status;
    private PadView pad;
    private FrameLayout padRoot;
    private Button zoneButton, applyButton, cancelButton, settingsButton;
    private boolean alignmentEnabled = false;
    private final ExecutorService inputSender = Executors.newSingleThreadExecutor();
    private float previousCenterY = 0.5f;
    private boolean hasPreviousZone = false;
    private WebSocketClient socket;
    private int desktopLeft, desktopTop, desktopWidth, desktopHeight;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        loadZoneSettings();
        showConnect(null);
    }

    private void showConnect(String message) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        panel.setPadding(28, 24, 28, 24);
        panel.setBackgroundColor(Color.rgb(16, 24, 39));
        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.shadowpad_brand);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(104, 104);
        brandParams.gravity = Gravity.CENTER_HORIZONTAL;
        brandIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        panel.addView(brandIcon, brandParams);
        TextView credit = new TextView(this);
        credit.setText("made by sinner_shadow"); credit.setTextColor(0xff22d3ee);
        credit.setTextSize(12); credit.setGravity(Gravity.CENTER); credit.setPadding(0, 0, 0, 8);
        panel.addView(credit);
        TextView title = new TextView(this);
        title.setText("SHADOWPAD"); title.setTextColor(Color.WHITE);
        title.setTextSize(26); title.setTypeface(null, 1); panel.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Connect over Wi-Fi or USB");
        sub.setTextColor(0xffa9b8cc); sub.setPadding(0, 4, 0, 18); panel.addView(sub);
        hostInput = new EditText(this);
        hostInput.setSingleLine(); hostInput.setHint("PC IP address");
        hostInput.setTextColor(Color.WHITE); hostInput.setHintTextColor(0xff8494aa);
        hostInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        panel.addView(hostInput);
        pinInput = new EditText(this); pinInput.setSingleLine(); pinInput.setInputType(2);
        pinInput.setHint("6-digit pairing PIN"); pinInput.setTextColor(Color.WHITE);
        pinInput.setHintTextColor(0xff8494aa); panel.addView(pinInput);
        Button connect = new Button(this); connect.setText("Connect"); panel.addView(connect);
        status = new TextView(this); status.setTextColor(0xff7dd3fc); status.setPadding(0, 14, 0, 0);
        status.setText(message == null ? "Enter the IP address and PIN shown in the Windows app." : message);
        panel.addView(status);
        TextView usbHelp = new TextView(this);
        usbHelp.setText("For USB connection, connect your tablet, enable USB tethering, then enter your PC IP address.");
        usbHelp.setTextColor(0xffa9b8cc); usbHelp.setTextSize(12); usbHelp.setPadding(0, 18, 0, 0); panel.addView(usbHelp);
        connect.setOnClickListener(v -> connect());
        setContentView(panel);
    }

    private void connect() {
        final String host = hostInput.getText().toString().trim();
        final String pin = pinInput.getText().toString().trim();
        if (host.isEmpty() || pin.length() != 6) { status.setText("Enter the PC IP address and 6-digit PIN."); return; }
        status.setText("Connecting…");
        try {
            socket = new WebSocketClient(new URI("ws://" + host + ":8765")) {
                @Override public void onOpen(ServerHandshake h) {
                    try { JSONObject a = new JSONObject(); a.put("type", "auth"); a.put("pin", pin); send(a.toString()); }
                    catch (Exception ignored) { }
                }
                @Override public void onMessage(String message) {
                    try {
                        JSONObject o = new JSONObject(message);
                        String type = o.optString("type", "");
                        if (o.optBoolean("ok")) runOnUiThread(() -> showPad());
                        if ("desktop_info".equals(type)) {
                            int l=o.optInt("left"), t=o.optInt("top"), w=o.optInt("width"), h=o.optInt("height");
                            runOnUiThread(() -> { desktopLeft=l; desktopTop=t; desktopWidth=w; desktopHeight=h; });
                        } else if ("region_set".equals(type)) {
                            runOnUiThread(() -> { if (pad != null) pad.setSelecting(false); updateZoneControls(false); });
                        } else if ("selection_cancelled".equals(type)) {
                            runOnUiThread(() -> { if (pad != null) pad.setSelecting(false); updateZoneControls(false); });
                        } else if (o.has("message") && !o.optBoolean("ok")) {
                            runOnUiThread(() -> { if (status != null) status.setText(o.optString("message")); });
                        }
                    } catch (Exception ignored) { }
                }
                @Override public void onMessage(ByteBuffer bytes) {
                    try {
                        ByteBuffer copy = bytes.slice(); byte[] data = new byte[copy.remaining()]; copy.get(data);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bitmap != null) {
                            PadView target = pad;
                            if (target != null) target.offerFrame(bitmap); else bitmap.recycle();
                        }
                    } catch (Exception ignored) { }
                }
                @Override public void onClose(int code, String reason, boolean remote) {
                    runOnUiThread(() -> { if (pad != null) pad.releaseFrames(); pad = null; showConnect("Connection closed: " + reason); });
                }
                @Override public void onError(Exception e) {
                    runOnUiThread(() -> { if (pad == null) showConnect("Connection error. Check the IP address, PIN, and firewall settings."); });
                }
            };
            socket.setConnectionLostTimeout(15); socket.connect();
        } catch (Exception e) { status.setText("The entered address is invalid."); }
    }

    private void loadZoneSettings() {
        android.content.SharedPreferences p = getSharedPreferences("shadowpad_zone", MODE_PRIVATE);
        alignmentEnabled = p.getBoolean("alignment", false);
        hasPreviousZone = p.getBoolean("has_previous", false);
        previousCenterY = p.getFloat("previous_center_y", 0.5f);
    }

    private void saveZoneSettings() {
        getSharedPreferences("shadowpad_zone", MODE_PRIVATE).edit()
                .putBoolean("alignment", alignmentEnabled)
                .putBoolean("has_previous", hasPreviousZone)
                .putFloat("previous_center_y", previousCenterY).apply();
    }

    private void showZoneSettings() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(4));
        CheckBox align = new CheckBox(this);
        align.setText("Align with previous region");
        align.setTextColor(0xff101827); align.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff22d3ee));
        align.setChecked(alignmentEnabled); content.addView(align);
        TextView alignHint = new TextView(this);
        alignHint.setText("The new region will keep the same vertical center as the previous region.");
        alignHint.setTextColor(0xff64748b); alignHint.setTextSize(12); alignHint.setPadding(dp(34), 0, 0, 0); content.addView(alignHint);
        new AlertDialog.Builder(this).setTitle("Region Settings")
                .setView(content).setNegativeButton("Cancel", (d, w) -> {})
                .setPositiveButton("Save", (d, w) -> { alignmentEnabled = align.isChecked(); saveZoneSettings(); })
                .show();
    }
    private GradientDrawable buttonBackground(int color) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(18f); return d;
    }
    private Button makeOverlayButton(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(Color.WHITE);
        b.setAllCaps(false); b.setTextSize(13); b.setBackground(buttonBackground(color));
        return b;
    }
    private void showPad() {
        if (pad != null) return;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        root.setBackgroundColor(Color.BLACK);
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(8), dp(4), dp(8), dp(4));
        toolbar.setBackgroundColor(0xff101827);
        zoneButton = makeOverlayButton("Region", 0xff0e7490);
        settingsButton = makeOverlayButton("Settings", 0xff334155);
        applyButton = makeOverlayButton("Apply", 0xff0891b2);
        cancelButton = makeOverlayButton("Cancel", 0xff334155);
        toolbar.addView(zoneButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        toolbar.addView(new View(this), new LinearLayout.LayoutParams(dp(6), 1));
        toolbar.addView(settingsButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        toolbar.addView(applyButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        toolbar.addView(cancelButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        zoneButton.setOnClickListener(v -> beginZoneSelection());
        settingsButton.setOnClickListener(v -> showZoneSettings());
        applyButton.setOnClickListener(v -> applyZone());
        cancelButton.setOnClickListener(v -> cancelZoneSelection());
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(54)));
        pad = new PadView(this);
        root.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1));
        padRoot = new FrameLayout(this);
        padRoot.addView(root, new FrameLayout.LayoutParams(-1, -1));
        updateZoneControls(false);
        setContentView(padRoot);
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void updateZoneControls(boolean selecting) {
        if (zoneButton == null) return;
        zoneButton.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (settingsButton != null) settingsButton.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (applyButton != null) applyButton.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (cancelButton != null) cancelButton.setVisibility(selecting ? View.VISIBLE : View.GONE);
    }
    private void sendCommand(JSONObject packet) {
        if (socket != null && socket.isOpen()) socket.send(packet.toString());
    }
    private void beginZoneSelection() {
        if (pad == null || socket == null || !socket.isOpen()) return;
        try {
            JSONObject request = new JSONObject(); request.put("type", "select_mode"); sendCommand(request);
            pad.setSelecting(true); updateZoneControls(true);
        } catch (Exception ignored) { }
    }
    private void applyZone() {
        if (pad == null || desktopWidth <= 0 || desktopHeight <= 0) return;
        float[] r = pad.getSelection();
        if (alignmentEnabled && hasPreviousZone) {
            float hNorm = r[3] - r[1];
            float alignedTop = previousCenterY - hNorm / 2f;
            alignedTop = Math.max(0f, Math.min(1f - hNorm, alignedTop));
            r[1] = alignedTop; r[3] = alignedTop + hNorm;
        }
        int x = desktopLeft + Math.round(r[0] * desktopWidth);
        int y = desktopTop + Math.round(r[1] * desktopHeight);
        int w = Math.max(8, Math.round((r[2] - r[0]) * desktopWidth));
        int h = Math.max(8, Math.round((r[3] - r[1]) * desktopHeight));
        x = Math.max(desktopLeft, Math.min(x, desktopLeft + desktopWidth - 8));
        y = Math.max(desktopTop, Math.min(y, desktopTop + desktopHeight - 8));
        w = Math.min(w, desktopLeft + desktopWidth - x); h = Math.min(h, desktopTop + desktopHeight - y);
        try {
            JSONObject packet = new JSONObject(); packet.put("type", "set_region");
            packet.put("x", x); packet.put("y", y); packet.put("width", w); packet.put("height", h);
            sendCommand(packet);
            previousCenterY = (r[1] + r[3]) / 2f; hasPreviousZone = true; saveZoneSettings();
            pad.setSelecting(false); updateZoneControls(false);
        } catch (Exception ignored) { }
    }
    private void cancelZoneSelection() {
        try { JSONObject packet = new JSONObject(); packet.put("type", "cancel_select"); sendCommand(packet); } catch (Exception ignored) { }
        if (pad != null) pad.setSelecting(false); updateZoneControls(false);
    }

    private class PadView extends View {
        private final AtomicReference<Bitmap> pendingFrame = new AtomicReference<>();
        private Bitmap currentFrame;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shade = new Paint(); private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean drawing, selecting;
        private float drawLeft, drawTop, drawWidth, drawHeight;
        private float sx=.22f, sy=.18f, ex=.78f, ey=.82f;
        private float downX, downY, startX, startY, startEx, startEy;
        private int dragMode;
        PadView(Context context) {
            super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null);
            shade.setColor(0x99030b18); border.setColor(0xff22d3ee); border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(dp(3));
            handle.setColor(0xff22d3ee); handle.setStyle(Paint.Style.FILL);
        }
        void setSelecting(boolean value) { selecting=value; drawing=false; invalidate(); }
        void offerFrame(Bitmap bitmap) { Bitmap previous=pendingFrame.getAndSet(bitmap); if(previous!=null&&previous!=bitmap)previous.recycle(); postInvalidateOnAnimation(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); canvas.drawColor(Color.BLACK);
            Bitmap newest=pendingFrame.getAndSet(null);
            if(newest!=null){ Bitmap old=currentFrame; currentFrame=newest; if(old!=null&&old!=newest&&!old.isRecycled())old.recycle(); }
            if(currentFrame!=null&&!currentFrame.isRecycled()){
                float scale=Math.min((float)getWidth()/currentFrame.getWidth(),(float)getHeight()/currentFrame.getHeight());
                drawWidth=currentFrame.getWidth()*scale; drawHeight=currentFrame.getHeight()*scale;
                drawLeft=(getWidth()-drawWidth)/2f; drawTop=(getHeight()-drawHeight)/2f;
                canvas.drawBitmap(currentFrame,null,new RectF(drawLeft,drawTop,drawLeft+drawWidth,drawTop+drawHeight),paint);
                if(selecting) drawSelection(canvas);
            } else if(selecting) {
                border.setTextSize(dp(18)); border.setStyle(Paint.Style.FILL);
                canvas.drawText("Waiting for desktop preview…",dp(24),getHeight()/2f,border); border.setStyle(Paint.Style.STROKE);
            }
            if(pendingFrame.get()!=null)postInvalidateOnAnimation();
        }
        private void drawSelection(Canvas c) {
            float l=drawLeft+sx*drawWidth, t=drawTop+sy*drawHeight, r=drawLeft+ex*drawWidth, b=drawTop+ey*drawHeight;
            c.drawRect(drawLeft,drawTop,drawLeft+drawWidth,t,shade);
            c.drawRect(drawLeft,b,drawLeft+drawWidth,drawTop+drawHeight,shade);
            c.drawRect(drawLeft,t,l,b,shade); c.drawRect(r,t,drawLeft+drawWidth,b,shade);
            c.drawRect(l,t,r,b,border);
            float radius=dp(8); c.drawCircle(r,b,radius,handle);
            border.setStyle(Paint.Style.FILL); border.setTextSize(dp(13));
            c.drawText("All displays • Drag to move • Drag the corner to resize",drawLeft+dp(8),Math.max(dp(20),t-dp(10)),border);
            border.setStyle(Paint.Style.STROKE);
        }
        private float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
        private float normX(float x){return clamp((x-drawLeft)/Math.max(1,drawWidth),0,1);}
        private float normY(float y){return clamp((y-drawTop)/Math.max(1,drawHeight),0,1);}
        float[] getSelection(){return new float[]{sx,sy,ex,ey};}
        private float strokeStartX, strokeStartY;
        private boolean penStarted;
        private float strokeGainBase = 2.35f;
        private float microGain(float radiusDp) {
            float t = Math.max(0f, Math.min(1f, radiusDp / 150f));
            float eased = t * t * (3f - 2f * t);
            return strokeGainBase - (strokeGainBase - 1f) * eased;
        }
        private float[] mapInk(float x, float y) {
            float density = getResources().getDisplayMetrics().density;
            float dx = x - strokeStartX, dy = y - strokeStartY;
            float radiusDp = (float)Math.hypot(dx, dy) / Math.max(0.5f, density);
            float gain = microGain(radiusDp);
            float mappedX = strokeStartX + dx * gain;
            float mappedY = strokeStartY + dy * gain;
            float nx = (mappedX - drawLeft) / Math.max(1f, drawWidth);
            float ny = (mappedY - drawTop) / Math.max(1f, drawHeight);
            return new float[]{Math.max(0f, Math.min(1f, nx)), Math.max(0f, Math.min(1f, ny))};
        }
        private void sendPacket(JSONObject packet) {
            final String payload = packet.toString();
            try { inputSender.execute(() -> {
                WebSocketClient active = socket;
                if (active != null && active.isOpen()) {
                    try { active.send(payload); } catch (Exception ignored) { }
                }
            }); } catch (java.util.concurrent.RejectedExecutionException ignored) { }
        }
        private void sendPoint(String action,float x,float y){
            if(drawWidth<=0||drawHeight<=0)return;
            float[] n = mapInk(x,y);
            try{JSONObject p=new JSONObject();p.put("type","pen");p.put("action",action);p.put("x",n[0]);p.put("y",n[1]);sendPacket(p);}catch(Exception ignored){}
        }
        private void sendStroke(MotionEvent e){
            if(drawWidth<=0||drawHeight<=0)return;
            try{
                JSONArray points=new JSONArray();
                for(int i=0;i<e.getHistorySize();i++){
                    float[] n=mapInk(e.getHistoricalX(i),e.getHistoricalY(i));
                    JSONArray point=new JSONArray();point.put(n[0]);point.put(n[1]);points.put(point);
                }
                float[] n=mapInk(e.getX(),e.getY());
                JSONArray point=new JSONArray();point.put(n[0]);point.put(n[1]);points.put(point);
                JSONObject p=new JSONObject();p.put("type","pen");p.put("action","stroke");p.put("points",points);sendPacket(p);
            }catch(Exception ignored){}
        }

        @Override public boolean onTouchEvent(MotionEvent event){
            float x=event.getX(), y=event.getY();
            if(selecting){
                if(drawWidth<=0||drawHeight<=0)return true;
                float nx=normX(x), ny=normY(y);
                float l=drawLeft+sx*drawWidth, t=drawTop+sy*drawHeight, r=drawLeft+ex*drawWidth, b=drawTop+ey*drawHeight;
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        downX=nx; downY=ny; startX=sx; startY=sy; startEx=ex; startEy=ey;
                        float handleDist=(float)Math.hypot(x-r,y-b);
                        if(handleDist<dp(30)) dragMode=2;
                        else if(x>=l&&x<=r&&y>=t&&y<=b) dragMode=1;
                        else dragMode=3;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx=nx-downX, dy=ny-downY;
                        if(dragMode==1){
                            float w=startEx-startX, h=startEy-startY;
                            sx=clamp(startX+dx,0,1-w); sy=clamp(startY+dy,0,1-h); ex=sx+w; ey=sy+h;
                        } else if(dragMode==2){
                            ex=clamp(startEx+dx,sx+.05f,1); ey=clamp(startEy+dy,sy+.05f,1);
                        } else {
                            sx=Math.min(downX,nx); sy=Math.min(downY,ny);
                            ex=Math.max(downX,nx); ey=Math.max(downY,ny);
                            if(ex-sx<.05f)ex=Math.min(1f,sx+.05f);
                            if(ey-sy<.05f)ey=Math.min(1f,sy+.05f);
                        }
                        invalidate(); return true;
                    case MotionEvent.ACTION_UP:
                        dragMode=0; invalidate(); MainActivity.this.applyZone(); return true;
                    case MotionEvent.ACTION_CANCEL: dragMode=0; return true;
                }
                return true;
            }
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if (x < drawLeft || y < drawTop || x > drawLeft + drawWidth || y > drawTop + drawHeight) return true;
                    strokeStartX=x; strokeStartY=y; penStarted=true; drawing=true;
                    strokeGainBase = event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ? 1.65f : 2.35f;
                    sendPoint("down",x,y);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if(penStarted) sendStroke(event);
                    return true;
                case MotionEvent.ACTION_UP:
                    if(penStarted) sendPoint("up",x,y);
                    drawing=false; penStarted=false; return true;
                case MotionEvent.ACTION_CANCEL:
                    if(penStarted)sendPoint("up",x,y); drawing=false; penStarted=false; return true;
                default:return true;
            }
        }
        void releaseFrames(){ Bitmap p=pendingFrame.getAndSet(null);if(p!=null&&!p.isRecycled())p.recycle();if(currentFrame!=null&&!currentFrame.isRecycled())currentFrame.recycle();currentFrame=null;}
    }
    @Override public void onBackPressed(){if(socket!=null)socket.close();if(pad!=null)pad.releaseFrames();pad=null;showConnect(null);}
    @Override protected void onDestroy(){if(socket!=null)socket.close();if(pad!=null)pad.releaseFrames();inputSender.shutdownNow();super.onDestroy();}
}
