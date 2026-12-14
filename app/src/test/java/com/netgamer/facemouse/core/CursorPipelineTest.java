package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 파이프라인: 중앙값 → 영점 → One-Euro → 히스테리시스 데드존 → 클램핑.
 * v2 의 핵심 요구 "고개를 가만히 두면 커서가 전혀 움직이지 않는다" 를 여기서 검증한다.
 */
public class CursorPipelineTest {

    private static final double EPS = 1e-9;
    private static final long FRAME_MS = 33L;

    /** yaw/pitch 를 frames 번 넣고 마지막 x 를 돌려준다. */
    private static double feed(CursorPipeline p, CursorSettings s, double yaw, double pitch,
                               int frames, long t0) {
        double x = p.x();
        long t = t0;
        for (int i = 0; i < frames; i++) {
            t += FRAME_MS;
            x = p.update(yaw, pitch, s, t)[0];
        }
        return x;
    }

    @Test
    public void startsAtCenterUntilCalibrated() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings();
        assertFalse(p.isCalibrated());
        double[] xy = p.update(12.0, 8.0, s, 1L);
        assertEquals(0.5, xy[0], EPS);
        assertEquals(0.5, xy[1], EPS);
        assertEquals(0.5, p.x(), EPS);
        assertEquals(0.5, p.y(), EPS);
    }

    @Test
    public void autoCalibrationAveragesFirstFrames() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.55, false, false);
        for (int i = 0; i < CursorPipeline.AUTO_CALIBRATION_FRAMES - 1; i++) {
            p.update(4.0, -2.0, s, (i + 1) * FRAME_MS);
            assertFalse("표본이 모자라면 아직 보정 전", p.isCalibrated());
        }
        p.update(4.0, -2.0, s, 100 * FRAME_MS);
        assertTrue(p.isCalibrated());
        assertEquals(4.0, p.getZeroYaw(), EPS);
        assertEquals(-2.0, p.getZeroPitch(), EPS);
    }

    @Test
    public void singleFrameSpikeDoesNotShiftTheZero() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings();
        // 8프레임 중 한 번 30도로 튀어도 중앙값이 그 프레임을 걸러 영점은 흔들리지 않는다
        for (int i = 0; i < 8; i++) {
            double yaw = (i == 4) ? 30.0 : 2.0;
            p.update(yaw, 0.0, s, (i + 1) * FRAME_MS);
        }
        assertTrue(p.isCalibrated());
        assertEquals(2.0, p.getZeroYaw(), EPS);
    }

    @Test
    public void cursorFollowsHeadAndStaysInBounds() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.0, false, false);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 10, 0L);

        // 영점에서 FULL_SCALE 의 절반 → 3/4 지점
        double half = HeadCursorMapper.FULL_SCALE_YAW_DEG / 2.0;
        assertEquals(0.75, feed(p, s, half, 0.0, 60, 1000L), 0.002);

        // 아주 크게 돌려도 화면 밖으로 나가지 않고 끝에서 멈춘다
        long t = 5000L;
        for (int i = 0; i < 200; i++) {
            t += FRAME_MS;
            double[] xy = p.update(80.0, -60.0, s, t);
            assertTrue(xy[0] >= 0.0 && xy[0] <= 1.0);
            assertTrue(xy[1] >= 0.0 && xy[1] <= 1.0);
        }
        assertEquals(1.0, p.x(), EPS);
        assertEquals(1.0, p.y(), EPS);
    }

    /** v1 의 "부들부들" 재현 조건: 고개를 가만히 두었는데 커서가 떨리면 안 된다. */
    @Test
    public void stillHeadNeverMovesTheCursorAtAll() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings();   // 기본 감도·떨림 방지
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 20, 0L);
        assertEquals(0.5, p.x(), EPS);

        long t = 1000L;
        for (int i = 0; i < 300; i++) {
            t += FRAME_MS;
            double noise = (i % 2 == 0) ? 0.5 : -0.5;       // 검출 잡음 ±0.5도
            if (i % 37 == 0) {
                noise = 2.5;                                 // 가끔 튀는 스파이크
            }
            double[] xy = p.update(noise, noise * 0.5, s, t);
            assertEquals("가만히 있는데 커서가 움직였다 (프레임 " + i + ")", 0.5, xy[0], EPS);
            assertEquals("가만히 있는데 커서가 움직였다 (프레임 " + i + ")", 0.5, xy[1], EPS);
        }
        assertTrue(p.isHolding());
    }

    @Test
    public void noiseNeverMovesCursorEvenWithNoSmoothing() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.0, false, false);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 10, 0L);
        long t = 1000L;
        for (int i = 0; i < 120; i++) {
            t += FRAME_MS;
            double noise = (i % 2 == 0) ? 0.35 : -0.35;
            assertEquals(0.5, p.update(noise, noise, s, t)[0], EPS);
        }
    }

    @Test
    public void deadZoneIsHysteretic() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.55, false, false);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 10, 0L);

        // 데드존(0.012)보다 작은 움직임: 화면 0.8% → 커서는 그대로
        double small = 0.008 * 2.0 * HeadCursorMapper.FULL_SCALE_YAW_DEG;
        feed(p, s, small, 0.0, 60, 1000L);
        assertEquals(0.5, p.x(), 1e-6);

        // 확실히 큰 움직임(화면 2.5%)은 따라간다
        double big = 0.025 * 2.0 * HeadCursorMapper.FULL_SCALE_YAW_DEG;
        assertEquals(0.525, feed(p, s, big, 0.0, 80, 4000L), 0.002);
    }

    @Test
    public void deliberateHeadTurnIsFollowedQuickly() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings();   // 기본 떨림 방지
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 10, 0L);
        // 12도(화면 25%)를 0.2초(6프레임) 만에 20% 이상, 0.4초 안에 끝까지 따라가야 한다
        double x = feed(p, s, 12.0, 0.0, 6, 1000L);
        assertTrue("의도적 회전은 빨리 따라가야 한다: " + x, x > 0.72);
        assertEquals(0.75, feed(p, s, 12.0, 0.0, 14, 2000L), 0.002);
    }

    @Test
    public void zeroButtonRecentersInstantly() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.9, false, false);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 15.0, 10.0, 50, 0L);
        assertTrue(p.x() > 0.5);
        // 사용자가 고개를 돌린 자세에서 [영점] → 그 자세가 새 중심
        p.calibrateNow(15.0, 10.0);
        assertEquals(0.5, p.x(), EPS);
        assertEquals(0.5, p.y(), EPS);
        double[] xy = p.update(15.0, 10.0, s, 5000L);
        assertEquals(0.5, xy[0], EPS);
        assertEquals(0.5, xy[1], EPS);
    }

    @Test
    public void duplicateFrameIsIgnored() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.55, false, false);
        p.calibrateNow(0.0, 0.0);
        p.update(0.0, 0.0, s, 10L);
        double first = p.update(20.0, 0.0, s, 11L)[0];
        double again = p.update(20.0, 0.0, s, 11L)[0];
        assertEquals(first, again, EPS);
        assertEquals(first, p.x(), EPS);
    }

    @Test
    public void mirrorAndFlipAreApplied() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.0, true, true);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 0.0, 0.0, 10, 0L);
        double[] xy = p.update(10.0, 10.0, s, 2000L);
        long t = 2000L;
        for (int i = 0; i < 60; i++) {
            t += FRAME_MS;
            xy = p.update(10.0, 10.0, s, t);
        }
        assertTrue("좌우 반전 → 오른쪽으로 돌리면 왼쪽", xy[0] < 0.5);
        assertTrue("상하 반전 → 고개를 들면 아래", xy[1] > 0.5);
    }

    @Test
    public void requestAutoCalibrationRestartsZeroing() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.0, false, false);
        p.calibrateNow(0.0, 0.0);
        p.update(0.0, 0.0, s, 1L);
        p.requestAutoCalibration();
        assertFalse(p.isCalibrated());
        assertEquals(0.5, p.update(7.0, 3.0, s, 2L)[0], EPS);
        for (int i = 0; i < CursorPipeline.AUTO_CALIBRATION_FRAMES; i++) {
            p.update(7.0, 3.0, s, 100 + i * FRAME_MS);
        }
        assertTrue(p.isCalibrated());
        assertEquals(0.5, p.update(7.0, 3.0, s, 9999L)[0], 1e-6);
    }

    @Test
    public void faceLostDropsStaleAngles() {
        CursorPipeline p = new CursorPipeline();
        CursorSettings s = new CursorSettings(1.0, 0.55, false, false);
        p.calibrateNow(0.0, 0.0);
        feed(p, s, 10.0, 0.0, 30, 0L);
        assertTrue(p.x() > 0.6);
        p.notifyFaceLost();
        // 자세가 바뀐 채 돌아와도(0도) 예전 10도 각도가 섞이지 않고 새 자세로 간다
        double x = feed(p, s, 0.0, 0.0, 40, 2000L);
        assertTrue("새 자세로 돌아와야 한다: " + x, x < 0.51);
    }

    @Test
    public void smoothingSliderMapsToLowCutoff() {
        // 기본값(0.55)에서 정지 컷오프는 0.25~0.35Hz
        assertEquals(CursorPipeline.DEFAULT_MIN_CUTOFF_HZ, CursorPipeline.minCutoffFor(0.55), 1e-9);
        assertTrue(CursorPipeline.minCutoffFor(0.55) >= 0.25);
        assertTrue(CursorPipeline.minCutoffFor(0.55) <= 0.35);
        // 슬라이더를 올리면 더 단단해지고(컷오프 낮아짐), 내리면 더 빨라진다
        assertTrue(CursorPipeline.minCutoffFor(0.0) > CursorPipeline.minCutoffFor(0.55));
        assertTrue(CursorPipeline.minCutoffFor(0.55) > CursorPipeline.minCutoffFor(1.0));
        assertTrue(CursorPipeline.minCutoffFor(1.0) >= CursorPipeline.MIN_CUTOFF_FLOOR_HZ);
        assertTrue(CursorPipeline.minCutoffFor(0.0) <= CursorPipeline.MIN_CUTOFF_CEIL_HZ);
        // 범위를 벗어난 입력은 잘린다
        assertEquals(CursorPipeline.minCutoffFor(-3.0), CursorPipeline.minCutoffFor(0.0), EPS);
        assertEquals(CursorPipeline.minCutoffFor(9.0), CursorPipeline.minCutoffFor(1.0), EPS);
    }
}
