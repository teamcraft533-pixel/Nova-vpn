package com.nova.vpn;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

public class PowerButton extends View {

    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wave = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private int mode = 0;
    private int accent = 0xFF2ECC71;
    private float t = 0;
    private float press = 1f;
    private ValueAnimator anim;

    public PowerButton(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(6 * d);
        ring.setStrokeCap(Paint.Cap.ROUND);
        wave.setStyle(Paint.Style.STROKE);
        wave.setStrokeWidth(2 * d);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeWidth(7 * d);
        icon.setStrokeCap(Paint.Cap.ROUND);
    }

    void setMode(int m, int color) {
        mode = m;
        accent = color;
        invalidate();
    }

    void bounce() {
        ValueAnimator a = ValueAnimator.ofFloat(0.9f, 1f);
        a.setDuration(250);
        a.addUpdateListener(v -> {
            press = (float) v.getAnimatedValue();
            invalidate();
        });
        a.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2400);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(v -> {
            t = (float) v.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.cancel();
    }

    private int alpha(int color, float a) {
        return Color.argb(Math.max(0, Math.min(255, (int) (a * 255))), Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f * 0.6f * press;
        int col = mode == 0 ? 0xFF3A4560 : accent;

        if (mode == 2) {
            for (int i = 0; i < 3; i++) {
                float p = (t + i / 3f) % 1f;
                wave.setColor(alpha(accent, (1f - p) * 0.5f));
                c.drawCircle(cx, cy, r + p * r * 0.62f, wave);
            }
        }

        float glow = mode == 0 ? 0.08f : 0.35f;
        fill.setShader(new RadialGradient(cx, cy, r * 1.5f, alpha(col, glow), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 1.5f, fill);

        fill.setShader(new RadialGradient(cx, cy - r * 0.4f, r * 1.4f, 0xFF232D47, 0xFF121828, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, fill);

        box.set(cx - r, cy - r, cx + r, cy + r);
        if (mode == 1) {
            ring.setColor(0xFF2A3350);
            c.drawCircle(cx, cy, r, ring);
            ring.setColor(accent);
            c.drawArc(box, t * 720f, 100f, false, ring);
        } else {
            ring.setColor(col);
            c.drawCircle(cx, cy, r, ring);
        }

        float ir = r * 0.36f;
        icon.setColor(mode == 0 ? 0xFF8A94A8 : (mode == 2 ? accent : Color.WHITE));
        box.set(cx - ir, cy - ir + r * 0.04f, cx + ir, cy + ir + r * 0.04f);
        c.drawArc(box, -55, 290, false, icon);
        c.drawLine(cx, cy - ir * 1.25f, cx, cy - ir * 0.15f, icon);
    }
}
