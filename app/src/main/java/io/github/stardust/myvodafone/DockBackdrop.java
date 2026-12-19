package io.github.stardust.myvodafone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

/** Caches a hardware-blurred copy of the thin content slice behind the dock. */
public final class DockBackdrop extends View {
    private final View content;
    private final int base, tint;
    private final int[] dockPosition = new int[2], contentPosition = new int[2], sectionPosition = new int[2];
    private final Object renderNode;
    private View pageContent;
    private boolean moving, dirty = true;
    private long lastRecord;
    private final Runnable settle = this::contentChanged;
    private final OnLayoutChangeListener layoutWatcher = (view, l, t, r, b, ol, ot, or, ob) -> contentChanged();

    DockBackdrop(Context context, View content, int base, int tint) {
        super(context);
        this.content = content;
        this.base = base;
        this.tint = tint;
        renderNode = Build.VERSION.SDK_INT >= 31 ? createNode() : null;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setPageContent(View target) {
        if (pageContent != null) pageContent.removeOnLayoutChangeListener(layoutWatcher);
        pageContent = target;
        pageContent.addOnLayoutChangeListener(layoutWatcher);
        dirty = true;
        invalidate();
    }

    void setPageMoving(boolean state) {
        if (moving == state) return;
        moving = state;
        contentChanged();
    }

    /** The page is scrolling: refresh the blurred slice once the scroll comes to rest. */
    void contentScrolled() {
        removeCallbacks(settle);
        postDelayed(settle, 120);
    }

    void contentChanged() {
        dirty = true;
        // A tab slide does not need a second draw of every card on each animation frame.
        if (!moving && pageContent != null) {
            long wait = Math.max(0, 33 - (SystemClock.uptimeMillis() - lastRecord));
            if (wait == 0) invalidate();
            else postInvalidateDelayed(wait);
        } else invalidate();
    }

    @android.annotation.TargetApi(31)
    private RenderNode createNode() {
        RenderNode node = new RenderNode("Dock blur");
        float radius = 14f * getResources().getDisplayMetrics().density;
        node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        return node;
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        dirty = true;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated() && getWidth() > 0 && getHeight() > 0
                && !moving && pageContent != null && pageContent.isLaidOut()) {
            getLocationOnScreen(dockPosition);
            pageContent.getLocationOnScreen(sectionPosition);
            // On screens that end above the dock, a flat tint is the exact result, with no GPU filter work.
            if (sectionPosition[1] + pageContent.getHeight() > dockPosition[1]) drawBlur(canvas);
        }
        canvas.drawColor(tint);
    }

    @android.annotation.TargetApi(31)
    private void drawBlur(Canvas canvas) {
        final RenderNode node = (RenderNode) renderNode;
        if (dirty || !node.hasDisplayList()) {
            content.getLocationOnScreen(contentPosition);
            node.setPosition(0, 0, getWidth(), getHeight());
            Canvas source = node.beginRecording();
            try {
                source.drawColor(base);
                source.translate(contentPosition[0] - dockPosition[0], contentPosition[1] - dockPosition[1]);
                content.draw(source);
            } finally {
                node.endRecording();
            }
            lastRecord = SystemClock.uptimeMillis();
            dirty = false;
        }
        canvas.drawRenderNode(node);
    }
}
