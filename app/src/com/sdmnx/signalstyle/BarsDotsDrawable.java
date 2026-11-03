package com.sdmnx.signalstyle;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

public class BarsDotsDrawable extends Drawable {

    private static final float BARS_AREA = 0.700f;
    private static final float GAP_AREA  = 0.100f;
    private static final float DOT_AREA  = 0.200f;
    private static final float BAR_W     = 0.60f;
    private static final float ROUND_BAR = 0.40f;
    private static final float ROUND_DOT = 0.30f;
    private static final int   DIM_ALPHA = 60;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int barsLevel;
    private final int dotsLevel;
    private final int intrinsicW;
    private final int intrinsicH;
    private final int baseColor;
    private android.content.res.ColorStateList tint;

    public BarsDotsDrawable(int barsLevel, int dotsLevel, int widthPx, int heightPx, int color) {
        this.barsLevel = clamp(barsLevel);
        this.dotsLevel = dotsLevel < 0 ? -1 : clamp(dotsLevel);
        this.intrinsicW = widthPx;
        this.intrinsicH = heightPx;
        this.baseColor = color;
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void setTintList(android.content.res.ColorStateList t) {
        this.tint = t;
        invalidateSelf();
    }

    @Override
    public void setTint(int color) {
        this.tint = android.content.res.ColorStateList.valueOf(color);
        invalidateSelf();
    }

    @Override
    public boolean isStateful() {
        return tint != null && tint.isStateful();
    }

    @Override
    protected boolean onStateChange(int[] state) {
        invalidateSelf();
        return true;
    }

    private int effectiveColor() {
        android.content.res.ColorStateList t = tint;
        if (t == null) return baseColor;
        int c = t.getColorForState(getState(), t.getDefaultColor());
        return android.graphics.Color.alpha(c) == 0 ? baseColor : c;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 4 ? 4 : v);
    }

    @Override
    public void draw(Canvas canvas) {
        final Rect b = getBounds();
        if (b.isEmpty()) return;

        paint.setColor(effectiveColor());

        final float H = b.height();

        canvas.save();
        canvas.translate(0f, -H * 0.02f);
        final boolean dual = dotsLevel >= 0;
        final float inset = H * 0.05f;
        final float W = Math.max(1f, b.width() - inset * 2f);
        final float left = b.left + inset;


        final float barsAreaH = (dual ? BARS_AREA : 0.86f) * H;
        final float baseY = b.top + (dual ? barsAreaH : H);
        final float dotTop = baseY + GAP_AREA * H;
        final float dotH = DOT_AREA * H;

        final float pitch = W / 4f;
        final float barW = Math.max(1f, pitch * BAR_W);
        final float halfW = Math.max(0.5f, barW / 2f);

        for (int i = 0; i < 4; i++) {
            final int lv = i + 1;
            final float cx = left + pitch * (i + 0.5f);

            paint.setAlpha(barsLevel >= lv ? 255 : DIM_ALPHA);

            final float maxBar = Math.max(2f, barsAreaH - H * 0.02f);
            final float blockH = barW * 1.30f;
            final float barH = dual
                    ? Math.max(1f, blockH + (maxBar - blockH) * ((lv - 1) / 3f))
                    : Math.max(1f, maxBar * (lv / 4f));
            float radius = Math.min(halfW, barH / 2f) * (ROUND_BAR / 0.5f);
            radius = Math.min(radius, Math.min(halfW, barH / 2f));
            rect.set(cx - halfW, baseY - barH, cx + halfW, baseY);
            canvas.drawRoundRect(rect, radius, radius, paint);

            if (!dual) continue;

            paint.setAlpha(dotsLevel >= lv ? 255 : DIM_ALPHA);

            final float dw = barW;
            final float dh = barW * 1.30f;
            final float dotBottom = dotTop + DOT_AREA * H;
            final float r = dw * 0.38f;
            rect.set(cx - dw / 2f, dotBottom - dh, cx + dw / 2f, dotBottom);
            canvas.drawRoundRect(rect, r, r, paint);
        }
        canvas.restore();
        paint.setAlpha(255);
    }

    @Override
    public void setAlpha(int alpha) { }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return intrinsicW > 0 ? intrinsicW : super.getIntrinsicWidth();
    }

    @Override
    public int getIntrinsicHeight() {
        return intrinsicH > 0 ? intrinsicH : super.getIntrinsicHeight();
    }
}
