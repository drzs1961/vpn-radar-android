package com.vpnradar.android;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Lightweight radar; scheduled draws only while a confirmed VPN is visible. */
final class RadarView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private ConnectionHealth.State state = ConnectionHealth.State.OFF;
    private boolean foreground;
    RadarView(Context context) { super(context); }
    void setState(ConnectionHealth.State state, boolean foreground) {
        this.state = state;
        this.foreground = foreground;
        invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float x = getWidth() / 2f, y = getHeight() / 2f;
        float r = Math.min(x, y) * .88f;
        if (r <= 0f) return;
        boolean connected = state == ConnectionHealth.State.CONNECTED;
        boolean moving = connected && foreground && isShown() && ValueAnimator.areAnimatorsEnabled();
        int rgb = connected ? 0x0032ddb5 : state == ConnectionHealth.State.LOST ? 0x00b16f72 : 0x00a9c3da;
        p.setColor(rgb | 0x33000000);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, r * .035f));
        for (int i = 1; i <= 3; i++) c.drawCircle(x,y,r*i/3f,p);
        p.setColor(rgb | 0x24000000);
        c.drawLine(x-r,y,x+r,y,p);
        c.drawLine(x,y-r,x,y+r,p);
        if (connected) {
            float a = moving ? (SystemClock.uptimeMillis() % 6000L) * .06f : -45f;
            bounds.set(x-r,y-r,x+r,y+r);
            p.setStyle(Paint.Style.FILL);
            for (int i=0;i<6;i++) {
                p.setColor(rgb | ((12 + i*7) << 24));
                c.drawArc(bounds, a-66f+i*11f, 11.4f, true, p);
            }
            p.setColor(rgb | 0xb0000000);
            p.setStrokeWidth(Math.max(1f, r*.04f));
            double radians = Math.toRadians(a);
            c.drawLine(x,y,x+(float)Math.cos(radians)*r,y+(float)Math.sin(radians)*r,p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(rgb | 0xff000000);
        c.drawCircle(x,y,Math.max(1.5f,r*.065f),p);
        if (moving) postInvalidateDelayed(50);
    }
}
