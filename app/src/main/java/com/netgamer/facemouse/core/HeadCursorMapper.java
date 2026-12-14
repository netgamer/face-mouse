package com.netgamer.facemouse.core;

/**
 * 고개 각도(ML Kit headEulerAngleY / headEulerAngleX)를 화면 커서 좌표로 바꾼다.
 *
 * 화면 좌표는 0.0 ~ 1.0 으로 정규화한다 (0,0 = 왼쪽 위, 1,1 = 오른쪽 아래).
 * 화면 크기·회전과 상관없이 계산되므로 해상도가 달라도 그대로 쓸 수 있다.
 *
 * 영점(calibration): 앱을 켜거나 [영점] 을 누른 순간의 고개 자세를 화면 중앙(0.5, 0.5)으로 둔다.
 * 그 뒤로는 영점에서 벗어난 각도만큼 커서를 움직이므로, 사용자가 어디를 보고 있든
 * "지금 자세 = 화면 가운데" 에서 시작한다.
 *
 *   커서 = 0.5 + (각도 - 영점각도) / FULL_SCALE * 감도 / 2
 *
 * FULL_SCALE 은 "화면 중심에서 가장자리까지 가는 데 필요한 고개 회전 각도"다.
 * 값이 작을수록 작은 움직임에 크게 반응한다(예민함).
 *
 * 순수 자바라 JVM 단위 테스트로 검증한다.
 */
public final class HeadCursorMapper {

    /**
     * 좌우: 영점에서 이 각도(도)만큼 고개를 돌리면 화면 가장자리.
     * 20도는 검출 각도의 잡음(±0.5도)이 화면의 1.2% 이상으로 증폭돼 커서가 떨렸다.
     * 24도로 넓혀 같은 잡음이 화면의 1% 안쪽에 머물게 한다.
     */
    public static final double FULL_SCALE_YAW_DEG = 24.0;
    /** 상하: 영점에서 이 각도(도)만큼 고개를 들거나 숙이면 화면 위/아래 끝. */
    public static final double FULL_SCALE_PITCH_DEG = 18.0;

    private static final double MAX_SENSITIVITY = 4.0;
    private static final double MIN_SENSITIVITY = 0.15;

    private double zeroYaw;
    private double zeroPitch;
    private boolean calibrated;

    private int sampleCount;
    private double sampleSumYaw;
    private double sampleSumPitch;

    public boolean isCalibrated() {
        return calibrated;
    }

    public double getZeroYaw() {
        return zeroYaw;
    }

    public double getZeroPitch() {
        return zeroPitch;
    }

    public int getCalibrationSampleCount() {
        return sampleCount;
    }

    /** 지금 자세를 바로 영점으로 잡는다([영점] 버튼). */
    public void calibrate(double yaw, double pitch) {
        if (!isFinite(yaw) || !isFinite(pitch)) {
            return;
        }
        zeroYaw = yaw;
        zeroPitch = pitch;
        calibrated = true;
        sampleCount = 0;
        sampleSumYaw = 0.0;
        sampleSumPitch = 0.0;
    }

    /** 여러 프레임을 모아 평균으로 영점을 잡기 시작한다(시작할 때 자동 보정). */
    public void beginCalibration() {
        calibrated = false;
        sampleCount = 0;
        sampleSumYaw = 0.0;
        sampleSumPitch = 0.0;
    }

    /** 보정용 표본 하나 추가. 모인 표본 수를 돌려준다. */
    public int addCalibrationSample(double yaw, double pitch) {
        if (!isFinite(yaw) || !isFinite(pitch)) {
            return sampleCount;
        }
        sampleSumYaw += yaw;
        sampleSumPitch += pitch;
        sampleCount++;
        return sampleCount;
    }

    /** 모은 표본의 평균으로 영점 확정. 표본이 없으면 false. */
    public boolean finishCalibration() {
        if (sampleCount <= 0) {
            return false;
        }
        zeroYaw = sampleSumYaw / sampleCount;
        zeroPitch = sampleSumPitch / sampleCount;
        calibrated = true;
        sampleCount = 0;
        sampleSumYaw = 0.0;
        sampleSumPitch = 0.0;
        return true;
    }

    public void resetCalibration() {
        calibrated = false;
        sampleCount = 0;
        sampleSumYaw = 0.0;
        sampleSumPitch = 0.0;
        zeroYaw = 0.0;
        zeroPitch = 0.0;
    }

    /**
     * 좌우 커서 위치(0~1).
     *
     * @param yaw        현재 headEulerAngleY (도)
     * @param sensitivity 감도 배율(1.0 = 기본)
     * @param mirror     true 면 좌우를 뒤집는다(카메라/사용자 환경에 따라)
     */
    public double cursorX(double yaw, double sensitivity, boolean mirror) {
        return axis(yaw, zeroYaw, FULL_SCALE_YAW_DEG, sensitivity, mirror);
    }

    /**
     * 상하 커서 위치(0~1).
     *
     * ML Kit 의 headEulerAngleX 는 고개를 들면 커지는 값이므로,
     * 화면 y(아래로 증가)로 바꿀 때는 부호를 뒤집는다. 고개를 들면 커서가 위로 간다.
     *
     * @param flipVertical true 면 위/아래를 뒤집는다(사용자 취향)
     */
    public double cursorY(double pitch, double sensitivity, boolean flipVertical) {
        return axis(pitch, zeroPitch, FULL_SCALE_PITCH_DEG, sensitivity, !flipVertical);
    }

    /** 한 축 변환. 결과는 항상 0~1 로 잘린다(화면 밖으로 나가지 않음). */
    public static double axis(double angleDeg, double zeroDeg, double fullScaleDeg,
                              double sensitivity, boolean invert) {
        if (!isFinite(angleDeg) || !isFinite(zeroDeg) || !isFinite(fullScaleDeg) || fullScaleDeg <= 0.0) {
            return 0.5;
        }
        double sens = clampSensitivity(sensitivity);
        double normalized = (angleDeg - zeroDeg) / fullScaleDeg * sens;
        if (invert) {
            normalized = -normalized;
        }
        double pos = 0.5 + 0.5 * normalized;
        return SmoothingFilter.clamp01(pos);
    }

    public static double clampSensitivity(double sensitivity) {
        if (!isFinite(sensitivity)) {
            return 1.0;
        }
        if (sensitivity < MIN_SENSITIVITY) {
            return MIN_SENSITIVITY;
        }
        if (sensitivity > MAX_SENSITIVITY) {
            return MAX_SENSITIVITY;
        }
        return sensitivity;
    }

    private static boolean isFinite(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }
}
