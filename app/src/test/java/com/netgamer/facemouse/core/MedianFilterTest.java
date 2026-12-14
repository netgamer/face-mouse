package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 중앙값 프리필터: 한 프레임 스파이크 제거, 창 크기, NaN 방어, reset. */
public class MedianFilterTest {

    private static final double EPS = 1e-9;

    @Test
    public void constantInputPassesThrough() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 10; i++) {
            assertEquals(0.5, f.apply(0.5), EPS);
        }
    }

    @Test
    public void singleFrameSpikeIsRemoved() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 5; i++) {
            f.apply(12.0);
        }
        // 한 프레임만 40도로 튀어도 중앙값은 그대로 (v1 EMA 였다면 커서가 툭 밀렸다)
        assertEquals(12.0, f.apply(40.0), EPS);
        assertEquals(12.0, f.apply(12.0), EPS);
        // 반대로 한 프레임만 뚝 떨어져도 마찬가지
        assertEquals(12.0, f.apply(-9.0), EPS);
    }

    @Test
    public void twoFrameSpikeIsAlsoDamped() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 5; i++) {
            f.apply(0.0);
        }
        f.apply(10.0);
        // 5개 중 2개만 튀면 중앙값은 여전히 정상값
        assertEquals(0.0, f.apply(10.0), EPS);
    }

    @Test
    public void realMovementIsFollowedWithOneFrameOfLag() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 5; i++) {
            f.apply(0.0);
        }
        // 실제로 고개를 돌리면(3프레임 이상 이어지면) 중앙값이 따라온다
        f.apply(6.0);
        f.apply(6.0);
        assertEquals(6.0, f.apply(6.0), EPS);
    }

    @Test
    public void windowIsOddAndAtLeastThree() {
        assertEquals(5, new MedianFilter().window());
        assertEquals(3, new MedianFilter(3).window());
        assertEquals(5, new MedianFilter(4).window());
        assertEquals(3, new MedianFilter(1).window());
    }

    @Test
    public void nanIsIgnored() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 5; i++) {
            f.apply(3.0);
        }
        assertEquals(3.0, f.apply(Double.NaN), EPS);
        assertEquals(3.0, f.apply(Double.POSITIVE_INFINITY), EPS);
        // 창이 비어 있을 때 NaN 이 와도 숫자를 돌려준다(파이프라인이 NaN 을 먹지 않게)
        MedianFilter empty = new MedianFilter();
        assertFalse(Double.isNaN(empty.apply(Double.NaN)));
    }

    @Test
    public void resetForgetsHistory() {
        MedianFilter f = new MedianFilter();
        for (int i = 0; i < 5; i++) {
            f.apply(9.0);
        }
        f.reset();
        assertTrue(f.isWarmingUp());
        assertEquals(1.0, f.apply(1.0), EPS);
    }
}
