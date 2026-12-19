package io.github.stardust.myvodafone;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Small line icons drawn with a consistent 24-point grid and rounded caps. */
public final class LineIcon extends View {
    private final String glyph;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    public LineIcon(Context context, String glyph, int color) {
        super(context);
        this.glyph = glyph;
        p.setColor(color);
        p.setStrokeWidth(1.85f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        if (s <= 0) return;
        c.save();
        c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        c.scale(s, s);
        switch (glyph) {
            case "home": poly(c, 3,10,12,3,21,10,21,21,3,21,3,10); poly(c, 9,21,9,14,15,14,15,21); break;
            case "mobile": c.drawRoundRect(6,2,18,22,3.5f,3.5f,p); poly(c, 9,6,15,6); dot(c,9,18,0.9f); dot(c,15,18,0.9f); break;
            case "bars": poly(c, 4,18,4,12); poly(c, 9,18,9,5); poly(c, 14,18,14,10); poly(c, 19,18,19,8); break;
            case "menu": poly(c, 4,7,20,7); poly(c, 4,12,20,12); poly(c, 4,17,20,17); break;
            case "dots": dot(c, 12,5,1.4f); dot(c,12,12,1.4f); dot(c,12,19,1.4f); break;
            case "left": poly(c, 14,6,8,12,14,18); break;
            case "right": poly(c, 9,6,15,12,9,18); break;
            case "user": c.drawCircle(12,7.5f,3.8f,p); c.drawArc(4,13,20,28,180,180,false,p); break;
            case "lock": c.drawRoundRect(4,10,20,21,3,3,p); c.drawArc(8,3,16,14,180,180,false,p); poly(c,8,8.5f,8,10); poly(c,16,8.5f,16,10); break;
            case "wallet": c.drawRoundRect(3,6,21,19,3,3,p); poly(c, 4,9,20,9); c.drawCircle(16.5f,14,1.4f,p); break;
            case "card": c.drawRoundRect(3,6,21,19,3,3,p); poly(c,3,10,21,10); poly(c,6,15,10,15); break;
            case "receipt": poly(c,6,3,18,3,18,21,15,19,12,21,9,19,6,21,6,3); poly(c, 9,8,15,8); poly(c,9,12,15,12); break;
            case "star": poly(c,12,3,15,9,21,10,16,14,17,20,12,17,7,20,8,14,3,10,9,9,12,3); break;
            case "swap": poly(c,4,8,19,8,15,4); poly(c,20,16,5,16,9,20); poly(c,19,8,15,12); poly(c,5,16,9,12); break;
            case "mail": c.drawRoundRect(3,6,21,19,3,3,p); poly(c,4,8,12,14,20,8); break;
            case "info": c.drawCircle(12,12,9,p); dot(c,12,8,0.9f); poly(c,12,11,12,16); break;
            case "shield": curve(c, path -> { path.moveTo(12,3); path.lineTo(20,6); path.lineTo(20,12); path.quadTo(19,18,12,21); path.quadTo(5,18,4,12); path.lineTo(4,6); path.close(); }); poly(c,8,12,11,15,16,9); break;
            case "eye": curve(c, path -> { path.moveTo(2,12); path.quadTo(12,-1,22,12); path.quadTo(12,25,2,12); path.close(); }); c.drawCircle(12,12,3,p); break;
            case "group": c.drawCircle(9,7,3.5f,p); c.drawArc(2,12,16,25,180,180,false,p); c.drawArc(11,3.5f,19,11,280,170,false,p); curve(c,path->{ path.moveTo(17,13); path.quadTo(22,14,22,19); }); break;
            case "refresh": c.drawArc(4,4,20,20,50,280,false,p); poly(c,17,1,21,5,16,8); break;
            case "external": poly(c,13,4,20,4,20,11); poly(c,20,4,11,13); poly(c,17,13,17,20,4,20,4,7,10,7); break;
            case "store": poly(c,4,4,20,4,22,10,20,13,16,12,12,13,8,12,4,13,2,10,4,4); poly(c,4,13,4,21,20,21,20,13); poly(c,9,21,9,15,15,15,15,21); break;
            case "phone": curve(c,path->{ path.moveTo(5,4); path.lineTo(9,8); path.lineTo(7,11); path.quadTo(9,15,13,17); path.lineTo(16,14); path.lineTo(21,17); path.lineTo(20,20); path.quadTo(17,23,11,19); path.quadTo(5,16,3,9); path.quadTo(2,6,5,4); path.close(); }); break;
            default: c.drawCircle(12,12,8,p); break;
        }
        c.restore();
    }
    private interface PathOp { void run(Path p); }
    private void curve(Canvas c, PathOp op) { path.reset(); op.run(path); c.drawPath(path,p); }
    private void poly(Canvas c, float... xy) {
        path.reset(); path.moveTo(xy[0],xy[1]);
        for (int i=2; i<xy.length; i+=2) path.lineTo(xy[i],xy[i+1]);
        c.drawPath(path,p);
    }
    private void dot(Canvas c, float x, float y, float radius) {
        p.setStyle(Paint.Style.FILL); c.drawCircle(x,y,radius,p); p.setStyle(Paint.Style.STROKE);
    }
}
