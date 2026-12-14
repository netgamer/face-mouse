package com.netgamer.facemouse;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import com.netgamer.facemouse.core.CursorPipeline;
import com.netgamer.facemouse.core.CursorSettings;

/**
 * 앱 전체가 공유하는 커서 상태.
 *
 * 카메라 서비스가 보내는 고개 각도를 여기서 화면 좌표로 바꾸고(영점·스무딩 포함),
 * 접근성 오버레이와 메인 액티비티 테스트 영역이 이 값을 같이 읽는다.
 * 그래서 "앱 안에서 본 커서 = 다른 앱 위의 커서" 가 된다.
 */
public final class FaceMouseState implements FaceMouseBus.Listener,
        SharedPreferences.OnSharedPreferenceChangeListener {

    /** 얼굴을 이 시간(ms) 동안 못 보면 커서를 멈춘다(입 벌림 인식 오작동 방지). */
    public static final long FACE_LOST_TIMEOUT_MS = 900L;

    private static FaceMouseState instance;

    public static synchronized FaceMouseState get(Context c) {
        if (instance == null) {
            instance = new FaceMouseState(c.getApplicationContext());
        }
        return instance;
    }

    private final CursorPipeline pipeline = new CursorPipeline();
    private final Context app;
    private volatile CursorSettings settings;
    private volatile double cursorX = 0.5;
    private volatile double cursorY = 0.5;

    private volatile boolean faceFound;
    private volatile double yaw;
    private volatile double pitch;
    /** 마지막 프레임의 입 벌림 비율(0 이상, 윤곽선 없으면 -1). 테스트 영역 표시용. */
    private volatile double mouthOpenRatio = -1.0;
    private volatile long lastFaceMs;
    private volatile long frames;

    private volatile int mouthClickCount;
    private volatile long lastMouthClickMs;
    private volatile long lastMouthOpenMs = -1L;

    private FaceMouseState(Context app) {
        this.app = app;
        this.settings = Prefs.cursorSettings(app);
        Prefs.get(app).registerOnSharedPreferenceChangeListener(this);
        FaceMouseBus.addListener(this);
    }

    /** 설정이 바뀌면 즉시 반영(슬라이더를 움직이면 다음 프레임부터 적용). */
    @Override
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        settings = Prefs.cursorSettings(app);
    }

    @Override
    public void onTracking(TrackingSnapshot s) {
        if (s == null) {
            return;
        }
        if (!s.faceFound) {
            faceFound = false;
            mouthOpenRatio = -1.0;
            pipeline.notifyFaceLost();
            return;
        }
        yaw = s.yaw;
        pitch = s.pitch;
        mouthOpenRatio = s.mouthOpenRatio;
        lastFaceMs = s.timestampMs;
        faceFound = true;
        frames++;
        double[] xy = pipeline.update(yaw, pitch, settings, s.timestampMs);
        cursorX = xy[0];
        cursorY = xy[1];
    }

    @Override
    public void onMouthClick(long openMs) {
        mouthClickCount++;
        lastMouthClickMs = SystemClock.elapsedRealtime();
        lastMouthOpenMs = openMs;
    }

    @Override
    public void onTrackerStateChanged(boolean running) {
        if (!running) {
            faceFound = false;
            mouthOpenRatio = -1.0;
            pipeline.requestAutoCalibration();
            cursorX = 0.5;
            cursorY = 0.5;
        }
    }

    @Override
    public void onZeroRequested() {
        // [영점]은 오버레이가 직접 처리하고, 앱 쪽은 자동 영점만 다시 건다.
        requestAutoCalibration();
    }

    /** [영점] 버튼: 지금 고개 자세를 화면 중앙으로. */
    public void zeroNow() {
        if (faceFound) {
            pipeline.calibrateNow(yaw, pitch);
        } else {
            pipeline.requestAutoCalibration();
        }
        cursorX = 0.5;
        cursorY = 0.5;
    }

    /** 시작할 때: 처음 몇 프레임으로 영점을 새로 잡는다. */
    public void requestAutoCalibration() {
        pipeline.requestAutoCalibration();
        cursorX = 0.5;
        cursorY = 0.5;
    }

    public double cursorX() {
        return cursorX;
    }

    public double cursorY() {
        return cursorY;
    }

    public double yaw() {
        return yaw;
    }

    public double pitch() {
        return pitch;
    }

    /** 마지막 프레임의 입 벌림 비율. 윤곽선이 없었으면 -1. */
    public double mouthOpenRatio() {
        return mouthOpenRatio;
    }

    public long frames() {
        return frames;
    }

    public boolean isCalibrated() {
        return pipeline.isCalibrated();
    }

    public int mouthClickCount() {
        return mouthClickCount;
    }

    public long lastMouthClickMs() {
        return lastMouthClickMs;
    }

    /** 마지막 클릭 때 입을 벌리고 있던 시간(ms). 없으면 -1. */
    public long lastMouthOpenMs() {
        return lastMouthOpenMs;
    }

    public boolean isFaceVisibleNow() {
        return faceFound && (SystemClock.elapsedRealtime() - lastFaceMs) < FACE_LOST_TIMEOUT_MS;
    }

    public CursorSettings settings() {
        return settings;
    }
}
