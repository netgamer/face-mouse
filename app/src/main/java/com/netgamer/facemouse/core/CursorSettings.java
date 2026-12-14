package com.netgamer.facemouse.core;

/** 사용자가 화면에서 고른 커서 설정 값 묶음. */
public final class CursorSettings {

    /** 커서 속도(감도). 1.0 = 기본, 클수록 작은 고개 움직임에 크게 반응. */
    public double sensitivity;
    /** 떨림 방지(스무딩) 0~1. 클수록 부드럽고 느리다. */
    public double smoothing;
    /** 좌우 반전. */
    public boolean mirrorX;
    /** 상하 반전. */
    public boolean flipY;

    public CursorSettings() {
        this(1.0, 0.55, false, false);
    }

    public CursorSettings(double sensitivity, double smoothing, boolean mirrorX, boolean flipY) {
        this.sensitivity = HeadCursorMapper.clampSensitivity(sensitivity);
        this.smoothing = SmoothingFilter.clamp01(smoothing);
        this.mirrorX = mirrorX;
        this.flipY = flipY;
    }

    public CursorSettings copy() {
        return new CursorSettings(sensitivity, smoothing, mirrorX, flipY);
    }
}
