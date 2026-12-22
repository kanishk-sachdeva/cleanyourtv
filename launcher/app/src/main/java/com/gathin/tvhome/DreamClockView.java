package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

/**
 * Analog clock face for the dashboard screensaver. Ticks on the second so the
 * second hand sweeps and the screen never sits completely static.
 */
public final class DreamClockView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Calendar cal = Calendar.getInstance();
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            invalidate();
            handler.postDelayed(this, 1000L);
        }
    };
    private boolean running;
    private float density = 2f;

    public DreamClockView(Context context) {
        super(context);
        init();
    }

    public DreamClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DreamClockView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
    }

    public void start() {
        if (running) return;
        running = true;
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    public void stop() {
        running = false;
        handler.removeCallbacks(tick);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) * 0.42f;

        // outer rings
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.5f * density);
        paint.setColor(0x33FFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStrokeWidth(1f * density);
        paint.setColor(0x14FFFFFF);
        canvas.drawCircle(cx, cy, r * 0.82f, paint);

        // 60 minute ticks, thicker at the hours
        for (int i = 0; i < 60; i++) {
            double angle = Math.toRadians(i * 6 - 90);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            boolean major = i % 5 == 0;
            float inner = r - (major ? 13f : 6f) * density;
            float outer = r - 2f * density;
            paint.setStrokeWidth((major ? 2.4f : 1f) * density);
            paint.setColor(major ? 0xCCFFFFFF : 0x40FFFFFF);
            canvas.drawLine(cx + cos * inner, cy + sin * inner,
                    cx + cos * outer, cy + sin * outer, paint);
        }

        long now = System.currentTimeMillis();
        cal.setTimeInMillis(now);
        float sec = cal.get(Calendar.SECOND) + cal.get(Calendar.MILLISECOND) / 1000f;
        float min = cal.get(Calendar.MINUTE) + sec / 60f;
        float hour = (cal.get(Calendar.HOUR_OF_DAY) % 12) + min / 60f;

        // hands
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        // hour
        paint.setColor(0xFFF2F6FF);
        paint.setStrokeWidth(7f * density);
        drawHand(canvas, cx, cy, hour * 30f - 90, r * 0.50f);
        // minute
        paint.setStrokeWidth(4.5f * density);
        drawHand(canvas, cx, cy, min * 6f - 90, r * 0.72f);
        // second
        paint.setColor(0xFFFF4D6A);
        paint.setStrokeWidth(1.8f * density);
        drawHand(canvas, cx, cy, sec * 6f - 90, r * 0.82f);
        // counterweight
        double secAngle = Math.toRadians(sec * 6f - 90);
        float tail = r * 0.16f;
        canvas.drawLine(cx, cy, cx - (float) Math.cos(secAngle) * tail,
                cy - (float) Math.sin(secAngle) * tail, paint);

        // hub
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF4D6A);
        canvas.drawCircle(cx, cy, 5f * density, paint);
        paint.setColor(0xFF0B1016);
        canvas.drawCircle(cx, cy, 2.2f * density, paint);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, 1f * density, paint);
    }

    private void drawHand(Canvas canvas, float cx, float cy, float degrees, float length) {
        double a = Math.toRadians(degrees);
        float x = cx + (float) Math.cos(a) * length;
        float y = cy + (float) Math.sin(a) * length;
        canvas.drawLine(cx, cy, x, y, paint);
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
