package com.joesharm.travel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.List;

/** Swipeable photo gallery. Photos crossfade, with dots below. No library needed. */
public class Gallery extends FrameLayout {
    private final RoundedImage a, b;
    private final Dots dots;
    private final List<String> names;
    private int cur = 0;
    private boolean front = true;
    private final GestureDetector gd;
    private final float radius;
    private final boolean motion;

    public Gallery(Context c, List<String> names, float radiusPx, boolean motion) {
        super(c);
        this.names = names;
        this.radius = radiusPx;
        this.motion = motion;
        a = new RoundedImage(c);
        b = new RoundedImage(c);
        a.setSource(names.get(0), radiusPx, false);
        addView(b, new LayoutParams(-1, -1));
        addView(a, new LayoutParams(-1, -1));
        dots = new Dots(c, names.size());
        LayoutParams dp = new LayoutParams(-1, (int) (22 * c.getResources().getDisplayMetrics().density),
                android.view.Gravity.BOTTOM);
        addView(dots, dp);
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (Math.abs(vx) < 300) return false;
                go(vx < 0 ? 1 : -1);
                return true;
            }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                go(e.getX() > getWidth() / 2f ? 1 : -1);
                return true;
            }
        });
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) { return false; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(
                Math.abs(e.getX() - getWidth() / 2f) > 0 && e.getActionMasked() == MotionEvent.ACTION_MOVE);
        return gd.onTouchEvent(e) || true;
    }

    public void go(int dir) {
        if (names.size() < 2) return;
        int n = (cur + dir + names.size()) % names.size();
        RoundedImage top = front ? a : b, under = front ? b : a;
        under.setSource(names.get(n), radius, false);
        under.setAlpha(1f);
        under.setTranslationX(0);
        cur = n;
        dots.set(cur);
        if (!motion) { top.setAlpha(0f); bringChildToFront(under); bringChildToFront(dots); front = !front; return; }
        bringChildToFront(top);
        bringChildToFront(dots);
        final RoundedImage fin = under, old = top;
        old.animate().alpha(0f).translationX(-dir * 40f).setDuration(320).withEndAction(new Runnable() {
            public void run() {
                bringChildToFront(fin);
                bringChildToFront(dots);
                old.setTranslationX(0);
            }
        }).start();
        front = !front;
    }

    static class Dots extends View {
        int n, cur = 0;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Dots(Context c, int n) { super(c); this.n = n; }
        void set(int i) { cur = i; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (n < 2) return;
            float dn = getResources().getDisplayMetrics().density;
            float gap = 14 * dn, x0 = getWidth() / 2f - (n - 1) * gap / 2f, y = getHeight() / 2f;
            for (int i = 0; i < n; i++) {
                // A9-09: a soft dark edge so white dots still read on a pale photo.
                p.setColor(0x66000000);
                if (i == cur) c.drawRoundRect(x0 + i * gap - 8 * dn, y - 5 * dn, x0 + i * gap + 8 * dn, y + 5 * dn, 5 * dn, 5 * dn, p);
                else c.drawCircle(x0 + i * gap, y, 4.7f * dn, p);
                p.setColor(Color.WHITE);
                if (i == cur) c.drawRoundRect(x0 + i * gap - 7 * dn, y - 4 * dn, x0 + i * gap + 7 * dn, y + 4 * dn, 4 * dn, 4 * dn, p);
                else c.drawCircle(x0 + i * gap, y, 3.2f * dn, p);
            }
        }
    }
}

