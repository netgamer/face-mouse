package com.netgamer.facemouse.core;

/**
 * 고개 각도 → (중앙값 프리필터) → 영점 보정 → (One-Euro 스무딩) → 화면 좌표(0~1) 까지
 * 한 번에 처리하는 파이프라인.
 *
 * 화면 오버레이(접근성 서비스)와 앱 안의 테스트 영역이 "같은 커서 위치"를 보도록
 * 두 곳에서 이 파이프라인 하나를 공유한다.
 *
 * 떨림을 없애는 3단 방어:
 *   1) {@link MedianFilter} (5프레임 중앙값) — 한 프레임짜리 스파이크 제거
 *   2) {@link OneEuroFilter} — 정지 상태에서는 컷오프를 0.3Hz 근처로 낮춰 바위처럼 고정,
 *      고개를 의도적으로 돌릴 때만 컷오프를 올려 빠르게 따라감
 *   3) 히스테리시스 데드존 — 정지 상태에서 화면의 1.2%(0.012) 이상 움직여야 커서가 출발하고,
 *      목표에 붙으면(0.006 이내) 정확히 그 자리에 멈춘다. 그래서 고개를 가만히 두면
 *      커서는 단 1픽셀도 움직이지 않는다.
 *
 * 시작할 때 자동 영점: 처음 몇 프레임(기본 8프레임)의 고개 각도를 평균 내어 영점으로 잡는다.
 * 그동안 커서는 화면 중앙에 둔다(사용자가 자세를 잡는 순간에 커서가 튀지 않게).
 */
public final class CursorPipeline {

    /** 자동 영점에 쓰는 프레임 수. */
    public static final int AUTO_CALIBRATION_FRAMES = 8;

    /** 정지 상태에서 커서가 움직이기 시작하는 최소 이동량(화면 비율). 기본 화면 폭의 1.2%. */
    public static final double MOVE_START_DEAD_ZONE = 0.012;

    /** 움직이던 커서가 목표에 붙어 멈추는 기준(히스테리시스: 시작 기준보다 작다). */
    public static final double MOVE_STOP_DEAD_ZONE = 0.006;

    /** "떨림 방지" 슬라이더 기본값. 이 값에서 minCutoff 가 정확히 0.30Hz 다. */
    public static final double DEFAULT_SMOOTHING = 0.55;

    /** 기본(떨림 방지 0.55)에서 정지 상태의 One-Euro 컷오프(Hz). 낮을수록 단단하다. */
    public static final double DEFAULT_MIN_CUTOFF_HZ = 0.30;

    /** 떨림 방지 최대(1.0)에서의 컷오프 하한. */
    public static final double MIN_CUTOFF_FLOOR_HZ = 0.08;

    /** 떨림 방지 최소(0.0)에서의 컷오프 상한. */
    public static final double MIN_CUTOFF_CEIL_HZ = 3.0;

    /** 속도 계수: 화면 비율/초 당 컷오프 증가량(Hz). 클수록 크게 돌릴 때 빨리 따라간다. */
    public static final double ONE_EURO_BETA = 7.0;

    private final HeadCursorMapper mapper = new HeadCursorMapper();
    private final MedianFilter medianYaw = new MedianFilter(MedianFilter.DEFAULT_WINDOW);
    private final MedianFilter medianPitch = new MedianFilter(MedianFilter.DEFAULT_WINDOW);
    private final OneEuroFilter filterX = new OneEuroFilter(DEFAULT_MIN_CUTOFF_HZ, ONE_EURO_BETA);
    private final OneEuroFilter filterY = new OneEuroFilter(DEFAULT_MIN_CUTOFF_HZ, ONE_EURO_BETA);

    private boolean movingX;
    private boolean movingY;

    private double lastX = 0.5;
    private double lastY = 0.5;
    private long lastFrameMs = -1L;

    public boolean isCalibrated() {
        return mapper.isCalibrated();
    }

    public double getZeroYaw() {
        return mapper.getZeroYaw();
    }

    public double getZeroPitch() {
        return mapper.getZeroPitch();
    }

    public double x() {
        return lastX;
    }

    public double y() {
        return lastY;
    }

    /** 지금 커서가 히스테리시스 데드존에 멈춰 있는지(디버그·테스트용). */
    public boolean isHolding() {
        return !movingX && !movingY;
    }

    /** [영점] 버튼: 지금 자세를 즉시 영점으로 잡고 커서를 중앙으로 되돌린다. */
    public void calibrateNow(double yaw, double pitch) {
        mapper.calibrate(yaw, pitch);
        resetFilters(0.5);
    }

    /** 자동 영점을 처음부터 다시 한다(다음 프레임들로 평균). */
    public void requestAutoCalibration() {
        mapper.beginCalibration();
        medianYaw.reset();
        medianPitch.reset();
        resetFilters(0.5);
    }

    /**
     * 얼굴을 놓친 프레임이 들어왔을 때. 중앙값 창을 비워, 자세가 바뀐 채 돌아와도
     * 예전 각도와 섞이지 않게 한다(커서 위치와 영점은 그대로 둔다).
     */
    public void notifyFaceLost() {
        medianYaw.reset();
        medianPitch.reset();
        movingX = false;
        movingY = false;
    }

    /**
     * 프레임 하나를 반영하고 커서 위치를 돌려준다. 결과는 {x, y} 이며 항상 0~1.
     * 같은 시각의 프레임이 두 번 들어오면(오버레이와 앱 테스트 영역이 각자 호출) 무시한다.
     */
    public double[] update(double yaw, double pitch, CursorSettings settings, long frameMs) {
        if (frameMs == lastFrameMs) {
            return new double[]{lastX, lastY};
        }
        lastFrameMs = frameMs;

        // 1) 스파이크 제거
        double cleanYaw = medianYaw.apply(yaw);
        double cleanPitch = medianPitch.apply(pitch);

        if (!mapper.isCalibrated()) {
            int n = mapper.addCalibrationSample(cleanYaw, cleanPitch);
            lastX = 0.5;
            lastY = 0.5;
            if (n >= AUTO_CALIBRATION_FRAMES) {
                mapper.finishCalibration();
                resetFilters(0.5);
            }
            return new double[]{lastX, lastY};
        }

        // 2) 떨림 방지 슬라이더 → 정지 상태 컷오프
        double cutoff = minCutoffFor(settings.smoothing);
        filterX.setMinCutoff(cutoff);
        filterY.setMinCutoff(cutoff);

        double targetX = mapper.cursorX(cleanYaw, settings.sensitivity, settings.mirrorX);
        double targetY = mapper.cursorY(cleanPitch, settings.sensitivity, settings.flipY);

        // 3) One-Euro + 히스테리시스 데드존
        lastX = stabilizeX(targetX, frameMs);
        lastY = stabilizeY(targetY, frameMs);
        return new double[]{lastX, lastY};
    }

    /** 떨림 방지(0~1) → 정지 상태 컷오프(Hz). 기본 0.55 에서 0.30Hz. */
    public static double minCutoffFor(double smoothing01) {
        double s = SmoothingFilter.clamp01(smoothing01);
        double hz = DEFAULT_MIN_CUTOFF_HZ * Math.pow(10.0, (DEFAULT_SMOOTHING - s) * 1.8);
        if (Double.isNaN(hz)) {
            return DEFAULT_MIN_CUTOFF_HZ;
        }
        return Math.max(MIN_CUTOFF_FLOOR_HZ, Math.min(MIN_CUTOFF_CEIL_HZ, hz));
    }

    private double stabilizeX(double target, long frameMs) {
        double filtered = filterX.filter(frameMs, target);
        if (!movingX) {
            if (Math.abs(filtered - lastX) < MOVE_START_DEAD_ZONE) {
                // 고개가 가만히 있다: 커서 완전 고정(1픽셀도 움직이지 않는다)
                return lastX;
            }
            movingX = true;
            filterX.resetTo(lastX);
            return lastX;
        }
        if (Math.abs(target - filtered) <= MOVE_STOP_DEAD_ZONE) {
            movingX = false;
            return SmoothingFilter.clamp01(target);
        }
        return SmoothingFilter.clamp01(filtered);
    }

    private double stabilizeY(double target, long frameMs) {
        double filtered = filterY.filter(frameMs, target);
        if (!movingY) {
            if (Math.abs(filtered - lastY) < MOVE_START_DEAD_ZONE) {
                return lastY;
            }
            movingY = true;
            filterY.resetTo(lastY);
            return lastY;
        }
        if (Math.abs(target - filtered) <= MOVE_STOP_DEAD_ZONE) {
            movingY = false;
            return SmoothingFilter.clamp01(target);
        }
        return SmoothingFilter.clamp01(filtered);
    }

    private void resetFilters(double value) {
        filterX.resetTo(value);
        filterY.resetTo(value);
        movingX = false;
        movingY = false;
        lastX = value;
        lastY = value;
    }
}
