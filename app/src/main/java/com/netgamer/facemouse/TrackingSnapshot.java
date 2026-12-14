package com.netgamer.facemouse;

/**
 * 카메라 분석 한 프레임의 결과(불변 스냅샷). 스레드 사이로 넘겨도 안전하다.
 *
 * v3: 눈 뜰 확률 대신 입 벌림 비율(mouthOpenRatio)을 싣는다.
 */
public final class TrackingSnapshot {

    public final boolean faceFound;
    /** 좌우 회전(도). ML Kit headEulerAngleY */
    public final double yaw;
    /** 상하 회전(도). ML Kit headEulerAngleX (고개를 들면 커짐) */
    public final double pitch;
    /**
     * 입 벌림 비율 = 입술 안쪽 간격 / 얼굴 높이. 0 이상, 윤곽선이 없으면 -1.
     * 다물면 대개 0.03 아래, 벌리면 0.07 위로 올라간다.
     */
    public final double mouthOpenRatio;
    /** 화면 대비 얼굴 크기(가까이 있으면 큼) 0~1 */
    public final double faceSize;
    public final long timestampMs;

    public TrackingSnapshot(boolean faceFound, double yaw, double pitch,
                            double mouthOpenRatio, double faceSize, long timestampMs) {
        this.faceFound = faceFound;
        this.yaw = yaw;
        this.pitch = pitch;
        this.mouthOpenRatio = mouthOpenRatio;
        this.faceSize = faceSize;
        this.timestampMs = timestampMs;
    }

    public static TrackingSnapshot missing(long timestampMs) {
        return new TrackingSnapshot(false, 0.0, 0.0, -1.0, 0.0, timestampMs);
    }
}
