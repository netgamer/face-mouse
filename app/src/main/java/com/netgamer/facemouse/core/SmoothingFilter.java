package com.netgamer.facemouse.core;

/**
 * 지수 이동 평균(EMA) 스무딩 필터.
 *
 * v2 부터 커서 이동에는 {@link MedianFilter} + {@link OneEuroFilter} + 히스테리시스 데드존을
 * 쓰므로, 이 클래스는 파이프라인 전체가 함께 쓰는 0~1 클램프(clamp01) 유틸과
 * 예전 방식(EMA) 참고 구현으로 남아 있다.
 *
 * 카메라 프레임마다 들어오는 커서 목표값을 그대로 쓰면 얼굴 검출 잡음 때문에
 * 커서가 떨린다. 그래서 목표값 쪽으로 alpha 만큼만 따라가게 한다.
 *
 *   value <- value + alpha * (target - value)
 *
 * smoothing01 = 0   → alpha 1.00 (부드럽게 안 함, 즉시 따라감)
 * smoothing01 = 1   → alpha 0.10 (가장 부드럽게, 느리게 따라감)
 *
 * deadZone 을 주면 목표값이 현재 값에서 deadZone 이내로 흔들릴 때는
 * 아예 움직이지 않는다(정지 상태에서의 미세한 떨림 제거).
 *
 * android.* 를 쓰지 않는 순수 자바라 JVM 단위 테스트로 검증한다.
 */
public final class SmoothingFilter {

    /** smoothing01 = 1 일 때의 alpha. 작을수록 더 부드럽다. */
    public static final double MIN_ALPHA = 0.10;
    /** smoothing01 = 0 일 때의 alpha. 1 이면 즉시 목표값. */
    public static final double MAX_ALPHA = 1.0;

    private double alpha;
    private double deadZone;
    private double value;
    private boolean initialized;

    public SmoothingFilter(double smoothing01, double deadZone) {
        setSmoothing(smoothing01);
        setDeadZone(deadZone);
    }

    public SmoothingFilter(double smoothing01) {
        this(smoothing01, 0.0);
    }

    /** smoothing01(0~1, 클수록 부드럽게) → alpha(0.10~1.0) */
    public static double alphaFor(double smoothing01) {
        double s = clamp01(smoothing01);
        return MAX_ALPHA + (MIN_ALPHA - MAX_ALPHA) * s;
    }

    public static double clamp01(double v) {
        if (Double.isNaN(v)) {
            return 0.0;
        }
        if (v < 0.0) {
            return 0.0;
        }
        if (v > 1.0) {
            return 1.0;
        }
        return v;
    }

    public void setSmoothing(double smoothing01) {
        this.alpha = alphaFor(smoothing01);
    }

    public double getAlpha() {
        return alpha;
    }

    public void setDeadZone(double deadZone) {
        this.deadZone = Math.max(0.0, deadZone);
    }

    public double getDeadZone() {
        return deadZone;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public double value() {
        return value;
    }

    /** 영점 재설정 등으로 값을 강제로 옮길 때. */
    public void setValue(double v) {
        this.value = clamp01(v);
        this.initialized = true;
    }

    public void reset() {
        this.value = 0.0;
        this.initialized = false;
    }

    /**
     * 새 목표값을 넣고 다듬어진 값을 돌려준다.
     * NaN/무한대는 무시하고 직전 값을 유지한다(검출 실패 프레임 방어).
     */
    public double apply(double target) {
        if (Double.isNaN(target) || Double.isInfinite(target)) {
            return initialized ? value : 0.5;
        }
        if (!initialized) {
            value = target;
            initialized = true;
            return value;
        }
        double diff = target - value;
        if (Math.abs(diff) <= deadZone) {
            return value;
        }
        value = value + alpha * diff;
        return value;
    }
}
