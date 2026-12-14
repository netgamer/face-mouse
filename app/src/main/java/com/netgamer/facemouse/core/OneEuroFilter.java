package com.netgamer.facemouse.core;

/**
 * One-Euro Filter (Casiez, Roussel, Vogel 2012) — 속도 적응형 저역통과 필터.
 *
 * 일반 EMA 는 "느리게 따라가는" 정도를 하나의 alpha 로 정해야 해서,
 *   - 떨림을 잡으려고 alpha 를 낮추면 → 고개를 돌려도 커서가 굼떠서 못 쓰고
 *   - 따라오게 하려고 alpha 를 올리면 → 정지 상태에서 커서가 부들부들 떤다.
 * One-Euro 는 이 둘을 속도로 갈라 놓는다.
 *
 *   컷오프(cutoff) = minCutoff + beta * |직전 속도|
 *
 *   - 고개를 가만히 두면 속도 ≈ 0 → 컷오프 = minCutoff(아주 낮음, 예 0.3Hz)
 *     → 커서가 바위처럼 고정된다.
 *   - 고개를 의도적으로 돌리면 속도가 커지고 → 컷오프가 올라가 → 빠르게 따라간다.
 *
 * 속도(dx) 자체도 dCutoff(기본 1Hz)로 한 번 더 다듬어서, 한 프레임짜리
 * 노이즈가 속도로 둔갑해 컷오프를 확 올려 버리는 일을 막는다.
 *
 * 프레임 시각(ms)으로 dt 를 계산하며, dt 는 5ms~200ms 로 자른다
 * (프레임이 잠깐 끊겼다 들어와도 필터가 폭주하지 않게).
 *
 * 순수 자바라 JVM 단위 테스트로 검증한다.
 */
public final class OneEuroFilter {

    /** 속도(dx) 저역통과 컷오프. */
    public static final double DEFAULT_D_CUTOFF_HZ = 1.0;

    private static final double MIN_DT_SEC = 0.005;
    private static final double MAX_DT_SEC = 0.20;
    private static final double MIN_CUTOFF_HZ = 0.001;

    private double minCutoff;
    private double beta;
    private double dCutoff = DEFAULT_D_CUTOFF_HZ;

    private boolean initialized;
    private double rawPrev;
    private double outPrev;
    private double derivPrev;
    private long lastMs = Long.MIN_VALUE;

    /**
     * @param minCutoffHz            속도가 0일 때의 컷오프(Hz). 낮을수록 정지 상태가 단단하다.
     * @param betaHzPerUnitPerSec    속도 1(화면 비율/초)당 컷오프를 얼마나 올릴지.
     */
    public OneEuroFilter(double minCutoffHz, double betaHzPerUnitPerSec) {
        setParams(minCutoffHz, betaHzPerUnitPerSec);
    }

    public void setParams(double minCutoffHz, double betaHzPerUnitPerSec) {
        setMinCutoff(minCutoffHz);
        this.beta = Math.max(0.0, betaHzPerUnitPerSec);
    }

    public void setMinCutoff(double minCutoffHz) {
        this.minCutoff = Double.isNaN(minCutoffHz) ? MIN_CUTOFF_HZ : Math.max(MIN_CUTOFF_HZ, minCutoffHz);
    }

    public double minCutoff() {
        return minCutoff;
    }

    public void setBeta(double betaHzPerUnitPerSec) {
        this.beta = Math.max(0.0, betaHzPerUnitPerSec);
    }

    public double beta() {
        return beta;
    }

    public void setDerivativeCutoff(double dCutoffHz) {
        this.dCutoff = Double.isNaN(dCutoffHz) ? DEFAULT_D_CUTOFF_HZ : Math.max(MIN_CUTOFF_HZ, dCutoffHz);
    }

    public boolean isInitialized() {
        return initialized;
    }

    public double value() {
        return outPrev;
    }

    public void reset() {
        initialized = false;
        rawPrev = 0.0;
        outPrev = 0.0;
        derivPrev = 0.0;
        lastMs = Long.MIN_VALUE;
    }

    /**
     * 출력값을 v 로 맞추고 그 자리에서 이어 간다.
     * 데드존에 멈춰 있던 커서가 다시 움직이기 시작할 때, 튀지 않고 그 자리에서 출발시키는 용도.
     */
    public void resetTo(double v) {
        double x = (Double.isNaN(v) || Double.isInfinite(v)) ? 0.0 : v;
        initialized = true;
        rawPrev = x;
        outPrev = x;
        derivPrev = 0.0;
    }

    /** cutoff(Hz) 에서 dt(초) 한 스텝에 해당하는 저역통과 계수(0~1). */
    public static double alpha(double cutoffHz, double dtSec) {
        double cutoff = Math.max(MIN_CUTOFF_HZ, cutoffHz);
        double dt = Math.max(MIN_DT_SEC, dtSec);
        double tau = 1.0 / (2.0 * Math.PI * cutoff);
        return 1.0 / (1.0 + tau / dt);
    }

    /** 새 값을 넣고 다듬어진 값을 돌려준다. NaN 은 무시하고 직전 값을 유지한다. */
    public double filter(long nowMs, double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return initialized ? outPrev : 0.0;
        }
        if (!initialized) {
            initialized = true;
            rawPrev = value;
            outPrev = value;
            derivPrev = 0.0;
            lastMs = nowMs;
            return outPrev;
        }

        double dt = (nowMs - lastMs) / 1000.0;
        if (!(dt > 0.0)) {
            dt = MIN_DT_SEC;
        }
        dt = Math.min(MAX_DT_SEC, Math.max(MIN_DT_SEC, dt));

        double rawSpeed = (value - rawPrev) / dt;
        double alphaD = alpha(dCutoff, dt);
        derivPrev = derivPrev + alphaD * (rawSpeed - derivPrev);
        rawPrev = value;

        double cutoff = minCutoff + beta * Math.abs(derivPrev);
        double alphaPos = alpha(cutoff, dt);
        outPrev = outPrev + alphaPos * (value - outPrev);
        lastMs = nowMs;
        return outPrev;
    }
}
