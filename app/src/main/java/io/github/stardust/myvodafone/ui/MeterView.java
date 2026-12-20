package io.github.stardust.myvodafone.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * A thin meter that draws how much of an allowance is left.
 *
 * <p>It paints the fraction itself instead of resizing a child view: a child resized from a layout
 * listener stays at zero width on a real device, which is exactly how the package bar came out
 * empty while the numbers beside it were right.
 */
public final class MeterView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int trackColor;
    private final int fillColor;
    private final float radius;
    private float fraction;

    public MeterView(Context context, int trackColor, int fillColor, float radiusDp) {
        super(context);
        this.trackColor = trackColor;
        this.fillColor = fillColor;
        this.radius = radiusDp;
        setWillNotDraw(false);
    }

    /** 0 leaves the track empty, 1 fills it; values outside that range are clamped. */
    public void setFraction(float fraction) {
        this.fraction = Math.max(0f, Math.min(1f, fraction));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float height = getHeight();
        float width = getWidth();
        if (width <= 0 || height <= 0) return;
        rect.set(0, 0, width, height);
        paint.setColor(trackColor);
        canvas.drawRoundRect(rect, radius, radius, paint);
        float filled = width * fraction;
        if (filled <= 0f) return;
        rect.set(0, 0, filled, height);
        paint.setColor(fillColor);
        canvas.drawRoundRect(rect, radius, radius, paint);
    }
}
