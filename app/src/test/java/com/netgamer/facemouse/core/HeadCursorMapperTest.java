package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 고개 각도 → 화면 좌표 변환, 영점 보정, 클램핑. */
public class HeadCursorMapperTest {

    private static final double EPS = 1e-9;

    @Test
    public void zeroPointMapsToCenter() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(3.0, -5.0);
        assertTrue(m.isCalibrated());
        assertEquals(0.5, m.cursorX(3.0, 1.0, false), EPS);
        assertEquals(0.5, m.cursorY(-5.0, 1.0, false), EPS);
    }

    @Test
    public void uncalibratedUsesZeroAsReference() {
        HeadCursorMapper m = new HeadCursorMapper();
        assertFalse(m.isCalibrated());
        assertEquals(0.5, m.cursorX(0.0, 1.0, false), EPS);
    }

    @Test
    public void yawMovesHorizontallyAndReachesBothEdges() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        // 영점에서 +20도(기본 FULL_SCALE) → 오른쪽 끝
        assertEquals(1.0, m.cursorX(HeadCursorMapper.FULL_SCALE_YAW_DEG, 1.0, false), EPS);
        // -20도 → 왼쪽 끝
        assertEquals(0.0, m.cursorX(-HeadCursorMapper.FULL_SCALE_YAW_DEG, 1.0, false), EPS);
        // 절반이면 3/4 지점
        assertEquals(0.75, m.cursorX(HeadCursorMapper.FULL_SCALE_YAW_DEG / 2.0, 1.0, false), EPS);
    }

    @Test
    public void pitchUpMovesCursorUpByDefault() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        double up = m.cursorY(HeadCursorMapper.FULL_SCALE_PITCH_DEG, 1.0, false);
        double down = m.cursorY(-HeadCursorMapper.FULL_SCALE_PITCH_DEG, 1.0, false);
        assertEquals("고개를 들면 화면 위(0)", 0.0, up, EPS);
        assertEquals("고개를 숙이면 화면 아래(1)", 1.0, down, EPS);
        // 상하 반전 옵션
        assertEquals(1.0, m.cursorY(HeadCursorMapper.FULL_SCALE_PITCH_DEG, 1.0, true), EPS);
    }

    @Test
    public void mirrorFlipsHorizontalOnly() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        double normal = m.cursorX(6.0, 1.0, false);
        double mirrored = m.cursorX(6.0, 1.0, true);
        assertEquals(0.5 + (normal - 0.5) * -1.0, mirrored, EPS);
        assertTrue(normal > 0.5);
        assertTrue(mirrored < 0.5);
    }

    @Test
    public void extremeAnglesAreClampedToScreen() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        assertEquals(1.0, m.cursorX(90.0, 4.0, false), EPS);
        assertEquals(0.0, m.cursorX(-90.0, 4.0, false), EPS);
        assertEquals(0.0, m.cursorY(90.0, 4.0, false), EPS);
        assertEquals(1.0, m.cursorY(-90.0, 4.0, false), EPS);
        // 아주 큰 각도/감도에서도 0~1 밖으로 나가지 않는다
        for (double angle = -180.0; angle <= 180.0; angle += 3.0) {
            for (double s = 0.15; s <= 4.0; s += 0.35) {
                double x = m.cursorX(angle, s, false);
                double y = m.cursorY(angle, s, false);
                assertTrue(x >= 0.0 && x <= 1.0);
                assertTrue(y >= 0.0 && y <= 1.0);
            }
        }
    }

    @Test
    public void sensitivityScalesMovement() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        double low = m.cursorX(5.0, 0.5, false);
        double mid = m.cursorX(5.0, 1.0, false);
        double high = m.cursorX(5.0, 2.0, false);
        assertTrue(low < mid);
        assertTrue(mid < high);
        // 감도 2배면 중앙에서 벗어난 거리도 2배
        assertEquals((mid - 0.5) * 2.0, high - 0.5, 1e-9);
    }

    @Test
    public void sensitivityIsClampedToSafeRange() {
        assertEquals(1.0, HeadCursorMapper.clampSensitivity(Double.NaN), EPS);
        assertEquals(4.0, HeadCursorMapper.clampSensitivity(1e9), EPS);
        assertEquals(0.15, HeadCursorMapper.clampSensitivity(0.0001), EPS);
        assertEquals(4.0, HeadCursorMapper.clampSensitivity(100.0), EPS);
        assertEquals(0.15, HeadCursorMapper.clampSensitivity(-100.0), EPS);
    }

    @Test
    public void invalidAnglesFallBackToCenter() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(0.0, 0.0);
        assertEquals(0.5, m.cursorX(Double.NaN, 1.0, false), EPS);
        assertEquals(0.5, m.cursorX(Double.POSITIVE_INFINITY, 1.0, false), EPS);
        assertEquals(0.5, m.cursorY(Double.NaN, 1.0, false), EPS);
        // 잘못된 full scale 도 중앙
        assertEquals(0.5, HeadCursorMapper.axis(10.0, 0.0, 0.0, 1.0, false), EPS);
        assertEquals(0.5, HeadCursorMapper.axis(10.0, 0.0, -5.0, 1.0, false), EPS);
    }

    @Test
    public void calibrationRejectsInvalidSamples() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.addCalibrationSample(Double.NaN, 1.0);
        assertEquals(0, m.getCalibrationSampleCount());
        m.calibrate(Double.NaN, 3.0);
        assertFalse(m.isCalibrated());
    }

    @Test
    public void averageCalibrationUsesAllSamples() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.beginCalibration();
        assertFalse(m.isCalibrated());
        m.addCalibrationSample(2.0, -4.0);
        m.addCalibrationSample(4.0, -2.0);
        m.addCalibrationSample(6.0, -6.0);
        assertEquals(3, m.getCalibrationSampleCount());
        assertTrue(m.finishCalibration());
        assertTrue(m.isCalibrated());
        assertEquals(4.0, m.getZeroYaw(), EPS);
        assertEquals(-4.0, m.getZeroPitch(), EPS);
        assertEquals(0.5, m.cursorX(4.0, 1.0, false), EPS);
        assertEquals(0.5, m.cursorY(-4.0, 1.0, false), EPS);
        // 영점 확정 후 표본은 비워진다
        assertEquals(0, m.getCalibrationSampleCount());
    }

    @Test
    public void finishWithoutSamplesFails() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.beginCalibration();
        assertFalse(m.finishCalibration());
        assertFalse(m.isCalibrated());
    }

    @Test
    public void resetCalibrationForgetsZero() {
        HeadCursorMapper m = new HeadCursorMapper();
        m.calibrate(10.0, 10.0);
        m.resetCalibration();
        assertFalse(m.isCalibrated());
        assertEquals(0.5, m.cursorX(0.0, 1.0, false), EPS);
    }
}
