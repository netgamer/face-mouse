package com.netgamer.facemouse.core;

import java.util.Arrays;

/**
 * 최근 N프레임의 중앙값(median) 프리필터.
 *
 * ML Kit 의 headEulerAngleY/X 는 프레임마다 한두 번씩 튀는 값(spike)을 준다.
 * 평균(EMA)으로는 그 한 프레임짜리 튐이 그대로 커서를 툭 밀어 버리므로,
 * 먼저 중앙값으로 "가운데 값"만 남겨 스파이크를 없앤다(기본 5프레임 창).
 *
 *   값 5개 중 1개가 얼마나 크게 튀어도 중앙값은 나머지 4개가 만든 값 그대로다.
 *
 * android.* 를 쓰지 않는 순수 자바라 JVM 단위 테스트로 검증한다.
 */
public final class MedianFilter {

    /** 기본 창 크기(프레임). 카메라 30fps 에서 약 0.17초. */
    public static final int DEFAULT_WINDOW = 5;

    private final double[] values;
    private final double[] sorted;
    private int count;
    private int next;
    private double median;

    public MedianFilter() {
        this(DEFAULT_WINDOW);
    }

    public MedianFilter(int window) {
        // 중앙값이 한 값으로 떨어지도록 홀수로 만든다.
        int n = Math.max(3, (window % 2 == 0) ? window + 1 : window);
        values = new double[n];
        sorted = new double[n];
    }

    public int window() {
        return values.length;
    }

    /** 아직 창이 다 차지 않았는지(초기 몇 프레임). */
    public boolean isWarmingUp() {
        return count < values.length;
    }

    public double value() {
        return median;
    }

    public void reset() {
        count = 0;
        next = 0;
        median = 0.0;
    }

    /**
     * 새 값을 넣고 지금까지의 중앙값을 돌려준다.
     * NaN/무한대는 넣지 않고 직전 중앙값을 유지한다.
     */
    public double apply(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return count > 0 ? median : 0.0;
        }
        values[next] = v;
        next = (next + 1) % values.length;
        if (count < values.length) {
            count++;
        }
        System.arraycopy(values, 0, sorted, 0, count);
        Arrays.sort(sorted, 0, count);
        median = sorted[count / 2];
        return median;
    }
}
