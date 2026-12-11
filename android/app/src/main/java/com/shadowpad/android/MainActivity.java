package com.shadowpad.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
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
import java.util.ArrayList;

public class MainActivity extends Activity {
    private EditText hostInput, pinInput;
    private TextView status;
    private PadView pad;
    private FrameLayout padRoot;
    private Button zoneButton, applyButton, cancelButton, settingsButton, quickModeButton;
    private boolean quickZoneEnabled = true, alignmentEnabled = false, quickWorkEnabled = false, quickZoneActive = false, quickFullscreen = false;
    private int quickIdleSeconds = 3, quickZonePercent = 32;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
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
        sub.setText("Connect over Wi-Fi or USB tethering");
        sub.setTextColor(0xffa9b8cc); sub.setPadding(0, 4, 0, 18); panel.addView(sub);
        hostInput = new EditText(this);
        hostInput.setSingleLine(); hostInput.setHint("Windows PC IP address");
        hostInput.setTextColor(Color.WHITE); hostInput.setHintTextColor(0xff8494aa);
        hostInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        panel.addView(hostInput);
        pinInput = new EditText(this); pinInput.setSingleLine(); pinInput.setInputType(2);
        pinInput.setHint("6-digit pairing PIN"); pinInput.setTextColor(Color.WHITE);
        pinInput.setHintTextColor(0xff8494aa); panel.addView(pinInput);
        Button connect = new Button(this); connect.setText("CONNECT"); panel.addView(connect);
        status = new TextView(this); status.setTextColor(0xff7dd3fc); status.setPadding(0, 14, 0, 0);
        status.setText(message == null ? "Enter the PC address and PIN shown in ShadowPad Desktop." : message);
        panel.addView(status);
        TextView usbHelp = new TextView(this);
        usbHelp.setText("USB: connect the tablet to the PC, enable USB tethering, then enter the PC's USB adapter IP.");
        usbHelp.setTextColor(0xffa9b8cc); usbHelp.setTextSize(12); usbHelp.setPadding(0, 18, 0, 0); panel.addView(usbHelp);
        connect.setOnClickListener(v -> connect());
        setContentView(panel);
    }

    private void connect() {
        final String host = hostInput.getText().toString().trim();
        final String pin = pinInput.getText().toString().trim();
        if (host.isEmpty() || pin.length() != 6) { status.setText("Enter the PC IP and 6-digit PIN."); return; }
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
                        } else if ("quick_zone_state".equals(type)) {
                            boolean active = o.optBoolean("active", false);
                            runOnUiThread(() -> {
                                if (quickZoneActive != active && pad != null) pad.requestTransition();
                                quickZoneActive = active;
                            });
                        } else if ("quick_fullscreen_state".equals(type)) {
                            boolean active = o.optBoolean("active", false);
                            runOnUiThread(() -> {
                                if (quickFullscreen != active && pad != null) pad.requestTransition();
                                quickFullscreen = active; quickZoneActive = active; updateQuickModeButton();
                            });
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
                    runOnUiThread(() -> { if (pad != null) pad.releaseFrames(); pad = null; showConnect("Disconnected: " + reason); });
                }
                @Override public void onError(Exception e) {
                    runOnUiThread(() -> { if (pad == null) showConnect("Connection error. Check IP, PIN and firewall."); });
                }
            };
            socket.setConnectionLostTimeout(15); socket.connect();
        } catch (Exception e) { status.setText("Invalid address."); }
    }

    private void loadZoneSettings() {
        android.content.SharedPreferences p = getSharedPreferences("shadowpad_zone", MODE_PRIVATE);
        quickZoneEnabled = p.getBoolean("quick_zone", true);
        alignmentEnabled = p.getBoolean("alignment", false);
        quickWorkEnabled = p.getBoolean("quick_work", false);
        quickIdleSeconds = p.getInt("quick_idle", 3);
        quickZonePercent = p.getInt("quick_zone_percent", 32);
        hasPreviousZone = p.getBoolean("has_previous", false);
        previousCenterY = p.getFloat("previous_center_y", 0.5f);
    }

    private void saveZoneSettings() {
        getSharedPreferences("shadowpad_zone", MODE_PRIVATE).edit()
                .putBoolean("quick_zone", quickZoneEnabled)
                .putBoolean("alignment", alignmentEnabled)
                .putBoolean("quick_work", quickWorkEnabled)
                .putInt("quick_idle", quickIdleSeconds)
                .putInt("quick_zone_percent", quickZonePercent)
                .putBoolean("has_previous", hasPreviousZone)
                .putFloat("previous_center_y", previousCenterY).apply();
    }

    private void showZoneSettings() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(4));
        CheckBox quick = new CheckBox(this);
        quick.setText("Quick Zone — enter Zone Changer with 5 taps");
        quick.setTextColor(0xff101827); quick.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff22d3ee));
        quick.setChecked(quickZoneEnabled); content.addView(quick);
        TextView quickHint = new TextView(this);
        quickHint.setText("Tap the screen five times quickly to open the full-desktop zone picker.");
        quickHint.setTextColor(0xff64748b); quickHint.setTextSize(12); quickHint.setPadding(dp(34), 0, 0, dp(12)); content.addView(quickHint);
        CheckBox quickWork = new CheckBox(this);
        quickWork.setText("QUICK WORK — tap anywhere to create an automatic zoom zone");
        quickWork.setTextColor(0xff101827); quickWork.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff22d3ee));
        quickWork.setChecked(quickWorkEnabled); content.addView(quickWork);
        TextView workHint = new TextView(this);
        workHint.setText("After writing stops, ShadowPad returns to the full desktop automatically.");
        workHint.setTextColor(0xff64748b); workHint.setTextSize(12); workHint.setPadding(dp(34), 0, 0, dp(8)); content.addView(workHint);
        TextView zoneSizeLabel = new TextView(this);
        zoneSizeLabel.setText("Quick Work Zone Size: " + quickZonePercent + "% of desktop");
        zoneSizeLabel.setTextColor(0xff101827); content.addView(zoneSizeLabel);
        SeekBar zoneSizeBar = new SeekBar(this); zoneSizeBar.setMax(60);
        zoneSizeBar.setProgress(Math.max(0, Math.min(60, quickZonePercent - 20)));
        zoneSizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                zoneSizeLabel.setText("Quick Work Zone Size: " + (progress + 20) + "% of desktop");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        content.addView(zoneSizeBar);
        TextView zoneSizeHint = new TextView(this);
        zoneSizeHint.setText("Smaller zones show a tighter area; the selected area is fitted to the tablet screen.");
        zoneSizeHint.setTextColor(0xff64748b); zoneSizeHint.setTextSize(11); content.addView(zoneSizeHint);
        TextView idleLabel = new TextView(this); idleLabel.setText("Return to full desktop after inactivity");
        idleLabel.setTextColor(0xff101827); content.addView(idleLabel);
        Spinner idleSpinner = new Spinner(this);
        String[] idleOptions = {"1 second", "2 seconds", "3 seconds", "4 seconds", "5 seconds", "7 seconds", "10 seconds", "15 seconds", "20 seconds", "30 seconds"};
        ArrayAdapter<String> idleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, idleOptions);
        idleSpinner.setAdapter(idleAdapter);
        int[] idleValues = {1,2,3,4,5,7,10,15,20,30};
        int idleIndex = 2; for (int i=0;i<idleValues.length;i++) if(idleValues[i]==quickIdleSeconds) idleIndex=i;
        idleSpinner.setSelection(idleIndex); content.addView(idleSpinner);
        CheckBox align = new CheckBox(this);
        align.setText("ALIGNMENT — keep the new zone on the previous zone's horizontal line");
        align.setTextColor(0xff101827); align.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff22d3ee));
        align.setChecked(alignmentEnabled); content.addView(align);
        TextView alignHint = new TextView(this);
        alignHint.setText("When enabled, the new zone keeps its vertical center aligned with the last applied zone.");
        alignHint.setTextColor(0xff64748b); alignHint.setTextSize(12); alignHint.setPadding(dp(34), 0, 0, 0); content.addView(alignHint);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("ZONE SETTINGS")
                .setView(content).setNegativeButton("CANCEL", (d, w) -> {})
                .setPositiveButton("SAVE", (d, w) -> {
                    quickZoneEnabled = quick.isChecked(); alignmentEnabled = align.isChecked();
                    quickWorkEnabled = quickWork.isChecked(); quickIdleSeconds = idleValues[idleSpinner.getSelectedItemPosition()];
                    quickZonePercent = zoneSizeBar.getProgress() + 20;
                    quickZoneActive = false; quickFullscreen = false; saveZoneSettings(); sendQuickWorkConfig(); updateZoneControls(false);
                }).create();
        dialog.show();
    }

    private GradientDrawable buttonBackground(int color) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(18f); return d;
    }
    private Button makeOverlayButton(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(Color.WHITE);
        b.setAllCaps(false); b.setTextSize(13); b.setBackground(buttonBackground(color));
        return b;
    }
    private void sendQuickWorkConfig() {
        try { JSONObject p = new JSONObject(); p.put("type", "quick_work_config"); p.put("enabled", quickWorkEnabled); p.put("idle_seconds", quickIdleSeconds); p.put("zone_percent", quickZonePercent); sendCommand(p); }
        catch (Exception ignored) { }
    }
    private void showPad() {
        if (pad != null) return;
        padRoot = new FrameLayout(this); padRoot.setBackgroundColor(Color.BLACK);
        pad = new PadView(this); padRoot.addView(pad, new FrameLayout.LayoutParams(-1, -1));
        zoneButton = makeOverlayButton("ZONE", 0xff0e7490);
        FrameLayout.LayoutParams zp = new FrameLayout.LayoutParams(dp(76), dp(44), Gravity.TOP | Gravity.RIGHT);
        zp.setMargins(0, dp(12), dp(12), 0); padRoot.addView(zoneButton, zp);
        zoneButton.setOnClickListener(v -> beginZoneSelection());
        quickModeButton = makeOverlayButton("FULL SCREEN", 0xff475569);
        FrameLayout.LayoutParams qp = new FrameLayout.LayoutParams(dp(124), dp(44), Gravity.TOP | Gravity.RIGHT);
        qp.setMargins(0, dp(12), dp(96), 0); padRoot.addView(quickModeButton, qp);
        quickModeButton.setOnClickListener(v -> toggleQuickFullscreen());
        settingsButton = makeOverlayButton("⚙", 0xff334155);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(48), dp(44), Gravity.TOP | Gravity.LEFT);
        sp.setMargins(dp(12), dp(12), 0, 0); padRoot.addView(settingsButton, sp);
        settingsButton.setOnClickListener(v -> showZoneSettings());
        applyButton = makeOverlayButton("APPLY NOW", 0xff0891b2);
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(dp(150), dp(48), Gravity.BOTTOM | Gravity.RIGHT);
        ap.setMargins(0, 0, dp(14), dp(14)); padRoot.addView(applyButton, ap);
        applyButton.setOnClickListener(v -> applyZone());
        cancelButton = makeOverlayButton("CANCEL", 0xff334155);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(dp(112), dp(48), Gravity.BOTTOM | Gravity.LEFT);
        cp.setMargins(dp(14), 0, 0, dp(14)); padRoot.addView(cancelButton, cp);
        cancelButton.setOnClickListener(v -> cancelZoneSelection());
        updateZoneControls(false); setContentView(padRoot); sendQuickWorkConfig();
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void updateZoneControls(boolean selecting) {
        if (zoneButton == null) return;
        zoneButton.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (settingsButton != null) settingsButton.setVisibility(selecting ? View.GONE : View.VISIBLE);
        if (quickModeButton != null) quickModeButton.setVisibility(selecting || !quickWorkEnabled ? View.GONE : View.VISIBLE);
        updateQuickModeButton();
        applyButton.setVisibility(selecting ? View.VISIBLE : View.GONE);
        cancelButton.setVisibility(selecting ? View.VISIBLE : View.GONE);
    }
    private void sendCommand(JSONObject packet) {
        if (socket != null && socket.isOpen()) socket.send(packet.toString());
    }
    private void updateQuickModeButton() {
        if (quickModeButton == null) return;
        quickModeButton.setText(quickFullscreen ? "AUTO ZONE" : "FULL SCREEN");
        quickModeButton.setBackground(buttonBackground(quickFullscreen ? 0xff0e7490 : 0xff475569));
    }
    private void toggleQuickFullscreen() {
        if (!quickWorkEnabled || socket == null || !socket.isOpen()) return;
        boolean next = !quickFullscreen;
        try {
            JSONObject packet = new JSONObject(); packet.put("type", "quick_fullscreen"); packet.put("enabled", next);
            sendCommand(packet);
            quickFullscreen = next; quickZoneActive = next;
            if (pad != null) pad.requestTransition();
            updateQuickModeButton();
        } catch (Exception ignored) { }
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
            pad.setSelecting(false); updateZoneControls(false); if (quickWorkEnabled) quickZoneActive = true;
        } catch (Exception ignored) { }
    }
    private void cancelZoneSelection() {
        try { JSONObject packet = new JSONObject(); packet.put("type", "cancel_select"); sendCommand(packet); } catch (Exception ignored) { }
        if (pad != null) pad.setSelecting(false); updateZoneControls(false);
    }

    private class PadView extends View {
        private final AtomicReference<Bitmap> pendingFrame = new AtomicReference<>();
        private Bitmap currentFrame;
        private Bitmap transitionFrame;
        private long transitionStartMs;
        private boolean transitionRequested;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint transitionPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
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
        void requestTransition() { transitionRequested=true; }
        void offerFrame(Bitmap bitmap) { Bitmap previous=pendingFrame.getAndSet(bitmap); if(previous!=null&&previous!=bitmap)previous.recycle(); postInvalidateOnAnimation(); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); canvas.drawColor(Color.BLACK);
            Bitmap newest=pendingFrame.getAndSet(null);
            if(newest!=null){
                Bitmap old=currentFrame;
                if(old!=null && !old.isRecycled() && old.getWidth()>0 && old.getHeight()>0) {
                    float oldRatio=(float)old.getWidth()/old.getHeight();
                    float newRatio=(float)newest.getWidth()/newest.getHeight();
                    if(transitionRequested || Math.abs(oldRatio-newRatio)>0.025f) {
                        if(transitionFrame!=null&&!transitionFrame.isRecycled())transitionFrame.recycle();
                        transitionFrame=old; transitionStartMs=android.os.SystemClock.uptimeMillis();
                    } else if(old!=newest) old.recycle();
                }
                currentFrame=newest;
                transitionRequested=false;
            }
            if(currentFrame!=null&&!currentFrame.isRecycled()){
                float scale=Math.min((float)getWidth()/currentFrame.getWidth(),(float)getHeight()/currentFrame.getHeight());
                drawWidth=currentFrame.getWidth()*scale; drawHeight=currentFrame.getHeight()*scale;
                drawLeft=(getWidth()-drawWidth)/2f; drawTop=(getHeight()-drawHeight)/2f;
                RectF destination=new RectF(drawLeft,drawTop,drawLeft+drawWidth,drawTop+drawHeight);
                if(transitionFrame!=null&&!transitionFrame.isRecycled()) {
                    float progress=Math.min(1f,(android.os.SystemClock.uptimeMillis()-transitionStartMs)/180f);
                    transitionPaint.setAlpha(Math.round((1f-progress)*255));
                    canvas.drawBitmap(transitionFrame,null,destination,transitionPaint);
                    transitionPaint.setAlpha(255);
                    if(progress>=1f) { transitionFrame.recycle(); transitionFrame=null; }
                    else postInvalidateOnAnimation();
                }
                if(transitionFrame!=null&&!transitionFrame.isRecycled()) {
                    float progress=Math.min(1f,(android.os.SystemClock.uptimeMillis()-transitionStartMs)/180f);
                    paint.setAlpha(Math.round(progress*255));
                    canvas.drawBitmap(currentFrame,null,destination,paint);
                    paint.setAlpha(255);
                } else {
                    canvas.drawBitmap(currentFrame,null,destination,paint);
                }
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
            c.drawText("ALL DISPLAYS  •  DRAG TO MOVE  •  CORNER TO RESIZE",drawLeft+dp(8),Math.max(dp(20),t-dp(10)),border);
            border.setStyle(Paint.Style.STROKE);
        }
        private float clamp(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
        private float normX(float x){return clamp((x-drawLeft)/Math.max(1,drawWidth),0,1);}
        private float normY(float y){return clamp((y-drawTop)/Math.max(1,drawHeight),0,1);}
        float[] getSelection(){return new float[]{sx,sy,ex,ey};}
        private void sendPoint(String action,float x,float y){
            if(socket==null||!socket.isOpen()||drawWidth<=0||drawHeight<=0)return;
            float nx=(x-drawLeft)/drawWidth, ny=(y-drawTop)/drawHeight;
            if(nx<0||nx>1||ny<0||ny>1)return;
            try{JSONObject p=new JSONObject();p.put("type","pen");p.put("action",action);p.put("x",nx);p.put("y",ny);socket.send(p.toString());}catch(Exception ignored){}
        }
        private void sendStroke(MotionEvent e,float x,float y){
            if(socket==null||!socket.isOpen()||drawWidth<=0||drawHeight<=0)return;
            try{JSONArray points=new JSONArray();for(int i=0;i<e.getHistorySize();i++)addPoint(points,e.getHistoricalX(i),e.getHistoricalY(i));addPoint(points,x,y);if(points.length()==0)return;JSONObject p=new JSONObject();p.put("type","pen");p.put("action","stroke");p.put("points",points);socket.send(p.toString());}catch(Exception ignored){}
        }
        private void addPoint(JSONArray points,float x,float y)throws Exception{float nx=(x-drawLeft)/drawWidth,ny=(y-drawTop)/drawHeight;if(nx<0||nx>1||ny<0||ny>1)return;JSONArray point=new JSONArray();point.put(nx);point.put(ny);points.put(point);}
        private final ArrayList<float[]> pendingTaps = new ArrayList<>();
        private final Handler tapHandler = new Handler(Looper.getMainLooper());
        private final Runnable finishTapSequence = () -> {
            if (pendingTaps.size() >= 5 && quickZoneEnabled) {
                pendingTaps.clear(); beginZoneSelection();
            } else {
                for (float[] point : pendingTaps) { sendPoint("down", point[0], point[1]); sendPoint("up", point[0], point[1]); }
                pendingTaps.clear();
            }
        };
        private boolean penStarted;
        private float touchStartX, touchStartY;

        private void flushPendingTaps() {
            tapHandler.removeCallbacks(finishTapSequence);
            for (float[] point : pendingTaps) { sendPoint("down", point[0], point[1]); sendPoint("up", point[0], point[1]); }
            pendingTaps.clear();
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
                    touchStartX=x; touchStartY=y; penStarted=false; drawing=true;
                    if (quickWorkEnabled && !quickZoneActive && !quickFullscreen) {
                        if (socket != null && socket.isOpen() && drawWidth > 0 && drawHeight > 0) {
                            try { JSONObject q = new JSONObject(); q.put("type", "quick_touch"); q.put("x", normX(x)); q.put("y", normY(y)); socket.send(q.toString()); requestTransition(); quickZoneActive = true; }
                            catch (Exception ignored) { }
                        }
                        drawing=false; return true;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if(!penStarted && (Math.abs(x-touchStartX)>dp(9)||Math.abs(y-touchStartY)>dp(9))){
                        flushPendingTaps(); penStarted=true; sendPoint("down",touchStartX,touchStartY);
                    }
                    if(penStarted) sendStroke(event,x,y);
                    return true;
                case MotionEvent.ACTION_UP:
                    if(penStarted){ sendPoint("up",x,y); }
                    else if(drawing){
                        if(quickWorkEnabled) {
                            // In a selected zone or manual full-screen mode, a short tap is a click.
                            // A drag is handled by the penStarted path above.
                            if (quickZoneActive) { sendPoint("down", x, y); sendPoint("up", x, y); }
                        }
                        else if(quickZoneEnabled){
                            pendingTaps.add(new float[]{x,y});
                            tapHandler.removeCallbacks(finishTapSequence);
                            tapHandler.postDelayed(finishTapSequence, 420);
                        } else { sendPoint("down",x,y); sendPoint("up",x,y); }
                    }
                    drawing=false; penStarted=false; return true;
                case MotionEvent.ACTION_CANCEL:
                    if(penStarted)sendPoint("up",x,y); drawing=false; penStarted=false; return true;
                default:return true;
            }
        }
        void releaseFrames(){tapHandler.removeCallbacks(finishTapSequence); pendingTaps.clear(); Bitmap p=pendingFrame.getAndSet(null);if(p!=null&&!p.isRecycled())p.recycle();if(currentFrame!=null&&!currentFrame.isRecycled())currentFrame.recycle();if(transitionFrame!=null&&!transitionFrame.isRecycled())transitionFrame.recycle();currentFrame=null;transitionFrame=null;}
    }
    @Override public void onBackPressed(){if(socket!=null)socket.close();if(pad!=null)pad.releaseFrames();pad=null;showConnect(null);}
    @Override protected void onDestroy(){if(socket!=null)socket.close();if(pad!=null)pad.releaseFrames();super.onDestroy();}
}
