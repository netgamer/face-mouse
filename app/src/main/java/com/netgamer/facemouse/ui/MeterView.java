package com.netgamer.facemouse.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 입 벌림 게이지.
 *
 * 회색 트랙 위에 지금 입 벌림 비율만큼 청록으로 채우고, 클릭 기준값 위치에
 * 얇은 눈금선을 세운다. 기준을 넘으면 채움 끝에 점이 붙는다.
 */
public class MeterView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;

    private float value = -1f;
    private float threshold = 0.075f;

    public MeterView(Context context) {
        this(context, null);
    }

    public MeterView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        trackPaint.setColor(Color.rgb(237, 241, 246));
        trackPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(Color.rgb(0x12, 0xB8, 0x86));
        fillPaint.setStyle(Paint.Style.FILL);
        tickPaint.setColor(Color.rgb(190, 199, 212));
        tickPaint.setStyle(Paint.Style.FILL);
    }

    /** 입 벌림 비율. 0보다 작으면 "모름"(채우지 않음). */
    public void setValue(float value) {
        if (Math.abs(value - this.value) > 0.0005f) {
            this.value = value;
            invalidate();
        }
    }

    /** 클릭 기준값(눈금선 위치). */
    public void setThreshold(float threshold) {
        if (threshold > 0f && Math.abs(threshold - this.threshold) > 1e-6f) {
            this.threshold = threshold;
            invalidate();
        }
    }

    private float maxValue() {
        return Math.max(threshold * 1.6f, 0.12f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float r = h / 2f;
        rect.set(0f, 0f, w, h);
        canvas.drawRoundRect(rect, r, r, trackPaint);

        float max = maxValue();
        if (value >= 0f) {
            float ratio = Math.min(1f, value / max);
            if (ratio > 0.001f) {
                RectF fill = new RectF(0f, 0f, Math.max(h, w * ratio), h);
                canvas.drawRoundRect(fill, r, r, fillPaint);
            }
        }

        // 기준값 눈금
        float tickX = Math.min(w - dp(1f), Math.max(dp(1f), w * (threshold / max)));
        float tickW = dp(2f);
        rect.set(tickX - tickW / 2f, dp(-1f), tickX + tickW / 2f, h + dp(1f));
        tickPaint.setAlpha(value >= threshold ? 90 : 200);
        canvas.drawRoundRect(rect, tickW / 2f, tickW / 2f, tickPaint);
        tickPaint.setAlpha(255);
    }

    private float dp(float v) {
        return v * density;
    }
}
