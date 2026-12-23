package ir.aminmdp.mygame.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Draws the line tension bar with danger zones and the fish distance progress. */
public class TensionView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float tension = 0f;   // 0..112
    private float progress = 0f;  // 0..1 (1 = fish at the dock)
    private boolean active = false;

    public TensionView(Context c) {
        super(c);
    }

    public void setValues(float tension, float progress, boolean active) {
        boolean changed = Math.abs(this.tension - tension) > 0.4f
                || Math.abs(this.progress - progress) > 0.004f
                || this.active != active;
        if (!changed) return;
        this.tension = tension;
        this.progress = progress;
        this.active = active;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float barH = h * 0.52f;
        float top = 0f;
        float rad = barH * 0.5f;
        float pad = 4f * getResources().getDisplayMetrics().density;

        // background
        rect.set(0, top, w, top + barH);
        paint.setColor(0x55000000);
        canvas.drawRoundRect(rect, rad, rad, paint);

        float zoneH = barH * 0.55f;
        float zy = top + (barH - zoneH) * 0.5f;
        // safe zone 0..70
        drawZone(canvas, 0f, 0.70f, zy, zoneH, 0xFF2F9E63, pad);
        // caution 70..90
        drawZone(canvas, 0.70f, 0.90f, zy, zoneH, 0xFFC9962B, pad);
        // danger 90..100
        drawZone(canvas, 0.90f, 1.0f, zy, zoneH, 0xFFC03A3A, pad);

        float t = Math.max(0f, Math.min(1f, tension / 100f));
        if (active) {
            float fillW = Math.max(barH * 0.6f, (w - pad * 2) * t);
            rect.set(pad, zy, pad + fillW, zy + zoneH);
            int color = tension >= 90f ? 0xFFFF5C5C : (tension >= 70f ? 0xFFFFD23F : 0xFF5BE39B);
            paint.setColor(color);
            canvas.drawRoundRect(rect, zoneH * 0.5f, zoneH * 0.5f, paint);

            // marker
            float mx = pad + (w - pad * 2) * t;
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(mx, top + barH * 0.5f, barH * 0.28f, paint);
        }

        // fish distance progress (thin bar below)
        float py = top + barH + h * 0.12f;
        float ph = h * 0.26f;
        rect.set(0, py, w, py + ph);
        paint.setColor(0x55000000);
        canvas.drawRoundRect(rect, ph * 0.5f, ph * 0.5f, paint);
        if (active) {
            float pw = Math.max(ph, (w - pad * 2) * Math.max(0f, Math.min(1f, progress)));
            rect.set(pad, py, pad + pw, py + ph);
            paint.setColor(0xFF49A8F0);
            canvas.drawRoundRect(rect, ph * 0.5f, ph * 0.5f, paint);
        }
    }

    private void drawZone(Canvas canvas, float from, float to, float y, float zoneH, int color, float pad) {
        float w = getWidth();
        rect.set(pad + (w - pad * 2) * from, y, pad + (w - pad * 2) * to, y + zoneH);
        paint.setColor(color);
        canvas.drawRoundRect(rect, zoneH * 0.3f, zoneH * 0.3f, paint);
    }
}
