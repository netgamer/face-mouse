package com.netgamer.facemouse;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/**
 * 앱 안의 테스트 영역 (v4 라이트 디자인).
 *
 * 접근성 서비스를 켜지 않아도, 카메라 추적이 되는지·방향이 맞는지·입 벌림 클릭이
 * 되는지를 이 화면에서 바로 확인할 수 있다. 격자 위의 점이 다른 앱 위 커서와 같은 위치다.
 */
public class TestPadView extends View {

    private static final long RIPPLE_DURATION_MS = 380L;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cursorCore = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    private float nx = 0.5f;
    private float ny = 0.5f;
    private boolean faceVisible;
    private boolean hasRipple;
    private long rippleStartMs;

    public TestPadView(Context context) {
        this(context, null);
    }

    public TestPadView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;

        bgPaint.setColor(Color.rgb(247, 249, 252));
        bgPaint.setStyle(Paint.Style.FILL);

        strokePaint.setColor(Color.rgb(223, 230, 239));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dp(1f));

        gridPaint.setColor(Color.rgb(228, 234, 242));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(1f));

        centerPaint.setColor(Color.argb(70, 0x12, 0xB8, 0x86));
        centerPaint.setStyle(Paint.Style.STROKE);
        centerPaint.setStrokeWidth(dp(1.3f));

        tickPaint.setColor(Color.rgb(199, 208, 220));
        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeWidth(dp(1.2f));


        cursorFill.setColor(Color.WHITE);
        cursorFill.setStyle(Paint.Style.FILL);

        cursorRing.setColor(Color.rgb(0x12, 0xB8, 0x86));
        cursorRing.setStyle(Paint.Style.STROKE);
        cursorRing.setStrokeWidth(dp(2.2f));

        cursorCore.setColor(Color.rgb(0x12, 0xB8, 0x86));
        cursorCore.setStyle(Paint.Style.FILL);

        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(dp(2f));
        ripplePaint.setColor(Color.rgb(0x12, 0xB8, 0x86));

        labelPaint.setColor(Color.rgb(154, 163, 176));
        labelPaint.setTextSize(dp(11f));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        setClickable(true);
    }

    private float dp(float v) {
        return v * density;
    }

    public void setState(float x, float y, boolean faceVisible) {
        float cx = Math.max(0f, Math.min(1f, x));
        float cy = Math.max(0f, Math.min(1f, y));
        boolean moved = Math.abs(cx - nx) > 0.0004f || Math.abs(cy - ny) > 0.0004f;
        nx = cx;
        ny = cy;
        if (moved || this.faceVisible != faceVisible) {
            this.faceVisible = faceVisible;
            invalidate();
        }
    }

    public void playRipple() {
        hasRipple = true;
        rippleStartMs = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = dp(20f);

        rect.set(0f, 0f, w, h);
        canvas.drawRoundRect(rect, radius, radius, bgPaint);
        rect.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f));
        canvas.drawRoundRect(rect, radius, radius, strokePaint);

        // 4분할 격자
        for (int i = 1; i <= 3; i++) {
            float gx = w * i / 4f;
            float gy = h * i / 4f;
            canvas.drawLine(gx, dp(10f), gx, h - dp(10f), gridPaint);
            canvas.drawLine(dp(10f), gy, w - dp(10f), gy, gridPaint);
        }

        // 중앙 조준점
        float ccx = w / 2f;
        float ccy = h / 2f;
        canvas.drawCircle(ccx, ccy, dp(15f), centerPaint);
        canvas.drawLine(ccx - dp(24f), ccy, ccx - dp(19f), ccy, centerPaint);
        canvas.drawLine(ccx + dp(19f), ccy, ccx + dp(24f), ccy, centerPaint);
        canvas.drawLine(ccx, ccy - dp(24f), ccx, ccy - dp(19f), centerPaint);
        canvas.drawLine(ccx, ccy + dp(19f), ccx, ccy + dp(24f), centerPaint);

        float cx = nx * w;
        float cy = ny * h;
        drawPointer(canvas, cx, cy);

        if (!faceVisible) {
            canvas.drawText(getContext().getString(R.string.test_pad_looking),
                    w / 2f, h - dp(12f), labelPaint);
        }

        if (hasRipple) {
            long elapsed = SystemClock.uptimeMillis() - rippleStartMs;
            if (elapsed >= RIPPLE_DURATION_MS) {
                hasRipple = false;
            } else {
                float t = elapsed / (float) RIPPLE_DURATION_MS;
                float r0 = dp(12f);
                ripplePaint.setAlpha((int) (200 * (1f - t)));
                canvas.drawCircle(cx, cy, r0 + t * dp(30f), ripplePaint);
                float t2 = Math.max(0f, t - 0.3f);
                ripplePaint.setAlpha((int) (120 * (1f - t)));
                canvas.drawCircle(cx, cy, r0 + t2 * dp(52f), ripplePaint);
                ripplePaint.setAlpha(255);
                postInvalidateOnAnimation();
            }
        }
    }

    /** 이중 링 포인터: 흰 바탕 + 청록 링 + 중심 점. */
    private void drawPointer(Canvas canvas, float cx, float cy) {
        float r = dp(11f);
        canvas.drawCircle(cx, cy, r, cursorFill);
        canvas.drawCircle(cx, cy, r - dp(1.1f), cursorRing);
        canvas.drawCircle(cx, cy, dp(3.4f), cursorCore);

        float gap = r + dp(3f);
        float len = dp(5f);
        canvas.drawLine(cx - gap, cy, cx - gap - len, cy, tickPaint);
        canvas.drawLine(cx + gap, cy, cx + gap + len, cy, tickPaint);
        canvas.drawLine(cx, cy - gap, cx, cy - gap - len, tickPaint);
        canvas.drawLine(cx, cy + gap, cx, cy + gap + len, tickPaint);
    }
}
