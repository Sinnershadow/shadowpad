package com.shadowpad.android;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONObject;
import java.net.URI;

public class MainActivity extends Activity {
    EditText hostInput, pinInput; TextView status; FrameLayout root; PadView pad; WebSocketClient socket;
    @Override public void onCreate(Bundle b) { super.onCreate(b); getWindow().getDecorView().setSystemUiVisibility(5894|1024|512|4096); showConnect(); }
    void showConnect() {
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(1); panel.setPadding(28,24,28,24); panel.setBackgroundColor(Color.rgb(16,24,39));
        TextView title=new TextView(this); title.setText("SHADOWPAD"); title.setTextColor(Color.WHITE); title.setTextSize(26); title.setTypeface(null,1); panel.addView(title);
        TextView sub=new TextView(this); sub.setText("Connect to ShadowPad Desktop on the same Wi-Fi"); sub.setTextColor(0xffa9b8cc); sub.setPadding(0,4,0,20); panel.addView(sub);
        hostInput=new EditText(this); hostInput.setSingleLine(); hostInput.setHint("Windows IPv4 address (e.g. 192.168.1.20)"); hostInput.setTextColor(Color.WHITE); hostInput.setHintTextColor(0xff8494aa); panel.addView(hostInput);
        pinInput=new EditText(this); pinInput.setSingleLine(); pinInput.setInputType(2); pinInput.setHint("6-digit pairing PIN"); pinInput.setTextColor(Color.WHITE); pinInput.setHintTextColor(0xff8494aa); panel.addView(pinInput);
        Button connect=new Button(this); connect.setText("CONNECT"); panel.addView(connect); status=new TextView(this); status.setTextColor(0xff7dd3fc); status.setPadding(0,14,0,0); panel.addView(status);
        connect.setOnClickListener(v->connect()); setContentView(panel);
    }
    void connect() {
        String host=hostInput.getText().toString().trim(), pin=pinInput.getText().toString().trim();
        if(host.isEmpty()||pin.length()!=6){status.setText("Enter the PC address and 6-digit PIN.");return;}
        status.setText("Connecting…");
        try {
            socket=new WebSocketClient(new URI("ws://"+host+":8765")) {
                @Override public void onOpen(ServerHandshake h) { try { JSONObject a=new JSONObject(); a.put("type","auth"); a.put("pin",pin); send(a.toString()); } catch(Exception e){} }
                @Override public void onMessage(String message) {
                    try { JSONObject o=new JSONObject(message); if(o.optString("type").equals("frame")){ byte[] bytes=android.util.Base64.decode(o.getString("jpg"),android.util.Base64.DEFAULT); Bitmap bm=BitmapFactory.decodeByteArray(bytes,0,bytes.length); runOnUiThread(()->{ if(pad==null) showPad(); if(pad!=null) pad.setFrame(bm); }); } else if(o.optBoolean("ok")) runOnUiThread(()->{ if(status!=null) status.setText("Connected"); }); }
                    catch(Exception ignored){}
                }
                @Override public void onClose(int c,String r,boolean remote){runOnUiThread(()->showConnectWithMessage("Disconnected: "+r));}
                @Override public void onError(Exception e){runOnUiThread(()->showConnectWithMessage("Connection error. Check IP, PIN and firewall."));}
            };
            socket.connect();
        } catch(Exception e){status.setText("Invalid address.");}
    }
    void showConnectWithMessage(String s){ pad=null; showConnect(); status.setText(s); }
    void showPad(){
        root=new FrameLayout(this); root.setBackgroundColor(Color.BLACK); pad=new PadView(this); root.addView(pad,new FrameLayout.LayoutParams(-1,-1)); setContentView(root);
    }
    class PadView extends View {
        Bitmap frame; Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG); boolean down=false; float drawLeft,drawTop,drawWidth,drawHeight;
        PadView(Context c){super(c);setLayerType(View.LAYER_TYPE_HARDWARE,null);}
        void setFrame(Bitmap b){ if(frame!=null && frame!=b) frame.recycle(); frame=b; invalidate(); }
        @Override protected void onDraw(Canvas c){super.onDraw(c); c.drawColor(Color.BLACK); if(frame!=null){float scale=Math.min((float)getWidth()/frame.getWidth(),(float)getHeight()/frame.getHeight());drawWidth=frame.getWidth()*scale;drawHeight=frame.getHeight()*scale;drawLeft=(getWidth()-drawWidth)/2f;drawTop=(getHeight()-drawHeight)/2f;c.drawBitmap(frame,null,new RectF(drawLeft,drawTop,drawLeft+drawWidth,drawTop+drawHeight),paint);} }
        void sendPen(String action,float x,float y){ if(socket==null||!socket.isOpen()||drawWidth<=0||drawHeight<=0)return; float nx=(x-drawLeft)/drawWidth, ny=(y-drawTop)/drawHeight; if(nx<0||nx>1||ny<0||ny>1)return; try{ JSONObject o=new JSONObject();o.put("type","pen");o.put("action",action);o.put("x",nx);o.put("y",ny);socket.send(o.toString());}catch(Exception ignored){} }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){float x=e.getX(),y=e.getY(); switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:down=true;sendPen("down",x,y);return true;case MotionEvent.ACTION_MOVE: if(down){for(int i=0;i<e.getHistorySize();i++)sendPen("move",e.getHistoricalX(i),e.getHistoricalY(i));sendPen("move",x,y);}return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:if(down)sendPen("up",x,y);down=false;return true;}return true;}
    }
    @Override public void onBackPressed(){ if(socket!=null)socket.close(); pad=null; showConnect(); }
    @Override protected void onDestroy(){if(socket!=null)socket.close();super.onDestroy();}
}
