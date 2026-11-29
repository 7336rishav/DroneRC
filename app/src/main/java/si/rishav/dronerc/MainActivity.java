package si.rishav.dronerc;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Rishav Drone RC - sends ESP-Drone / Crazyflie CRTP "commander" packets over UDP.
 * Packet: [0x30][float roll][float pitch][float yaw][uint16 thrust][checksum]
 * Target: 192.168.43.42:2390 (the drone's own Wi-Fi access point).
 */
public class MainActivity extends Activity {

    // Must match the firmware
    static final String DRONE_IP = "192.168.43.42";
    static final int DRONE_PORT = 2390;
    static final float MAX_ANGLE_DEG = 25f;     // firmware MAX_ANGLE_DEG
    static final float MAX_YAW_RATE = 150f;     // firmware MAX_YAW_RATE
    static final int SEND_HZ = 50;

    private StickView sticks;
    private TextView status;
    private Button armBtn;

    private volatile boolean running = true;
    private volatile boolean sending = false;   // "ARM" switch in the app
    private volatile Network wifiNet = null;
    private volatile int packetsPerSec = 0;
    private volatile String lastError = "";

    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback netCb;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        FrameLayout root = new FrameLayout(this);
        sticks = new StickView(this);
        root.addView(sticks);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(0, 16, 0, 0);

        armBtn = new Button(this);
        armBtn.setText("ARM");
        armBtn.setOnClickListener(v -> setArmed(!sending));

        Button kill = new Button(this);
        kill.setText("KILL");
        kill.setBackgroundColor(Color.rgb(200, 30, 30));
        kill.setTextColor(Color.WHITE);
        kill.setOnClickListener(v -> setArmed(false));

        status = new TextView(this);
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(14);
        status.setPadding(30, 0, 30, 0);

        bar.addView(armBtn);
        bar.addView(status);
        bar.addView(kill);
        root.addView(bar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        setContentView(root);

        bindToWifi();
        new Thread(this::sendLoop, "udp").start();
        uiTick();
    }

    private void setArmed(boolean on) {
        sticks.killThrottle();          // always start/stop at zero throttle
        sending = on;
        armBtn.setText(on ? "DISARM" : "ARM");
        armBtn.setBackgroundColor(on ? Color.rgb(0, 140, 60) : Color.DKGRAY);
        armBtn.setTextColor(Color.WHITE);
    }

    /**
     * The drone's Wi-Fi has no internet, so Android may push our packets out over
     * mobile data instead. Requesting the Wi-Fi network and binding the socket to it fixes that.
     */
    private void bindToWifi() {
        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null || Build.VERSION.SDK_INT < 21) return;
        NetworkRequest req = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build();
        netCb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { wifiNet = n; }
            @Override public void onLost(Network n) { if (n.equals(wifiNet)) wifiNet = null; }
        };
        cm.requestNetwork(req, netCb);
    }

    private void sendLoop() {
        DatagramSocket sock = null;
        Network boundTo = null;
        byte[] pkt = new byte[16];
        ByteBuffer bb = ByteBuffer.wrap(pkt).order(ByteOrder.LITTLE_ENDIAN);
        int count = 0;
        long secStart = System.currentTimeMillis();
        long period = 1000 / SEND_HZ;

        while (running) {
            long t0 = System.currentTimeMillis();
            try {
                Network n = wifiNet;
                if (sock == null || (n != null && !n.equals(boundTo))) {
                    if (sock != null) sock.close();
                    sock = new DatagramSocket();
                    if (n != null && Build.VERSION.SDK_INT >= 23) n.bindSocket(sock);
                    boundTo = n;
                }
                if (sending) {
                    float roll  =  sticks.roll  * MAX_ANGLE_DEG;
                    float pitch = -sticks.pitch * MAX_ANGLE_DEG;  // stick forward = nose down
                    float yaw   =  sticks.yaw   * MAX_YAW_RATE;
                    int thrust  = Math.round(sticks.throttle * 60000f);

                    bb.clear();
                    bb.put((byte) 0x30);         // CRTP port 3 (commander), channel 0
                    bb.putFloat(roll);
                    bb.putFloat(pitch);
                    bb.putFloat(yaw);
                    bb.putShort((short) thrust);
                    int sum = 0;
                    for (int i = 0; i < 15; i++) sum += pkt[i] & 0xFF;
                    pkt[15] = (byte) (sum & 0xFF);

                    sock.send(new DatagramPacket(pkt, 16, InetAddress.getByName(DRONE_IP), DRONE_PORT));
                    count++;
                    lastError = "";
                }
            } catch (Exception ex) {
                lastError = ex.getClass().getSimpleName();
                if (sock != null) { sock.close(); sock = null; }
            }
            long now = System.currentTimeMillis();
            if (now - secStart >= 1000) { packetsPerSec = count; count = 0; secStart = now; }
            long wait = period - (now - t0);
            if (wait > 0) try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
        }
        if (sock != null) sock.close();
    }

    private void uiTick() {
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                if (!running) return;
                String wifi = wifiNet != null ? "Wi-Fi OK" : "Wi-Fi ?";
                String s = wifi + "  |  " + (sending ? packetsPerSec + " pkt/s" : "disarmed");
                if (!lastError.isEmpty()) s += "  |  " + lastError;
                status.setText(s);
                new Handler(Looper.getMainLooper()).postDelayed(this, 250);
            }
        }, 250);
    }

    @Override
    protected void onPause() {
        super.onPause();
        setArmed(false);                 // leaving the app = motors stop (firmware failsafe)
    }

    @Override
    protected void onDestroy() {
        running = false;
        if (cm != null && netCb != null) try { cm.unregisterNetworkCallback(netCb); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
