package ir.aminmdp.mygame.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Small on-screen joystick that reports a normalized direction vector. */
public final class JoystickView extends View {

    public interface Listener {
        void onMove(float x, float z); // x right, z down, each -1..1
    }

    private final Paint outer = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Listener listener;
    private float cx, cy, radius;
    private float knobX, knobY;
    private boolean active = false;

    public JoystickView(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        outer.setStyle(Paint.Style.STROKE);
        outer.setStrokeWidth(4f * c.getResources().getDisplayMetrics().density);
        outer.setColor(0x66FFFFFF);
        knob.setStyle(Paint.Style.FILL);
        knob.setColor(0xAAFFFFFF);
    }

    /** Moves the knob back to the center without sending input. */
    public void reset() {
        active = false;
        knobX = cx;
        knobY = cy;
        if (listener != null) listener.onMove(0f, 0f);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.min(w, h) / 2f - outer.getStrokeWidth();
        knobX = cx;
        knobY = cy;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawCircle(cx, cy, radius, outer);
        canvas.drawCircle(knobX, knobY, radius * 0.38f, knob);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                active = true;
                float dx = e.getX() - cx;
                float dy = e.getY() - cy;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > radius) {
                    float k = radius / dist;
                    dx *= k;
                    dy *= k;
                }
                knobX = cx + dx;
                knobY = cy + dy;
                float nx = dist > 0f ? dx / radius : 0f;
                float ny = dist > 0f ? dy / radius : 0f;
                if (dist > radius) {
                    float k = radius / dist;
                    nx *= k;
                    ny *= k;
                }
                if (listener != null) listener.onMove(nx, ny);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                active = false;
                knobX = cx;
                knobY = cy;
                if (listener != null) listener.onMove(0f, 0f);
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
