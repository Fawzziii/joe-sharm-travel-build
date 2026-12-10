package com.joesharm.travel;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/** Small canvas animations: wave with a boat (splash) and check with confetti (booking done). */
public class Fx {

    /** Waves that scroll sideways with a boat riding them. Loops until the view is removed. */
    public static class Sea extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        float phase = 0;
        ValueAnimator va;
        boolean motion;
        public Sea(Context c, boolean motion) {
            super(c);
            this.motion = motion;
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!motion) return;
            va = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
            va.setDuration(2600);
            va.setRepeatCount(ValueAnimator.INFINITE);
            va.setInterpolator(new LinearInterpolator());
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { phase = (Float) a.getAnimatedValue(); invalidate(); }
            });
            va.start();
        }
        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (va != null) va.cancel();
        }
        float wave(float x, float w, float amp, float ph) {
            return (float) Math.sin(x / w * Math.PI * 2 + ph) * amp;
        }
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w == 0) return;
            float dn = getResources().getDisplayMetrics().density;
            int[] cols = {0x55C8A24A, 0x88E2C878, 0xFFC8A24A};
            for (int L = 0; L < 3; L++) {
                path.reset();
                float base = h * (0.62f + 0.1f * L), amp = (9 - L * 2) * dn;
                float ph = phase * (L % 2 == 0 ? 1 : -1) + L;
                path.moveTo(0, h);
                for (int x = 0; x <= w; x += 8) path.lineTo(x, base + wave(x, w * 0.8f, amp, ph));
                path.lineTo(w, h);
                path.close();
                p.setColor(cols[L]);
                c.drawPath(path, p);
                if (L == 1) drawBoat(c, w * 0.5f, base + wave(w * 0.5f, w * 0.8f, amp, ph) , dn, ph);
            }
        }
        void drawBoat(Canvas c, float x, float y, float dn, float ph) {
            float slope = (float) Math.cos(x / (getWidth() * 0.8f) * Math.PI * 2 + ph) * 6f;
            c.save();
            c.rotate(slope, x, y);
            p.setColor(Color.WHITE);
            Path hull = new Path();
            hull.moveTo(x - 34 * dn, y - 14 * dn);
            hull.lineTo(x + 34 * dn, y - 14 * dn);
            hull.lineTo(x + 24 * dn, y + 2 * dn);
            hull.lineTo(x - 24 * dn, y + 2 * dn);
            hull.close();
            c.drawPath(hull, p);
            p.setColor(0xFFC8A24A);
            c.drawRect(x - 30 * dn, y - 18 * dn, x + 30 * dn, y - 14 * dn, p);
            p.setColor(Color.WHITE);
            Path sail = new Path();
            sail.moveTo(x - 2 * dn, y - 20 * dn);
            sail.lineTo(x - 2 * dn, y - 58 * dn);
            sail.lineTo(x + 26 * dn, y - 20 * dn);
            sail.close();
            c.drawPath(sail, p);
            p.setColor(0xFFFFFFFF);
            c.drawRect(x - 4 * dn, y - 60 * dn, x - 2 * dn, y - 18 * dn, p);
            c.restore();
        }
    }

    /** A circle that draws a check mark, then confetti pieces fall out of it. */
    public static class Done extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path chk = new Path();
        float t = 0;
        final float[] vx = new float[26], vy = new float[26], rot = new float[26];
        final int[] col = new int[26];
        public Done(Context c, boolean motion) {
            super(c);
            java.util.Random r = new java.util.Random(7);
            int[] pal = {0xFFC8A24A, 0xFFC8A24A, 0xFFE2C878, 0xFFFFC857, 0xFF0A1F33};
            for (int i = 0; i < vx.length; i++) {
                vx[i] = (r.nextFloat() - 0.5f) * 2.2f; vy[i] = -0.6f - r.nextFloat() * 1.2f;
                rot[i] = r.nextFloat() * 360; col[i] = pal[i % pal.length];
            }
            if (!motion) { t = 1f; return; }
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(1500);
            va.setInterpolator(new DecelerateInterpolator(1.4f));
            va.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator a) { t = (Float) a.getAnimatedValue(); invalidate(); }
            });
            va.start();
        }
        @Override protected void onDraw(Canvas c) {
            float dn = getResources().getDisplayMetrics().density;
            float cx = getWidth() / 2f, cy = getHeight() / 2f, R = 38 * dn;
            float grow = Math.min(1f, t / 0.35f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF1E8E5A);
            c.drawCircle(cx, cy, R * grow, p);
            float k = Math.max(0f, Math.min(1f, (t - 0.3f) / 0.3f));
            if (k > 0) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(6 * dn);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(Color.WHITE);
                chk.reset();
                float x1 = cx - 16 * dn, y1 = cy + 2 * dn, x2 = cx - 4 * dn, y2 = cy + 14 * dn, x3 = cx + 18 * dn, y3 = cy - 12 * dn;
                chk.moveTo(x1, y1);
                if (k < 0.45f) { float q = k / 0.45f; chk.lineTo(x1 + (x2 - x1) * q, y1 + (y2 - y1) * q); }
                else { float q = (k - 0.45f) / 0.55f; chk.lineTo(x2, y2); chk.lineTo(x2 + (x3 - x2) * q, y2 + (y3 - y2) * q); }
                c.drawPath(chk, p);
            }
            float f = Math.max(0f, (t - 0.45f) / 0.55f);
            if (f > 0) {
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < vx.length; i++) {
                    float px = cx + vx[i] * 90 * dn * f;
                    float py = cy + (vy[i] * 70 * f + 140 * f * f) * dn;
                    p.setColor(col[i]);
                    p.setAlpha((int) (255 * (1f - f * f)));
                    c.save();
                    c.rotate(rot[i] + f * 300, px, py);
                    c.drawRect(px - 4 * dn, py - 2 * dn, px + 4 * dn, py + 2 * dn, p);
                    c.restore();
                }
            }
        }
    }
}

