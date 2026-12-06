package com.shadowpad.android;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.content.Context;
import android.widget.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicReference;

public class MainActivity extends Activity {
    private EditText hostInput, pinInput;
    private TextView status;
    private PadView pad;
    private WebSocketClient socket;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        showConnect(null);
    }

    private void showConnect(String message) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(28, 24, 28, 24);
        panel.setBackgroundColor(Color.rgb(16, 24, 39));

        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(com.shadowpad.android.R.drawable.shadowpad_brand);
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(104, 104);
        brandParams.gravity = Gravity.CENTER_HORIZONTAL;
        brandParams.bottomMargin = 2;
        brandIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        panel.addView(brandIcon, brandParams);

        TextView credit = new TextView(this);
        credit.setText("made by sinner_shadow");
        credit.setTextColor(0xff22d3ee); credit.setTextSize(12);
        credit.setGravity(Gravity.CENTER); credit.setPadding(0, 0, 0, 8);
        panel.addView(credit);

        TextView title = new TextView(this);
        title.setText("SHADOWPAD"); title.setTextColor(Color.WHITE);
        title.setTextSize(26); title.setTypeface(null, 1); panel.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Connect over Wi-Fi or USB tethering");
        sub.setTextColor(0xffa9b8cc); sub.setPadding(0, 4, 0, 18); panel.addView(sub);

        hostInput = new EditText(this);
        hostInput.setSingleLine(); hostInput.setHint("Windows IP address (Wi-Fi or USB adapter)");
        hostInput.setTextColor(Color.WHITE); hostInput.setHintTextColor(0xff8494aa);
        hostInput.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI );
        panel.addView(hostInput);

        pinInput = new EditText(this);
        pinInput.setSingleLine(); pinInput.setInputType(2); pinInput.setHint("6-digit pairing PIN");
        pinInput.setTextColor(Color.WHITE); pinInput.setHintTextColor(0xff8494aa); panel.addView(pinInput);

        Button connect = new Button(this); connect.setText("CONNECT"); panel.addView(connect);
        status = new TextView(this); status.setTextColor(0xff7dd3fc);
        status.setPadding(0, 14, 0, 0); status.setText(message == null ? "Enter the PC address and PIN shown in ShadowPad Desktop." : message);
        panel.addView(status);

        TextView usbHelp = new TextView(this);
        usbHelp.setText("USB: connect the tablet to the PC, enable USB tethering in Android Settings, then enter the PC's USB network-adapter IP.");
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
                        if (o.optBoolean("ok")) runOnUiThread(() -> showPad());
                        else if (o.has("message")) runOnUiThread(() -> { if (status != null) status.setText(o.optString("message")); });
                    } catch (Exception ignored) { }
                }
                @Override public void onMessage(ByteBuffer bytes) {
                    try {
                        ByteBuffer copy = bytes.slice();
                        byte[] data = new byte[copy.remaining()]; copy.get(data);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                        if (bitmap != null) {
                            PadView target = pad;
                            if (target != null) target.offerFrame(bitmap);
                            else { bitmap.recycle(); }
                        }
                    } catch (Exception ignored) { }
                }
                @Override public void onClose(int code, String reason, boolean remote) {
                    runOnUiThread(() -> { pad = null; showConnect("Disconnected: " + reason); });
                }
                @Override public void onError(Exception e) {
                    runOnUiThread(() -> { if (pad == null) showConnect("Connection error. Check IP, PIN and firewall."); });
                }
            };
            socket.setConnectionLostTimeout(15);
            socket.connect();
        } catch (Exception e) { status.setText("Invalid address."); }
    }

    private void showPad() {
        if (pad != null) return;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        pad = new PadView(this);
        root.addView(pad, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private class PadView extends View {
        private final AtomicReference<Bitmap> pendingFrame = new AtomicReference<>();
        private Bitmap currentFrame;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private boolean drawing;
        private float drawLeft, drawTop, drawWidth, drawHeight;

        PadView(Context context) { super(context); setLayerType(View.LAYER_TYPE_HARDWARE, null); }

        void offerFrame(Bitmap bitmap) {
            Bitmap previous = pendingFrame.getAndSet(bitmap);
            if (previous != null && previous != bitmap) previous.recycle();
            postInvalidateOnAnimation();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas); canvas.drawColor(Color.BLACK);
            Bitmap newest = pendingFrame.getAndSet(null);
            if (newest != null) {
                Bitmap old = currentFrame; currentFrame = newest;
                if (old != null && old != newest && !old.isRecycled()) old.recycle();
            }
            if (currentFrame != null && !currentFrame.isRecycled()) {
                float scale = Math.min((float)getWidth() / currentFrame.getWidth(), (float)getHeight() / currentFrame.getHeight());
                drawWidth = currentFrame.getWidth() * scale; drawHeight = currentFrame.getHeight() * scale;
                drawLeft = (getWidth() - drawWidth) / 2f; drawTop = (getHeight() - drawHeight) / 2f;
                canvas.drawBitmap(currentFrame, null, new RectF(drawLeft, drawTop, drawLeft + drawWidth, drawTop + drawHeight), paint);
            }
            if (pendingFrame.get() != null) postInvalidateOnAnimation();
        }

        private void sendPoint(String action, float x, float y) {
            if (socket == null || !socket.isOpen() || drawWidth <= 0 || drawHeight <= 0) return;
            float nx = (x - drawLeft) / drawWidth, ny = (y - drawTop) / drawHeight;
            if (nx < 0 || nx > 1 || ny < 0 || ny > 1) return;
            try {
                JSONObject packet = new JSONObject(); packet.put("type", "pen"); packet.put("action", action);
                packet.put("x", nx); packet.put("y", ny); socket.send(packet.toString());
            } catch (Exception ignored) { }
        }

        private void sendStroke(MotionEvent event, float x, float y) {
            if (socket == null || !socket.isOpen() || drawWidth <= 0 || drawHeight <= 0) return;
            try {
                JSONArray points = new JSONArray();
                for (int i = 0; i < event.getHistorySize(); i++) addPoint(points, event.getHistoricalX(i), event.getHistoricalY(i));
                addPoint(points, x, y);
                if (points.length() == 0) return;
                JSONObject packet = new JSONObject(); packet.put("type", "pen"); packet.put("action", "stroke"); packet.put("points", points);
                socket.send(packet.toString());
            } catch (Exception ignored) { }
        }

        private void addPoint(JSONArray points, float x, float y) throws Exception {
            float nx = (x - drawLeft) / drawWidth, ny = (y - drawTop) / drawHeight;
            if (nx < 0 || nx > 1 || ny < 0 || ny > 1) return;
            JSONArray point = new JSONArray(); point.put(nx); point.put(ny); points.put(point);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX(), y = event.getY();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    drawing = true; sendPoint("down", x, y); return true;
                case MotionEvent.ACTION_MOVE:
                    if (drawing) sendStroke(event, x, y); return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (drawing) sendPoint("up", x, y);
                    drawing = false; return true;
                default: return true;
            }
        }

        void releaseFrames() {
            Bitmap pending = pendingFrame.getAndSet(null);
            if (pending != null && !pending.isRecycled()) pending.recycle();
            if (currentFrame != null && !currentFrame.isRecycled()) currentFrame.recycle();
            currentFrame = null;
        }
    }

    @Override public void onBackPressed() {
        if (socket != null) socket.close();
        if (pad != null) pad.releaseFrames();
        pad = null; showConnect(null);
    }

    @Override protected void onDestroy() {
        if (socket != null) socket.close();
        if (pad != null) pad.releaseFrames();
        super.onDestroy();
    }
}
