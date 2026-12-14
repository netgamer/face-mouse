package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 스무딩 필터: 떨림 억제, 수렴, 오버슈트 없음, 데드존, NaN 방어. */
public class SmoothingFilterTest {

    private static final double EPS = 1e-9;

    @Test
    public void firstSampleIsPassedThrough() {
        SmoothingFilter f = new SmoothingFilter(1.0);
        assertEquals(0.42, f.apply(0.42), EPS);
        assertTrue(f.isInitialized());
    }

    @Test
    public void alphaMappingIsMonotonic() {
        assertTrue(SmoothingFilter.alphaFor(0.0) > SmoothingFilter.alphaFor(0.5));
        assertTrue(SmoothingFilter.alphaFor(0.5) > SmoothingFilter.alphaFor(1.0));
        assertEquals(SmoothingFilter.MAX_ALPHA, SmoothingFilter.alphaFor(0.0), EPS);
        assertEquals(SmoothingFilter.MIN_ALPHA, SmoothingFilter.alphaFor(1.0), EPS);
        // 범위를 벗어난 입력은 잘린다
        assertEquals(SmoothingFilter.alphaFor(0.0), SmoothingFilter.alphaFor(-3.0), EPS);
        assertEquals(SmoothingFilter.alphaFor(1.0), SmoothingFilter.alphaFor(9.0), EPS);
    }

    @Test
    public void noSmoothingFollowsTargetImmediately() {
        SmoothingFilter f = new SmoothingFilter(0.0);
        f.apply(0.2);
        assertEquals(0.9, f.apply(0.9), EPS);
    }

    @Test
    public void strongestSmoothingMovesGraduallyAndConverges() {
        SmoothingFilter f = new SmoothingFilter(1.0);
        f.apply(0.0);
        double prev = 0.0;
        for (int i = 0; i < 4; i++) {
            double v = f.apply(1.0);
            assertTrue("단조 증가해야 한다", v > prev);
            prev = v;
        }
        assertTrue("한 번에 목표에 닿으면 안 된다", prev < 0.6);
        for (int i = 0; i < 500; i++) {
            f.apply(1.0);
        }
        assertEquals(1.0, f.value(), 1e-3);
    }

    @Test
    public void neverOvershootsTarget() {
        for (double smoothing = 0.0; smoothing <= 1.0; smoothing += 0.1) {
            SmoothingFilter f = new SmoothingFilter(smoothing);
            f.apply(0.0);
            for (int i = 0; i < 100; i++) {
                double v = f.apply(1.0);
                assertTrue("오버슈트: " + v + " (smoothing=" + smoothing + ")", v <= 1.0 + EPS);
                assertTrue(v >= 0.0);
            }
            for (int i = 0; i < 100; i++) {
                double v = f.apply(0.0);
                assertTrue("언더슈트: " + v, v >= -EPS);
            }
        }
    }

    @Test
    public void jitterIsReducedComparedToRawInput() {
        // ±0.02 로 떨리는 입력: 스무딩을 걸면 출력 진폭이 확실히 작아져야 한다.
        SmoothingFilter f = new SmoothingFilter(0.8);
        f.apply(0.5);
        double min = 1.0;
        double max = 0.0;
        for (int i = 0; i < 60; i++) {
            double target = (i % 2 == 0) ? 0.52 : 0.48;
            double v = f.apply(target);
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        double outputAmplitude = max - min;
        assertTrue("진폭이 줄어야 한다: " + outputAmplitude, outputAmplitude < 0.04);
    }

    @Test
    public void deadZoneHoldsStillOnTinyNoise() {
        SmoothingFilter f = new SmoothingFilter(0.5, 0.01);
        f.apply(0.5);
        for (int i = 0; i < 20; i++) {
            double v = f.apply((i % 2 == 0) ? 0.505 : 0.495);
            assertEquals(0.5, v, EPS);
        }
        // 데드존보다 큰 움직임은 따라간다
        double v = f.apply(0.9);
        assertTrue(v > 0.5);
    }

    @Test
    public void nanAndInfinityAreIgnored() {
        SmoothingFilter f = new SmoothingFilter(0.5);
        f.apply(0.3);
        assertEquals(0.3, f.apply(Double.NaN), EPS);
        assertEquals(0.3, f.apply(Double.POSITIVE_INFINITY), EPS);
        assertEquals(0.3, f.apply(Double.NEGATIVE_INFINITY), EPS);
        // 초기 상태에서 NaN 이 와도 화면 중앙을 돌려준다
        SmoothingFilter g = new SmoothingFilter(0.5);
        assertEquals(0.5, g.apply(Double.NaN), EPS);
        assertFalse(g.isInitialized());
    }

    @Test
    public void resetAndSetValue() {
        SmoothingFilter f = new SmoothingFilter(0.5);
        f.apply(0.7);
        f.reset();
        assertFalse(f.isInitialized());
        assertEquals(0.0, f.value(), EPS);
        // reset 뒤 첫 값은 그대로 통과
        assertEquals(0.2, f.apply(0.2), EPS);

        f.setValue(0.9);
        assertTrue(f.isInitialized());
        assertEquals(0.9, f.value(), EPS);
        f.setValue(1.7);
        assertEquals(1.0, f.value(), EPS);
    }

    @Test
    public void changingSmoothingMidRunTakesEffect() {
        SmoothingFilter f = new SmoothingFilter(0.0);
        f.apply(0.0);
        f.setSmoothing(1.0);
        assertEquals(SmoothingFilter.MIN_ALPHA, f.getAlpha(), EPS);
        double v = f.apply(1.0);
        assertEquals(0.0 + SmoothingFilter.MIN_ALPHA, v, EPS);
    }
}
