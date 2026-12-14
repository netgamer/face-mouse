package com.netgamer.facemouse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * 다른 앱 위에 뜨는 마우스 커서 (v4 상용 포인터).
 *
 * 화면 전체를 덮는 투명 View 이고, 그 안에 커서와 클릭 파문만 그린다.
 * 터치는 받지 않으므로(윈도우 플래그 NOT_TOUCHABLE) 아래 앱 조작을 방해하지 않는다.
 *
 * 흰 링 + 청록 안쪽 링의 이중 링에 부드러운 그림자와 조준 눈금을 더해
 * 밝은 화면(흰 배경 앱)과 어두운 화면(유튜브 다크) 양쪽에서 또렷하게 보인다.
 */
public class CursorOverlayView extends View {

    private static final long RIPPLE_DURATION_MS = 420L;

    private static final int ACCENT = Color.rgb(0x12, 0xB8, 0x86);

    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint discPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private float nx = 0.5f;
    private float ny = 0.5f;
    private boolean hasRipple;
    private long rippleStartMs;
    private float rippleNx;
    private float rippleNy;

    public CursorOverlayView(Context context) {
        this(context, null);
    }

    public CursorOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        haloPaint.setColor(Color.argb(30, 6, 12, 18));
        haloPaint.setStyle(Paint.Style.FILL);

        ringPaint.setColor(Color.WHITE);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(1.7f));

        innerRingPaint.setColor(ACCENT);
        innerRingPaint.setStyle(Paint.Style.STROKE);
        innerRingPaint.setStrokeWidth(dp(1.9f));

        discPaint.setColor(Color.WHITE);
        discPaint.setStyle(Paint.Style.FILL);

        dotPaint.setColor(ACCENT);
        dotPaint.setStyle(Paint.Style.FILL);

        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1.1f));

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);

        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(dp(2.2f));
        ripplePaint.setColor(ACCENT);
        setClickable(false);
        setFocusable(false);
    }

    private float dp(float v) {
        return v * density;
    }

    /** 커서 위치(0~1). */
    public void setCursor(float x, float y) {
        float cx = Math.max(0f, Math.min(1f, x));
        float cy = Math.max(0f, Math.min(1f, y));
        if (Math.abs(cx - nx) > 0.0004f || Math.abs(cy - ny) > 0.0004f) {
            nx = cx;
            ny = cy;
            invalidate();
        }
    }

    /** 클릭이 실행된 자리에 파문을 띄운다. */
    public void playRipple(float x, float y) {
        rippleNx = Math.max(0f, Math.min(1f, x));
        rippleNy = Math.max(0f, Math.min(1f, y));
        hasRipple = true;
        rippleStartMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float cx = nx * getWidth();
        float cy = ny * getHeight();
        float radius = dp(12f);

        // 부드러운 그림자 + 흰 원판(어두운/밝은 화면 모두에서 또렷하게)
        haloPaint.setColor(Color.argb(20, 6, 12, 18));
        canvas.drawCircle(cx, cy + dp(1.5f), radius + dp(2.2f), haloPaint);
        canvas.drawCircle(cx, cy, radius, discPaint);
        edgePaint.setColor(Color.argb(40, 10, 18, 24));
        canvas.drawCircle(cx, cy, radius, edgePaint);

        // 이중 링: 흰 원판 안쪽 청록 링 + 중심 점
        canvas.drawCircle(cx, cy, radius - dp(4.2f), innerRingPaint);
        canvas.drawCircle(cx, cy, dp(3.2f), dotPaint);

        // 조준 눈금: 밝은/어두운 화면 모두에서 보이는 중간 회색
        float gap = radius + dp(2.5f);
        float tick = dp(4.5f);
        tickPaint.setColor(Color.argb(160, 138, 148, 163));
        tickPaint.setStrokeWidth(dp(2f));
        drawTicks(canvas, cx, cy, gap, tick, tickPaint);

        if (hasRipple) {
            long elapsed = SystemClock.uptimeMillis() - rippleStartMs;
            if (elapsed >= RIPPLE_DURATION_MS) {
                hasRipple = false;
            } else {
                float t = elapsed / (float) RIPPLE_DURATION_MS;
                float rcx = rippleNx * getWidth();
                float rcy = rippleNy * getHeight();
                ripplePaint.setAlpha((int) (210 * (1f - t)));
                canvas.drawCircle(rcx, rcy, radius + t * dp(30f), ripplePaint);
                float t2 = Math.max(0f, t - 0.35f);
                ripplePaint.setAlpha((int) (140 * (1f - t)));
                canvas.drawCircle(rcx, rcy, radius + t2 * dp(46f), ripplePaint);
                ripplePaint.setAlpha(255);
                postInvalidateOnAnimation();
            }
        }
    }

    private void drawTicks(Canvas canvas, float cx, float cy, float gap, float len, Paint paint) {
        canvas.drawLine(cx, cy - gap, cx, cy - gap - len, paint);
        canvas.drawLine(cx, cy + gap, cx, cy + gap + len, paint);
        canvas.drawLine(cx - gap, cy, cx - gap - len, cy, paint);
        canvas.drawLine(cx + gap, cy, cx + gap + len, cy, paint);
    }
}
