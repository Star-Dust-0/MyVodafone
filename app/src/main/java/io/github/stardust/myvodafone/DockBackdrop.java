package io.github.stardust.myvodafone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

/** Draw only the small slice behind the dock before applying a hardware blur and tint. */
final class DockBackdrop extends View {
    private final View content;
    private final int base, tint;
    private final int[] dockPosition = new int[2], contentPosition = new int[2];
    private final Object renderNode;
    DockBackdrop(Context context, View content, int base, int tint) {
        super(context);
        this.content = content;
        this.base = base;
        this.tint = tint;
        renderNode = Build.VERSION.SDK_INT >= 31 ? createNode() : null;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @android.annotation.TargetApi(31)
    private RenderNode createNode() {
        RenderNode node = new RenderNode("Dock blur");
        float radius = 14f * getResources().getDisplayMetrics().density;
        node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP));
        return node;
    }
    @Override protected void onDraw(Canvas canvas) {
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated() && getWidth() > 0 && getHeight() > 0 && content.isLaidOut()) {
            drawBlur(canvas);
        }
        canvas.drawColor(tint);
    }
    @android.annotation.TargetApi(31)
    private void drawBlur(Canvas canvas) {
        getLocationOnScreen(dockPosition);
        content.getLocationOnScreen(contentPosition);
        RenderNode node = (RenderNode) renderNode;
        node.setPosition(0, 0, getWidth(), getHeight());
        Canvas source = node.beginRecording();
        try {
            source.drawColor(base);
            source.translate(contentPosition[0] - dockPosition[0], contentPosition[1] - dockPosition[1]);
            content.draw(source);
        } finally {
            node.endRecording();
        }
        canvas.drawRenderNode(node);
    }
}
