package com.netgamer.facemouse.ui;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * 히어로 전원 토글 (AdGuard 느낌).
 *
 * 알약 트랙 위를 둥근 손잡이가 오가고, 손잡이 안에 전원/체크 아이콘이 그려진다.
 * 꺼짐 = 연한 회색 트랙 + 회색 전원 아이콘, 켜짐 = 청록 트랙 + 체크 아이콘.
 */
public class PowerToggleView extends View {

    public interface OnToggleListener {
        /** 사용자가 토글을 눌렀다. running = 눌린 뒤의 상태. */
        void onToggle(boolean running);
    }

    private static final int COLOR_TRACK_OFF = Color.rgb(231, 235, 242);
    private static final int COLOR_TRACK_ON = Color.rgb(0x12, 0xB8, 0x86);
    private static final int COLOR_GLYPH_OFF = Color.rgb(154, 163, 176);
    private static final int COLOR_GLYPH_ON = Color.rgb(0x0B, 0x8A, 0x63);
    private static final long ANIM_MS = 240L;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path glyphPath = new Path();
    private final RectF trackRect = new RectF();
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final float density;

    private boolean checked;
    /** 0 = 왼쪽(꺼짐), 1 = 오른쪽(켜짐). 애니메이션 중에는 그 사이 값. */
    private float position;
    private OnToggleListener listener;
    private ValueAnimator animator;

    public PowerToggleView(Context context) {
        this(context, null);
    }

    public PowerToggleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        density = context.getResources().getDisplayMetrics().density;
        trackPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(Color.argb(26, 12, 24, 20));
        shadowPaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(Color.WHITE);
        knobPaint.setStyle(Paint.Style.FILL);
        knobEdgePaint.setStyle(Paint.Style.STROKE);
        knobEdgePaint.setStrokeWidth(dp(1.1f));
        glyphPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStrokeWidth(dp(2.3f));
        glyphPaint.setStrokeCap(Paint.Cap.ROUND);
        glyphPaint.setStrokeJoin(Paint.Join.ROUND);
        haloPaint.setStyle(Paint.Style.STROKE);
        haloPaint.setStrokeWidth(dp(2f));
        setClickable(true);
        setFocusable(true);
    }

    private float dp(float v) {
        return v * density;
    }

    /** 애니메이션 없이 상태를 맞춘다(화면이 처음 그려질 때). */
    public void setChecked(boolean checked) {
        setChecked(checked, false);
    }

    public void setChecked(boolean checked, boolean animate) {
        if (this.checked == checked && !animate) {
            this.checked = checked;
            position = checked ? 1f : 0f;
            invalidate();
            return;
        }
        this.checked = checked;
        float target = checked ? 1f : 0f;
        if (!animate || !isLaidOut()) {
            cancelAnimator();
            position = target;
            invalidate();
            return;
        }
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

    public boolean isChecked() {
        return checked;
    }

    public void setOnToggleListener(OnToggleListener listener) {
        this.listener = listener;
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
        if (listener != null) {
            listener.onToggle(checked);
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float trackH = Math.min(h - dp(4f), dp(52f));
        float inset = dp(2f);
        trackRect.set(inset, (h - trackH) / 2f, w - inset, (h + trackH) / 2f);

        int trackColor = (Integer) argb.evaluate(position, COLOR_TRACK_OFF, COLOR_TRACK_ON);
        trackPaint.setColor(trackColor);
        canvas.drawRoundRect(trackRect, trackH / 2f, trackH / 2f, trackPaint);

        // 켜져 있을 때 트랙 바깥으로 은은한 청록 후광
        if (position > 0.01f) {
            haloPaint.setColor(Color.argb((int) (34 * position), 0x12, 0xB8, 0x86));
            RectF halo = new RectF(trackRect);
            halo.inset(-dp(3f), -dp(3f));
            canvas.drawRoundRect(halo, halo.height() / 2f, halo.height() / 2f, haloPaint);
        }

        float knobR = (trackH - dp(8f)) / 2f;
        float left = trackRect.left + dp(4f) + knobR;
        float right = trackRect.right - dp(4f) - knobR;
        float cx = left + (right - left) * position;
        float cy = h / 2f;

        canvas.drawCircle(cx, cy + dp(2f), knobR, shadowPaint);
        canvas.drawCircle(cx, cy, knobR, knobPaint);
        if (position < 0.99f) {
            knobEdgePaint.setColor(Color.rgb(227, 232, 240));
            canvas.drawCircle(cx, cy, knobR - dp(0.6f), knobEdgePaint);
        }

        drawGlyph(canvas, cx, cy, knobR, position);
    }

    /** 손잡이 안의 아이콘: 꺼짐 = 전원, 켜짐 = 체크. */
    private void drawGlyph(Canvas canvas, float cx, float cy, float r, float t) {
        float s = r * 0.62f;
        if (t >= 0.5f) {
            glyphPaint.setColor(COLOR_GLYPH_ON);
            glyphPaint.setAlpha((int) (255 * Math.min(1f, (t - 0.5f) * 4f)));
            glyphPath.reset();
            glyphPath.moveTo(cx - s * 0.78f, cy);
            glyphPath.lineTo(cx - s * 0.16f, cy + s * 0.62f);
            glyphPath.lineTo(cx + s * 0.82f, cy - s * 0.62f);
            canvas.drawPath(glyphPath, glyphPaint);
            glyphPaint.setAlpha(255);
        } else {
            glyphPaint.setColor(COLOR_GLYPH_OFF);
            glyphPaint.setAlpha((int) (255 * Math.max(0f, 1f - t * 2f)));
            glyphPath.reset();
            glyphPath.moveTo(cx, cy - s);
            glyphPath.lineTo(cx, cy + s * 0.12f);
            canvas.drawPath(glyphPath, glyphPaint);
            RectF arc = new RectF(cx - s * 0.86f, cy - s * 0.74f,
                    cx + s * 0.86f, cy + s * 1.02f);
            canvas.drawArc(arc, -62f, 304f, false, glyphPaint);
            glyphPaint.setAlpha(255);
        }
    }
}
