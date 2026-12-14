package com.netgamer.facemouse.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 입 벌렸다 닫기 판정(v3).
 *
 * 지현님 요청: "얼굴을 움직이기만 하는데도 자꾸 클릭이 된다" → 고개를 돌려도 클릭이 나면 안 되고,
 * "입을 벌렸다가 닫는 동작" 으로만 클릭 1회가 나야 한다.
 *
 * 시나리오: 다문 상태(0.02) → 입 벌림(0.09) 150ms → 다뭄(0.02) = 클릭 1회.
 * 1프레임 스파이크·하품(2.5초)·쿨다운·윤곽선 없음까지 전부 확인한다.
 */
public class MouthClickDetectorTest {

    /** 카메라 프레임 간격(30fps). */
    private static final long FRAME = 33L;

    private static MouthClickDetector base() {
        return new MouthClickDetector(new MouthClickDetector.Config());
    }

    private static MouthClickDetector.Result at(MouthClickDetector d, long t, double ratio) {
        return d.onFrame(t, ratio, true);
    }

    /** 다문 상태 4프레임으로 감지 준비(armed)를 만든다. */
    private static void arm(MouthClickDetector d, long startMs) {
        for (int i = 0; i < 4; i++) {
            at(d, startMs + i * FRAME, 0.02);
        }
        assertTrue("다문 3프레임이면 감지 준비가 돼야 한다", d.isArmed());
    }

    /** ratio 를 durationMs 동안 프레임으로 먹이고 결과를 모은다. */
    private static java.util.List<MouthClickDetector.Result> feed(
            MouthClickDetector d, long startMs, double ratio, long durationMs) {
        java.util.List<MouthClickDetector.Result> out = new java.util.ArrayList<>();
        for (long t = 0; t <= durationMs; t += FRAME) {
            out.add(at(d, startMs + t, ratio));
        }
        return out;
    }

    private static int countClicks(java.util.List<MouthClickDetector.Result> results) {
        int n = 0;
        for (MouthClickDetector.Result r : results) {
            if (r == MouthClickDetector.Result.CLICK) {
                n++;
            }
        }
        return n;
    }

    /*--------------------------------------------------------------------------------*/
    /* 기본: 다문 상태 → 벌림 150ms → 다뭄 = 클릭 1회                                    */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void openThenCloseClicksExactlyOnce() {
        MouthClickDetector d = base();
        arm(d, 0L);

        java.util.List<MouthClickDetector.Result> open = feed(d, 200L, 0.09, 150L);
        assertEquals("벌리는 동안에는 클릭이 없어야 한다", 0, countClicks(open));
        assertTrue(d.isOpen());

        MouthClickDetector.Result close = at(d, 400L, 0.02);
        assertEquals(MouthClickDetector.Result.CLICK, close);
        assertEquals(1, d.getClickCount());
        assertTrue("입 벌린 시간이 기록돼야 한다: " + d.getLastOpenMs(), d.getLastOpenMs() >= 100L);
    }

    @Test
    public void needsThreeClosedFramesBeforeDetecting() {
        MouthClickDetector d = base();
        at(d, 0L, 0.02);
        at(d, 33L, 0.02);
        assertFalse("2프레임만으로는 감지 준비가 되면 안 된다", d.isArmed());
        at(d, 66L, 0.02);
        assertTrue(d.isArmed());
    }

    /*--------------------------------------------------------------------------------*/
    /* 오클릭 방지: 고개만 움직임 / 1프레임 튐 / 하품 / 쿨다운                          */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void headTurningNoiseNeverClicks() {
        // 고개를 좌우·상하로 돌리면 윤곽선이 조금 흔들린다(0.005~0.034). 이걸로는 절대 클릭 금지.
        MouthClickDetector d = base();
        arm(d, 0L);
        long t = 200L;
        for (int i = 0; i < 600; i++) { // 30fps 로 20초
            double ratio = 0.005 + (i % 7) * 0.0048; // 0.005 ~ 0.0338
            assertEquals("고개 흔들림으로 클릭이 나면 안 된다 (i=" + i + ")",
                    MouthClickDetector.Result.NONE, at(d, t, ratio));
            t += FRAME;
        }
        assertEquals(0, d.getClickCount());
        assertTrue(d.isArmed());
    }

    @Test
    public void singleFrameSpikeIsIgnored() {
        MouthClickDetector d = base();
        arm(d, 0L);

        at(d, 200L, 0.09);                 // 한 프레임만 튐
        MouthClickDetector.Result closed = at(d, 233L, 0.02);
        assertEquals(MouthClickDetector.Result.TOO_SHORT, closed);
        assertEquals(0, d.getClickCount());
        assertFalse(d.isOpen());
    }

    @Test
    public void briefOpenUnderHundredMsIsTooShort() {
        MouthClickDetector d = base();
        arm(d, 0L);

        at(d, 200L, 0.09);
        at(d, 233L, 0.09);                 // 33ms 만 유지
        assertEquals(MouthClickDetector.Result.TOO_SHORT, at(d, 260L, 0.02));
        assertEquals(0, d.getClickCount());
    }

    @Test
    public void yawnLongerThanTwoSecondsIsIgnored() {
        MouthClickDetector d = base();
        arm(d, 0L);

        java.util.List<MouthClickDetector.Result> open = feed(d, 200L, 0.12, 2500L);
        boolean sawTooLong = open.contains(MouthClickDetector.Result.TOO_LONG);
        assertEquals("2.5초 벌림은 무시해야 한다", 0, countClicks(open));
        assertTrue("하품으로 판정돼야 한다", sawTooLong);

        // 다문 뒤에는 다시 정상적으로 클릭된다
        assertEquals(MouthClickDetector.Result.NONE, at(d, 2800L, 0.02));
        arm(d, 2800L);
        feed(d, 3000L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 3200L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void cooldownBlocksSecondClickThenAllowsIt() {
        MouthClickDetector d = base();
        arm(d, 0L);
        feed(d, 200L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 400L, 0.02));

        // 쿨다운(700ms) 동안에는 입을 다물어도 감지 준비가 되지 않는다
        for (long t = 430L; t <= 650L; t += FRAME) {
            assertEquals(MouthClickDetector.Result.NONE, at(d, t, 0.02));
        }
        assertFalse("쿨다운 중에는 준비 상태가 아니어야 한다", d.isArmed());

        // 쿨다운 중에 벌렸다 닫아도 클릭 없음
        feed(d, 700L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.NONE, at(d, 880L, 0.02));
        assertEquals(1, d.getClickCount());

        // 쿨다운이 끝난 뒤 다문 프레임 3개 → 준비 → 정상 클릭
        at(d, 1120L, 0.02);
        at(d, 1153L, 0.02);
        at(d, 1186L, 0.02);
        assertTrue(d.isArmed());
        feed(d, 1250L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 1450L, 0.02));
        assertEquals(2, d.getClickCount());
    }

    /*--------------------------------------------------------------------------------*/
    /* 임계값 히스테리시스 / 설정 슬라이더                                              */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void valueBetweenCloseAndOpenThresholdKeepsMouthOpen() {
        // 0.045 ~ 0.075 사이(0.06)에서 흔들려도 "닫힘" 으로 보지 않는다 → 클릭 없음
        MouthClickDetector d = base();
        arm(d, 0L);
        at(d, 200L, 0.09);
        assertTrue(d.isOpen());

        feed(d, 233L, 0.06, 300L);
        assertEquals(0, d.getClickCount());
        assertTrue(d.isOpen());

        assertEquals(MouthClickDetector.Result.CLICK, at(d, 600L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void higherOpenThresholdNeedsWiderMouth() {
        MouthClickDetector.Config cfg = new MouthClickDetector.Config().withOpenThreshold(0.12);
        MouthClickDetector d = new MouthClickDetector(cfg);
        arm(d, 0L);

        // 0.09 는 새 기준(0.12)보다 작다 → 열림이 아니다
        feed(d, 200L, 0.09, 300L);
        assertFalse(d.isOpen());
        assertEquals(MouthClickDetector.Result.NONE, at(d, 600L, 0.02));
        assertEquals(0, d.getClickCount());

        // 0.13 이면 열림 → 닫으면 클릭
        arm(d, 700L);
        feed(d, 900L, 0.13, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 1100L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void lowerOpenThresholdClicksWithSlightOpen() {
        MouthClickDetector.Config cfg = new MouthClickDetector.Config().withOpenThreshold(0.05);
        MouthClickDetector d = new MouthClickDetector(cfg);
        arm(d, 0L);

        feed(d, 200L, 0.055, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 400L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void openThresholdIsClampedToSliderRange() {
        MouthClickDetector.Config cfg = new MouthClickDetector.Config();
        cfg.withOpenThreshold(0.9);
        assertTrue(cfg.openThreshold <= 0.30);
        cfg.withOpenThreshold(-1.0);
        assertTrue(cfg.openThreshold >= 0.02);
    }

    /*--------------------------------------------------------------------------------*/
    /* 윤곽선 없음 / 얼굴 놓침 / 처음부터 입을 벌린 경우                                 */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void framesWithoutContourAreSkipped() {
        MouthClickDetector d = base();
        arm(d, 0L);
        at(d, 200L, 0.09);
        at(d, 233L, 0.09);

        // 윤곽선이 없던 프레임들(0.4초)은 건너뛰고, 상태는 유지된다
        for (int i = 0; i < 10; i++) {
            assertEquals(MouthClickDetector.Result.NONE,
                    d.onFrame(260L + i * 40L, MouthOpenCalculator.INVALID, true));
        }
        assertTrue("윤곽선이 잠깐 없어도 열림 상태는 유지", d.isOpen());

        assertEquals(MouthClickDetector.Result.CLICK, at(d, 700L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void contoursMissingForLongTimeResetsDetection() {
        MouthClickDetector d = base();
        arm(d, 0L);
        at(d, 200L, 0.09);
        at(d, 233L, 0.09);

        for (int i = 0; i < 40; i++) {
            d.onFrame(260L + i * 40L, MouthOpenCalculator.INVALID, true); // 1.6초
        }
        assertFalse("1초 넘게 윤곽선이 없으면 판정을 버려야 한다", d.isOpen());
        assertEquals(MouthClickDetector.Result.NONE, at(d, 2000L, 0.02));
        assertEquals(0, d.getClickCount());
    }

    @Test
    public void faceLostResetsDetection() {
        MouthClickDetector d = base();
        arm(d, 0L);
        at(d, 200L, 0.09);
        at(d, 233L, 0.09);

        assertEquals(MouthClickDetector.Result.NONE, d.onFrame(260L, 0.09, false));
        assertFalse(d.isOpen());

        // 얼굴이 돌아와 다문 1프레임 → 아직 준비 안 됨 → 바로 벌렸다 닫아도 클릭 없음
        at(d, 300L, 0.02);
        feed(d, 400L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.NONE, at(d, 600L, 0.02));
        assertEquals(0, d.getClickCount());
    }

    @Test
    public void alreadyOpenMouthBeforeArmingDoesNotClick() {
        // 앱을 켤 때 입이 벌어져 있어도, 다물었다는 확인(3프레임) 전에는 클릭하지 않는다.
        MouthClickDetector d = base();
        feed(d, 0L, 0.12, 400L);
        assertFalse(d.isArmed());
        assertEquals(0, d.getClickCount());

        // 입을 다물면 그때부터 준비 → 이후 정상 동작
        arm(d, 500L);
        feed(d, 700L, 0.09, 150L);
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 900L, 0.02));
        assertEquals(1, d.getClickCount());
    }

    @Test
    public void negativeRatioIsIgnoredNotTreatedAsClosed() {
        MouthClickDetector d = base();
        arm(d, 0L);
        // 음수(-1)는 "정보 없음" 이다. 다문 것으로 처리하면 안 된다.
        for (int i = 0; i < 5; i++) {
            assertEquals(MouthClickDetector.Result.NONE, d.onFrame(200L + i * 33L, -1.0, true));
        }
        assertEquals(0, d.getClickCount());
    }

    @Test
    public void resetClearsState() {
        MouthClickDetector d = base();
        arm(d, 0L);
        feed(d, 200L, 0.09, 150L);
        at(d, 400L, 0.02);
        assertEquals(1, d.getClickCount());

        d.reset();
        assertEquals(0, d.getClickCount());
        assertFalse(d.isArmed());
        assertFalse(d.isOpen());
        assertEquals(-1L, d.getLastOpenMs());
    }

    @Test
    public void repeatedClicksNeedSeparateGestures() {
        MouthClickDetector d = base();
        long t = 0L;
        arm(d, t);
        t = 200L;
        int expected = 0;

        for (int n = 1; n <= 3; n++) {
            feed(d, t, 0.09, 150L);
            t += 200L;
            assertEquals(MouthClickDetector.Result.CLICK, at(d, t, 0.02));
            expected = n;
            assertEquals(expected, d.getClickCount());
            // 쿨다운 + 다시 다문 확인
            t += 900L;
            arm(d, t);
            t += 200L;
        }
    }

    /*--------------------------------------------------------------------------------*/
    /* 느린 프레임(윤곽선 모드는 1초에 10~15장일 수 있다)                                */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void slowFramesSingleSpikeStillIgnored() {
        // 66ms 간격(15fps)이면 1프레임만 튀어도 150ms 가 지나 버린다.
        // 시간만 보면 클릭이 될 수 있으므로 "2프레임 이상" 조건이 막아 줘야 한다.
        MouthClickDetector d = base();
        for (int i = 0; i < 4; i++) {
            at(d, i * 66L, 0.02);
        }
        assertTrue(d.isArmed());

        at(d, 400L, 0.10);                 // 1프레임 스파이크
        assertEquals(MouthClickDetector.Result.TOO_SHORT, at(d, 550L, 0.02));
        assertEquals(0, d.getClickCount());
    }

    @Test
    public void slowFramesRealOpenClicks() {
        MouthClickDetector d = base();
        for (int i = 0; i < 4; i++) {
            at(d, i * 66L, 0.02);
        }
        at(d, 400L, 0.10);
        at(d, 466L, 0.10);                 // 두 프레임 벌림 = 의도된 동작
        assertEquals(MouthClickDetector.Result.CLICK, at(d, 600L, 0.02));
        assertEquals(1, d.getClickCount());
    }
}
