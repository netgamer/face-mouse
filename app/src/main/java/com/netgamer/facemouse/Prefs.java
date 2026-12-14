package com.netgamer.facemouse;

import android.content.Context;
import android.content.SharedPreferences;

import com.netgamer.facemouse.core.CursorSettings;

/** 사용자가 고른 설정(민감도·스무딩·입 벌림 민감도·반전). */
public final class Prefs {

    private static final String FILE = "face_mouse_settings";

    public static final String KEY_SENSITIVITY = "sensitivity";
    public static final String KEY_SMOOTHING = "smoothing";
    public static final String KEY_MOUTH_OPEN = "mouth_open_ratio";
    public static final String KEY_MIRROR_X = "mirror_x";
    public static final String KEY_FLIP_Y = "flip_y";

    public static final float DEFAULT_SENSITIVITY = 1.0f;
    public static final float DEFAULT_SMOOTHING = 0.55f;

    /**
     * 입 벌림 민감도 = 클릭으로 인정하는 입 벌림 비율(입술 간격 / 얼굴 높이).
     * 낮출수록 조금만 벌려도 클릭되고, 올릴수록 크게 벌려야 클릭된다.
     */
    public static final float DEFAULT_MOUTH_OPEN = 0.075f;
    public static final float MIN_MOUTH_OPEN = 0.05f;
    public static final float MAX_MOUTH_OPEN = 0.14f;

    private Prefs() {
    }

    public static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static CursorSettings cursorSettings(Context c) {
        SharedPreferences p = get(c);
        return new CursorSettings(
                p.getFloat(KEY_SENSITIVITY, DEFAULT_SENSITIVITY),
                p.getFloat(KEY_SMOOTHING, DEFAULT_SMOOTHING),
                p.getBoolean(KEY_MIRROR_X, false),
                p.getBoolean(KEY_FLIP_Y, false));
    }

    /** 클릭으로 인정하는 입 벌림 비율(0.05~0.14). 저장값이 이상하면 기본값. */
    public static float mouthOpenThreshold(Context c) {
        float v = get(c).getFloat(KEY_MOUTH_OPEN, DEFAULT_MOUTH_OPEN);
        if (Float.isNaN(v)) {
            return DEFAULT_MOUTH_OPEN;
        }
        return Math.max(MIN_MOUTH_OPEN, Math.min(MAX_MOUTH_OPEN, v));
    }
}
