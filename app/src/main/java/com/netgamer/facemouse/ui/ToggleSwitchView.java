package com.netgamer.facemouse.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * 커스텀 스위치 (좌우 반전 / 상하 반전).
 *
 * 시스템 Switch 대신 직접 그려서 카드 안에서 크기·색·라운드를 앱 디자인에 맞춘다.
 */
public class ToggleSwitchView extends View {

    public interface OnChangeListener {
        void onChanged(boolean checked);
    }

    private static final int TRACK_OFF = Color.rgb(223, 229, 236);
    private static final int TRACK_ON = Color.rgb(0x12, 0xB8, 0x86);
    private static final long ANIM_MS = 170L;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final float density;

    private boolean checked;
    private float position;
    private OnChangeListener listener;
    private ValueAnimator animator;

    public ToggleSwitchView(Context context) {
        this(context, null);
    }

    public ToggleSwitchView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(Color.WHITE);
        knobPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.argb(38, 10, 20, 18));
        shadowPaint.setStyle(Paint.Style.FILL);
        setClickable(true);
        setFocusable(true);
    }

    private float dp(float v) {
        return v * density;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setOnChangeListener(OnChangeListener listener) {
        this.listener = listener;
    }

    public void setChecked(boolean checked) {
        setChecked(checked, false);
    }

    public void setChecked(boolean checked, boolean animate) {
        boolean changed = this.checked != checked;
        this.checked = checked;
        float target = checked ? 1f : 0f;
        if (!animate || !isLaidOut() || position == target) {
            cancelAnimator();
            position = target;
            invalidate();
        } else {
            cancelAnimator();
            animator = ValueAnimator.ofFloat(position, target);
            animator.setDuration(ANIM_MS);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                position = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        if (changed && listener != null) {
            listener.onChanged(checked);
        }
    }

    private void cancelAnimator() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                setPressed(true);
                return true;
            case MotionEvent.ACTION_CANCEL:
                setPressed(false);
                return true;
            case MotionEvent.ACTION_UP:
                setPressed(false);
                if (event.getX() >= 0 && event.getX() <= getWidth()
                        && event.getY() >= 0 && event.getY() <= getHeight()) {
                    performClick();
                }
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        setChecked(!checked, true);
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float r = h / 2f;
        trackPaint.setColor((Integer) argb.evaluate(position, TRACK_OFF, TRACK_ON));
        canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint);

        float knobR = r - dp(3f);
        float left = knobR + dp(3f);
        float right = w - knobR - dp(3f);
        float cx = left + (right - left) * position;
        float cy = h / 2f;
        canvas.drawCircle(cx, cy + dp(1.5f), knobR, shadowPaint);
        canvas.drawCircle(cx, cy, knobR, knobPaint);
    }
}
