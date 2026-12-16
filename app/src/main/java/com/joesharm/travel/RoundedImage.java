package com.joesharm.travel;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Draws a photo cropped to fill the view, with rounded corners.
 * Drawn with a clip path so it looks the same on every Android version,
 * instead of relying on outline clipping.
 */
public class RoundedImage extends View {

    private Bitmap bmp;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();
    private float radiusPx = 0;
    private boolean topOnly = false;
    private boolean topAlign = false;

    public RoundedImage(Context c) { super(c); }

    /** A5-01: crop from the top, so the artwork's own title is never cut in half. */
    public void setTopAlign(boolean on) { topAlign = on; invalidate(); }

    public void setImage(int res, float radiusPx, boolean topOnly) {
        this.radiusPx = radiusPx;
        this.topOnly = topOnly;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        bmp = BitmapFactory.decodeResource(getResources(), res, o);
        invalidate();
    }

    public void setSource(String source,float radius,boolean topOnly){
        if(!source.startsWith("b64:")){setImage(Store.Trip.res(source),radius,topOnly);return;}
        this.radiusPx=radius;this.topOnly=topOnly;
        try{byte[] raw=android.util.Base64.decode(source.substring(4),android.util.Base64.DEFAULT);bmp=BitmapFactory.decodeByteArray(raw,0,raw.length);}catch(Exception e){bmp=null;}
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (bmp == null || getWidth() == 0 || getHeight() == 0) return;
        int w = getWidth(), h = getHeight();
        float scale = Math.max((float) w / bmp.getWidth(), (float) h / bmp.getHeight());
        float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
        float dx = (w - dw) / 2f, dy = topAlign ? 0f : (h - dh) / 2f;

        rect.set(0, 0, w, h);
        path.reset();
        path.addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW);
        if (topOnly && radiusPx > 0) {
            // square off the bottom corners: the card body covers them
            path.addRect(0, h - radiusPx, w, h, Path.Direction.CW);
        }
        canvas.save();
        canvas.clipPath(path);
        dst.set(dx, dy, dx + dw, dy + dh);
        canvas.drawBitmap(bmp, null, dst, paint);
        canvas.restore();
    }
}

