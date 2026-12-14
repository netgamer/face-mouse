package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 입술 윤곽선 → 입 벌림 비율 계산.
 *
 * ML Kit 는 윗입술 아래 경계(UPPER_LIP_BOTTOM) 9점, 아랫입술 위 경계(LOWER_LIP_TOP) 9점을
 * 준다. 그 가운데 3점만 쓰고, 얼굴 높이(바운딩 박스)로 나눈 비율이 맞는지 확인한다.
 */
public class MouthOpenCalculatorTest {

    /** 9점짜리 입술 윤곽선을 만든다(가운데 y = centerY, 양 끝은 조금 위로). */
    private static double[] lip(int count, double centerY) {
        double[] ys = new double[count];
        for (int i = 0; i < count; i++) {
            // 가운데에서 멀어질수록 위로 올라가는 자연스러운 입술 모양
            double d = Math.abs(i - (count - 1) / 2.0);
            ys[i] = centerY - d * 0.4;
        }
        return ys;
    }

    @Test
    public void closedMouthGivesSmallRatio() {
        // 입술 간격 2px, 얼굴 높이 200px → 0.01
        double ratio = MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 102.0), 200.0);
        assertEquals(0.01, ratio, 1e-9);
    }

    @Test
    public void openMouthGivesBiggerRatio() {
        // 간격 18px / 240px = 0.075 (기본 기준값)
        double ratio = MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 118.0), 240.0);
        assertEquals(0.075, ratio, 1e-9);
    }

    @Test
    public void sameGestureAtDifferentDistanceGivesSameRatio() {
        // 얼굴이 두 배 가까이(모든 좌표·높이 2배) 와도 비율은 같아야 한다.
        double near = MouthOpenCalculator.ratio(lip(9, 200.0), lip(9, 236.0), 480.0);
        double far = MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 118.0), 240.0);
        assertEquals(far, near, 1e-9);
    }

    @Test
    public void lipCornersDoNotAffectRatio() {
        // 고개를 돌리면 입꼬리 점이 크게 흔들린다. 가운데 3점만 쓰므로 영향이 없어야 한다.
        double[] upper = lip(9, 100.0);
        double[] lower = lip(9, 112.0);
        upper[0] = 40.0;
        upper[8] = 40.0;
        lower[0] = 180.0;
        lower[8] = 180.0;
        double ratio = MouthOpenCalculator.ratio(upper, lower, 200.0);
        assertEquals(12.0 / 200.0, ratio, 1e-9);
    }

    @Test
    public void singleOutlierPointInCenterIsIgnoredByMedian() {
        double[] upper = lip(9, 100.0);
        double[] lower = lip(9, 114.0);
        upper[4] = 60.0; // 가운데 한 점이 위로 튐
        double ratio = MouthOpenCalculator.ratio(upper, lower, 200.0);
        // 중앙값이라 튄 점 하나는 무시되고 가운데 3점의 중앙값(윗 99.6, 아랫 113.6)이 쓰인다.
        assertEquals((113.6 - 99.6) / 200.0, ratio, 1e-9);
    }

    @Test
    public void fivePointContourUsesMiddleThree() {
        double[] upper = {90.0, 95.0, 100.0, 105.0, 110.0};
        double[] lower = {110.0, 112.0, 114.0, 116.0, 118.0};
        double ratio = MouthOpenCalculator.ratio(upper, lower, 200.0);
        assertEquals((114.0 - 100.0) / 200.0, ratio, 1e-9);
    }

    @Test
    public void missingContourIsInvalid() {
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(null, lip(9, 110.0), 200.0), 1e-9);
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(lip(9, 100.0), null, 200.0), 1e-9);
    }

    @Test
    public void tooFewPointsIsInvalid() {
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(new double[]{100.0, 101.0}, lip(9, 110.0), 200.0), 1e-9);
    }

    @Test
    public void badFaceHeightIsInvalid() {
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 110.0), 0.0), 1e-9);
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 110.0), -5.0), 1e-9);
        assertEquals(MouthOpenCalculator.INVALID,
                MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 110.0), Double.NaN), 1e-9);
    }

    @Test
    public void invertedContourIsClampedToZero() {
        // 윤곽선이 뒤집혀 나온 프레임: 음수가 아니라 0(다문 상태)으로.
        double ratio = MouthOpenCalculator.ratio(lip(9, 120.0), lip(9, 100.0), 200.0);
        assertEquals(0.0, ratio, 1e-9);
    }

    @Test
    public void nanPointsAreSkipped() {
        double[] upper = lip(9, 100.0);
        upper[4] = Double.NaN;
        double ratio = MouthOpenCalculator.ratio(upper, lip(9, 114.0), 200.0);
        assertTrue("유효한 점으로 계산해야 한다: " + ratio, ratio > 0.0 && ratio < 0.2);
    }

    @Test
    public void absurdRatioIsCapped() {
        // 점이 망가져 얼굴 높이보다 큰 간격이 나와도 상한(0.5)을 넘지 않는다.
        double ratio = MouthOpenCalculator.ratio(lip(9, 0.0), lip(9, 400.0), 200.0);
        assertEquals(MouthOpenCalculator.MAX_RATIO, ratio, 1e-9);
    }

    @Test
    public void headRotationKeepsRatioInSameBallpark() {
        // 고개를 20도 돌리면 y 간격이 cos20° ≈ 0.94 로 줄지만, 임계값(0.035~0.075)을
        // 넘나드는 판정에는 영향이 없을 만큼 같은 범위에 남아야 한다.
        double straight = MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 118.0), 240.0);
        double tilted = MouthOpenCalculator.ratio(lip(9, 100.0), lip(9, 100.0 + 18.0 * Math.cos(Math.toRadians(20))), 240.0);
        assertTrue("기울여도 비슷해야 한다: " + tilted, Math.abs(straight - tilted) < 0.01);
    }
}
