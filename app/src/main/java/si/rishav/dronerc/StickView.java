package si.rishav.dronerc;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * Two on-screen sticks (Mode 2):
 *   LEFT  : up/down = throttle (stays where you leave it), left/right = yaw (springs back)
 *   RIGHT : up/down = pitch, left/right = roll (both spring back)
 * Values: throttle 0..1, others -1..1.
 */
public class StickView extends View {

    public volatile float throttle = 0, yaw = 0, roll = 0, pitch = 0;

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int leftPointer = -1, rightPointer = -1;
    private float lx, ly, rx, ry, radius;   // centres of the two pads

    public StickView(Context c) {
        super(c);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(6);
        ring.setColor(Color.rgb(90, 90, 90));
        knob.setColor(Color.rgb(0, 170, 255));
        text.setColor(Color.LTGRAY);
        text.setTextSize(36);
        text.setTextAlign(Paint.Align.CENTER);
        setBackgroundColor(Color.rgb(17, 17, 17));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        radius = Math.min(w / 4.6f, h / 2.6f);
        lx = w * 0.22f; rx = w * 0.78f;
        ly = ry = h * 0.60f;
    }

    public void killThrottle() { throttle = 0; invalidate(); }

    @Override
    protected void onDraw(Canvas c) {
        c.drawCircle(lx, ly, radius, ring);
        c.drawCircle(rx, ry, radius, ring);
        float k = radius * 0.28f;
        c.drawCircle(lx + yaw * radius, ly - (throttle * 2 - 1) * radius, k, knob);
        c.drawCircle(rx + roll * radius, ry - pitch * radius, k, knob);
        c.drawText("THR " + Math.round(throttle * 100) + "%  YAW", lx, ly + radius + 50, text);
        c.drawText("PITCH / ROLL", rx, ry + radius + 50, text);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int id = e.getPointerId(idx);
                if (e.getX(idx) < getWidth() / 2f) leftPointer = id; else rightPointer = id;
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                int id = e.getPointerId(idx);
                if (action == MotionEvent.ACTION_CANCEL || id == leftPointer) { leftPointer = -1; yaw = 0; }
                if (action == MotionEvent.ACTION_CANCEL || id == rightPointer) { rightPointer = -1; roll = 0; pitch = 0; }
                invalidate();
                return true;
            }
        }

        for (int i = 0; i < e.getPointerCount(); i++) {
            int id = e.getPointerId(i);
            float x = e.getX(i), y = e.getY(i);
            if (id == leftPointer) {
                yaw = clamp((x - lx) / radius, -1, 1);
                throttle = clamp(((ly - y) / radius + 1) / 2f, 0, 1);
            } else if (id == rightPointer) {
                roll = clamp((x - rx) / radius, -1, 1);
                pitch = clamp((ry - y) / radius, -1, 1);
            }
        }
        invalidate();
        return true;
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }
}
