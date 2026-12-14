package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** One-Euro 필터: 정지 상태 고정성, 빠른 이동 추종, dt 방어. */
public class OneEuroFilterTest {

    private static final double EPS = 1e-9;
    private static final long FRAME_MS = 33L;   // 약 30fps

    @Test
    public void constantInputIsHeldExactly() {
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        assertEquals(0.4, f.filter(0L, 0.4), EPS);
        long t = 0L;
        for (int i = 0; i < 100; i++) {
            t += FRAME_MS;
            assertEquals(0.4, f.filter(t, 0.4), EPS);
        }
    }

    @Test
    public void stillnessWithNoiseBarelyMoves() {
        // 정지 상태에서 ±0.004(화면 0.4%) 흔들리는 입력 → 출력 진폭은 그보다 훨씬 작아야 한다.
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        long t = 0L;
        f.filter(t, 0.5);
        double min = 1.0;
        double max = 0.0;
        for (int i = 0; i < 200; i++) {
            t += FRAME_MS;
            double noise = (i % 2 == 0) ? 0.004 : -0.004;
            double v = f.filter(t, 0.5 + noise);
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        double amplitude = max - min;
        assertTrue("정지 중 흔들림이 남으면 안 된다: " + amplitude, amplitude < 0.002);
    }

    @Test
    public void lowCutoffMovesSlowlyOnASmallStep() {
        // beta 0(속도 적응 없음) = 순수 저역통과. 0.3Hz 라 한 프레임에 조금만 움직인다.
        OneEuroFilter f = new OneEuroFilter(0.30, 0.0);
        f.filter(0L, 0.0);
        double v = f.filter(FRAME_MS, 0.5);
        assertTrue("한 프레임에 크게 움직이면 안 된다: " + v, v < 0.05);
    }

    @Test
    public void fastMovementIsFollowedQuickly() {
        // 고개를 의도적으로 돌린 경우(beta 작동): 0.2 → 0.8 을 0.3초 안에 거의 다 따라간다.
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        long t = 0L;
        for (int i = 0; i < 30; i++) {
            t += FRAME_MS;
            f.filter(t, 0.2);
        }
        double v = 0.2;
        for (int i = 0; i < 9; i++) {
            t += FRAME_MS;
            v = f.filter(t, 0.8);
        }
        assertTrue("빠른 이동을 따라가야 한다: " + v, v > 0.75);
    }

    @Test
    public void slowDriftIsTrackedWithoutJitter() {
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        long t = 0L;
        double last = 0.5;
        for (int i = 0; i < 120; i++) {
            t += FRAME_MS;
            double v = f.filter(t, 0.5 + i * 0.001);   // 천천히 흐르는 목표
            assertTrue("단조 증가해야 한다", v >= last - 1e-6);
            last = v;
        }
        assertTrue("결국 따라가야 한다: " + last, last > 0.55);
    }

    @Test
    public void lastFrameGapDoesNotBlowUp() {
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        f.filter(0L, 0.5);
        // 5초 쉬었다가 들어온 프레임(dt 상한 200ms)
        double v = f.filter(5000L, 0.52);
        assertTrue("큰 dt 에도 0~1 범위에서 벗어나지 않는다: " + v, v >= 0.5 && v <= 0.52 + 1e-6);
    }

    @Test
    public void resetToStartsFromThatValue() {
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        f.filter(0L, 0.2);
        f.resetTo(0.7);
        assertTrue(f.isInitialized());
        assertEquals(0.7, f.value(), EPS);
        // 0.7 에서 이어서 움직인다(0.2 로 되돌아가지 않는다)
        long t = FRAME_MS;
        double v = 0.7;
        for (int i = 0; i < 20; i++) {
            t += FRAME_MS;
            v = f.filter(t, 0.75);
        }
        assertTrue("이전 값으로 튀면 안 된다: " + v, v > 0.7);
    }

    @Test
    public void nanKeepsPreviousOutput() {
        OneEuroFilter f = new OneEuroFilter(0.30, 7.0);
        f.filter(0L, 0.42);
        assertEquals(0.42, f.filter(FRAME_MS, Double.NaN), EPS);
    }

    @Test
    public void alphaIsBoundedByCutoff() {
        assertTrue(OneEuroFilter.alpha(0.3, 0.033) < OneEuroFilter.alpha(3.0, 0.033));
        assertTrue(OneEuroFilter.alpha(0.3, 0.033) > 0.0);
        assertTrue(OneEuroFilter.alpha(50.0, 0.033) <= 1.0);
        // 컷오프가 낮을수록 더 굼뜨다
        assertEquals(0.06, OneEuroFilter.alpha(0.3, 0.033), 0.02);
    }
}
