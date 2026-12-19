package io.github.stardust.myvodafone;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;

/** RTL-aware switch whose semantics are exposed as a native Switch to accessibility services. */
public final class ToggleSwitch extends View implements Checkable {
    public interface Listener { void checked(boolean state); }
    public Listener onChange;
    private final int tint, off;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.animation.ArgbEvaluator evaluator = new android.animation.ArgbEvaluator();
    private boolean checked;
    private float value;
    private ValueAnimator animation;
    public ToggleSwitch(Context context, int tint, int off, boolean state) {
        super(context);
        this.tint = tint;
        this.off = off;
        checked = state;
        value = state ? 1 : 0;
        setClickable(true);
        setFocusable(true);
    }
    @Override protected void onDraw(Canvas c) {
        float scale = getResources().getDisplayMetrics().density;
        float width = 46 * scale, height = 28 * scale;
        float x = (getWidth() - width) / 2, y = (getHeight() - height) / 2;
        p.setColor((Integer) evaluator.evaluate(value, off, tint));
        c.drawRoundRect(x, y, x + width, y + height, height / 2, height / 2, p);
        p.setColor(Color.WHITE);
        float direction = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? 1f - value : value;
        c.drawCircle(x + height / 2 + (width - height) * direction, y + height / 2, 11 * scale, p);
    }
    @Override public boolean isChecked() { return checked; }
    @Override public void setChecked(boolean state) {
        if (state == checked) return;
        checked = state;
        if (animation != null) animation.cancel();
        animation = ValueAnimator.ofFloat(value, state ? 1f : 0f);
        animation.setDuration(190);
        animation.addUpdateListener(a -> { value = (float) a.getAnimatedValue(); invalidate(); });
        animation.start();
        if (onChange != null) onChange.checked(checked);
    }
    @Override public void toggle() { setChecked(!checked); }
    @Override public boolean performClick() { toggle(); super.performClick(); return true; }
    @Override public CharSequence getAccessibilityClassName() { return android.widget.Switch.class.getName(); }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
    }
}
