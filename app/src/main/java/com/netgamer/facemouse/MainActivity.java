package com.netgamer.facemouse;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.netgamer.facemouse.core.CursorSettings;
import com.netgamer.facemouse.ui.MeterView;
import com.netgamer.facemouse.ui.PowerToggleView;
import com.netgamer.facemouse.ui.ToggleSwitchView;

import java.util.Locale;

/**
 * 메인 화면 (v4 · 상용 앱 스타일).
 *
 * 하단 탭 세 개로 나눈다.
 *   홈   — 히어로 전원 토글 + 2열 벤토 그리드(카메라·접근성·입 벌림·클릭/각도) + 팁
 *   테스트 — 넓은 실시간 커서 패드 + 입 벌림/기준값/클릭 수치
 *   설정 — 커서 속도·떨림 방지·입 벌림 민감도 슬라이더 + 좌우/상하 반전 스위치
 *
 * 추적·클릭 판정은 v3 그대로(고개 커서 + One-Euro + 입 벌렸다 닫기 클릭)이고,
 * 여기서는 그 상태를 보여 주고 설정만 바꾼다.
 */
public class MainActivity extends Activity implements FaceMouseBus.Listener {

    private static final int REQ_PERMISSIONS = 1001;
    /** 클릭 순간 "클릭!" 을 보여 주는 시간. */
    private static final long CLICK_FLASH_MS = 700L;

    private static final int TAB_HOME = 0;
    private static final int TAB_TEST = 1;
    private static final int TAB_SETTINGS = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());

    /* 헤더 */
    private View statusPill;
    private View statusDot;
    private TextView statusText;
    /* 홈 */
    private TextView heroTitle;
    private TextView heroSub;
    private PowerToggleView powerToggle;
    private TextView powerCaption;
    private ImageView chipCamera;
    private ImageView chipA11y;
    private ImageView chipMouth;
    private TextView camState;
    private TextView camHint;
    private TextView a11yState;
    private TextView a11yHint;
    private TextView mouthValue;
    private TextView mouthThreshold;
    private MeterView mouthMeter;
    private TextView clickValue;
    private TextView clickAngles;
    /* 테스트 */
    private View pageHome;
    private View pageTest;
    private View pageSettings;
    private TestPadView testPad;
    private TextView testMouthValue;
    private TextView testThresholdValue;
    private TextView testClickValue;
    private TextView testLine;
    /* 설정 */
    private TextView valueSensitivity;
    private TextView valueSmoothing;
    private TextView valueMouth;
    private SeekBar seekSensitivity;
    private SeekBar seekSmoothing;
    private SeekBar seekMouth;
    private ToggleSwitchView switchMirror;
    private ToggleSwitchView switchFlip;
    /* 탭 */
    private View navHome;
    private View navTest;
    private View navSettings;
    private ImageView navHomeIcon;
    private ImageView navTestIcon;
    private ImageView navSettingsIcon;
    private TextView navHomeLabel;
    private TextView navTestLabel;
    private TextView navSettingsLabel;
    private View navHomePill;
    private View navTestPill;
    private View navSettingsPill;

    private FaceMouseState state;
    private int taps;
    private boolean lastRunning;
    private long clickFlashUntilMs;
    private int currentTab = TAB_HOME;
    /** 설정 화면을 여는 동안에는 토글/스위치의 리스너가 저장을 되풀이하지 않게 한다. */
    private boolean bindingSettings;

    private final Runnable uiTick = new Runnable() {
        @Override
        public void run() {
            updateLive();
            handler.postDelayed(this, 40L);
        }
    };

    /*--------------------------------------------------------------------------------*/

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusPill = findViewById(R.id.status_pill);
        statusDot = findViewById(R.id.status_dot);
        statusText = findViewById(R.id.status_text);

        heroTitle = findViewById(R.id.hero_title);
        heroSub = findViewById(R.id.hero_sub);
        powerToggle = findViewById(R.id.power_toggle);
        powerCaption = findViewById(R.id.power_caption);
        chipCamera = findViewById(R.id.chip_camera_icon);
        chipA11y = findViewById(R.id.chip_a11y_icon);
        chipMouth = findViewById(R.id.chip_mouth_icon);
        camState = findViewById(R.id.cam_state);
        camHint = findViewById(R.id.cam_hint);
        a11yState = findViewById(R.id.a11y_state);
        a11yHint = findViewById(R.id.a11y_hint);
        mouthValue = findViewById(R.id.mouth_value);
        mouthThreshold = findViewById(R.id.mouth_threshold);
        mouthMeter = findViewById(R.id.mouth_meter);
        clickValue = findViewById(R.id.click_value);
        clickAngles = findViewById(R.id.click_angles);

        pageHome = findViewById(R.id.page_home);
        pageTest = findViewById(R.id.page_test);
        pageSettings = findViewById(R.id.page_settings);
        testPad = findViewById(R.id.test_pad);
        testMouthValue = findViewById(R.id.test_mouth_value);
        testThresholdValue = findViewById(R.id.test_threshold_value);
        testClickValue = findViewById(R.id.test_click_value);
        testLine = findViewById(R.id.test_line);

        valueSensitivity = findViewById(R.id.value_sensitivity);
        valueSmoothing = findViewById(R.id.value_smoothing);
        valueMouth = findViewById(R.id.value_mouth);
        seekSensitivity = findViewById(R.id.seek_sensitivity);
        seekSmoothing = findViewById(R.id.seek_smoothing);
        seekMouth = findViewById(R.id.seek_mouth);
        switchMirror = findViewById(R.id.switch_mirror);
        switchFlip = findViewById(R.id.switch_flip);

        navHome = findViewById(R.id.nav_home);
        navTest = findViewById(R.id.nav_test);
        navSettings = findViewById(R.id.nav_settings);
        navHomeIcon = findViewById(R.id.nav_home_icon);
        navTestIcon = findViewById(R.id.nav_test_icon);
        navSettingsIcon = findViewById(R.id.nav_settings_icon);
        navHomeLabel = findViewById(R.id.nav_home_label);
        navTestLabel = findViewById(R.id.nav_test_label);
        navSettingsLabel = findViewById(R.id.nav_settings_label);
        navHomePill = findViewById(R.id.nav_home_pill);
        navTestPill = findViewById(R.id.nav_test_pill);
        navSettingsPill = findViewById(R.id.nav_settings_pill);

        state = FaceMouseState.get(this);
        bindSettings();
        bindActions();
        selectTab(TAB_HOME);
        updateTapCountText();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        FaceMouseBus.addListener(this);
        handler.removeCallbacks(uiTick);
        handler.post(uiTick);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(uiTick);
        FaceMouseBus.removeListener(this);
        super.onPause();
    }

    /*--------------------------------------------------------------------------------*/
    /* 탭                                                                              */
    /*--------------------------------------------------------------------------------*/

    private void selectTab(int tab) {
        currentTab = tab;
        pageHome.setVisibility(tab == TAB_HOME ? View.VISIBLE : View.GONE);
        pageTest.setVisibility(tab == TAB_TEST ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(tab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        styleTab(navHome, navHomeIcon, navHomeLabel, navHomePill, tab == TAB_HOME);
        styleTab(navTest, navTestIcon, navTestLabel, navTestPill, tab == TAB_TEST);
        styleTab(navSettings, navSettingsIcon, navSettingsLabel, navSettingsPill,
                tab == TAB_SETTINGS);
    }

    private void styleTab(View item, ImageView icon, TextView label, View pill, boolean selected) {
        int color = getColor(selected ? R.color.accent_dark : R.color.text_weak);
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setTextColor(color);
        label.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL),
                selected ? Typeface.BOLD : Typeface.NORMAL);
        pill.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
        item.setSelected(selected);
    }

    /*--------------------------------------------------------------------------------*/
    /* 설정                                                                            */
    /*--------------------------------------------------------------------------------*/

    private void bindSettings() {
        bindingSettings = true;
        CursorSettings s = Prefs.cursorSettings(this);
        seekSensitivity.setProgress(sensitivityToProgress(s.sensitivity));
        seekSmoothing.setProgress((int) Math.round(s.smoothing * 100f));
        seekMouth.setProgress(mouthToProgress(Prefs.mouthOpenThreshold(this)));
        switchMirror.setChecked(s.mirrorX);
        switchFlip.setChecked(s.flipY);
        updateValueLabels();
        bindingSettings = false;

        seekSensitivity.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateValueLabels();
                if (fromUser) {
                    Prefs.get(MainActivity.this).edit()
                            .putFloat(Prefs.KEY_SENSITIVITY, progressToSensitivity(progress)).apply();
                }
            }
        });
        seekSmoothing.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateValueLabels();
                if (fromUser) {
                    Prefs.get(MainActivity.this).edit()
                            .putFloat(Prefs.KEY_SMOOTHING, progress / 100f).apply();
                }
            }
        });
        seekMouth.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                updateValueLabels();
                if (fromUser) {
                    Prefs.get(MainActivity.this).edit()
                            .putFloat(Prefs.KEY_MOUTH_OPEN, progressToMouth(progress)).apply();
                }
            }
        });
        switchMirror.setOnChangeListener(checked -> {
            if (!bindingSettings) {
                Prefs.get(MainActivity.this).edit().putBoolean(Prefs.KEY_MIRROR_X, checked).apply();
            }
        });
        switchFlip.setOnChangeListener(checked -> {
            if (!bindingSettings) {
                Prefs.get(MainActivity.this).edit().putBoolean(Prefs.KEY_FLIP_Y, checked).apply();
            }
        });
    }

    private static int sensitivityToProgress(double sensitivity) {
        return (int) Math.round((sensitivity - 0.4) * 100.0);
    }

    private static float progressToSensitivity(int progress) {
        return (float) (0.4 + progress / 100.0);
    }

    /** 0.050~0.140 을 0~90 progress 로. */
    private static int mouthToProgress(float threshold) {
        return Math.round((threshold - Prefs.MIN_MOUTH_OPEN) * 1000f);
    }

    private static float progressToMouth(int progress) {
        return Prefs.MIN_MOUTH_OPEN + progress / 1000f;
    }

    private void updateValueLabels() {
        valueSensitivity.setText(getString(R.string.value_sensitivity,
                progressToSensitivity(seekSensitivity.getProgress())));
        valueSmoothing.setText(getString(R.string.value_percent, seekSmoothing.getProgress()));
        valueMouth.setText(getString(R.string.value_ratio,
                progressToMouth(seekMouth.getProgress())));
    }

    private void restoreDefaults() {
        Prefs.get(this).edit()
                .putFloat(Prefs.KEY_SENSITIVITY, Prefs.DEFAULT_SENSITIVITY)
                .putFloat(Prefs.KEY_SMOOTHING, Prefs.DEFAULT_SMOOTHING)
                .putFloat(Prefs.KEY_MOUTH_OPEN, Prefs.DEFAULT_MOUTH_OPEN)
                .putBoolean(Prefs.KEY_MIRROR_X, false)
                .putBoolean(Prefs.KEY_FLIP_Y, false)
                .apply();
        bindingSettings = true;
        seekSensitivity.setProgress(sensitivityToProgress(Prefs.DEFAULT_SENSITIVITY));
        seekSmoothing.setProgress(Math.round(Prefs.DEFAULT_SMOOTHING * 100f));
        seekMouth.setProgress(mouthToProgress(Prefs.DEFAULT_MOUTH_OPEN));
        switchMirror.setChecked(false);
        switchFlip.setChecked(false);
        updateValueLabels();
        bindingSettings = false;
        Toast.makeText(this, R.string.toast_restored, Toast.LENGTH_SHORT).show();
    }

    /*--------------------------------------------------------------------------------*/
    /* 버튼                                                                            */
    /*--------------------------------------------------------------------------------*/

    private void bindActions() {
        powerToggle.setOnToggleListener(this::onPowerToggled);

        findViewById(R.id.card_camera).setOnClickListener(v -> requestCameraPermission());
        findViewById(R.id.card_a11y).setOnClickListener(v -> openA11ySettings());

        navHome.setOnClickListener(v -> selectTab(TAB_HOME));
        navTest.setOnClickListener(v -> selectTab(TAB_TEST));
        navSettings.setOnClickListener(v -> selectTab(TAB_SETTINGS));
        findViewById(R.id.btn_restore).setOnClickListener(v -> restoreDefaults());
    }

    /** 카메라 카드: 아직 허용 안 됐으면 권한 요청, 이미 있으면 안내만. */
    private void requestCameraPermission() {
        if (hasCameraPermission()) {
            Toast.makeText(this, R.string.badge_ok, Toast.LENGTH_SHORT).show();
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQ_PERMISSIONS);
        }
    }

    /** 접근성 카드: 꺼져 있으면 시스템 접근성 설정으로 보낸다. */
    private void openA11ySettings() {
        if (!isAccessibilityServiceEnabled()) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } else {
            Toast.makeText(this, R.string.state_on, Toast.LENGTH_SHORT).show();
        }
    }

    /** 히어로 토글: 실행 중이면 끄고, 아니면 켠다(카메라 권한이 없으면 먼저 요청). */
    private void onPowerToggled(boolean running) {
        if (running) {
            startFaceMouse();
        } else {
            stopFaceMouse();
        }
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void startFaceMouse() {
        if (!hasCameraPermission()) {
            powerToggle.setChecked(false);
            Toast.makeText(this, R.string.toast_need_camera, Toast.LENGTH_SHORT).show();
            requestPermissions(new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.POST_NOTIFICATIONS
            }, REQ_PERMISSIONS);
            return;
        }
        FaceMouseState.get(this).requestAutoCalibration();
        CameraTrackerService.start(this);
        // 서비스가 떠 있는지는 다음 프레임부터 반영된다.
        handler.postDelayed(this::refreshStatus, 300L);
        Toast.makeText(this, R.string.toast_starting, Toast.LENGTH_SHORT).show();
    }

    private void stopFaceMouse() {
        CameraTrackerService.stop(this);
        handler.postDelayed(this::refreshStatus, 300L);
    }

    /*--------------------------------------------------------------------------------*/
    /* 상태 표시                                                                        */
    /*--------------------------------------------------------------------------------*/

    private void refreshStatus() {
        boolean cam = hasCameraPermission();
        boolean a11y = isAccessibilityServiceEnabled();
        boolean running = FaceMouseBus.isTrackerRunning();
        lastRunning = running;

        camState.setText(cam ? R.string.state_allowed : R.string.state_needed);
        camState.setTextColor(getColor(cam ? R.color.ok : R.color.warn));
        camHint.setText(cam ? R.string.cam_hint_ok : R.string.tap_camera);

        a11yState.setText(a11y ? R.string.state_on : R.string.state_off);
        a11yState.setTextColor(getColor(a11y ? R.color.ok : R.color.warn));
        a11yHint.setText(a11y ? R.string.a11y_hint_ok : R.string.tap_a11y);

        chipCamera.setAlpha(cam ? 1f : 0.42f);
        chipA11y.setAlpha(a11y ? 1f : 0.42f);

        // 헤더 상태 뱃지
        statusPill.setBackgroundResource(running ? R.drawable.pill_running : R.drawable.pill_idle);
        statusDot.setBackgroundResource(running ? R.drawable.dot_running : R.drawable.dot_idle);
        statusText.setText(running ? R.string.status_running : R.string.status_idle);
        statusText.setTextColor(getColor(running ? R.color.accent_dark : R.color.text_sub));

        // 히어로 문구
        if (!cam || !a11y) {
            heroTitle.setText(R.string.hero_title_need);
            heroSub.setText(R.string.hero_sub_need);
            powerCaption.setText(cam ? R.string.power_caption_a11y : R.string.power_caption_need);
        } else if (running) {
            heroTitle.setText(R.string.hero_title_running);
            heroSub.setText(R.string.hero_sub_running);
            powerCaption.setText(R.string.power_caption_on);
        } else {
            heroTitle.setText(R.string.hero_title_ready);
            heroSub.setText(R.string.hero_sub_ready);
            powerCaption.setText(R.string.power_caption_off);
        }
        if (powerToggle.isChecked() != running) {
            powerToggle.setChecked(running);
        }
    }

    private boolean isAccessibilityServiceEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        String expected = getPackageName() + "/" + FaceMouseAccessibilityService.class.getName();
        return enabled.contains(expected);
    }

    /*--------------------------------------------------------------------------------*/
    /* 실시간 수치                                                                      */
    /*--------------------------------------------------------------------------------*/

    private void updateLive() {
        boolean visible = state.isFaceVisibleNow();
        testPad.setState((float) state.cursorX(), (float) state.cursorY(), visible);

        float threshold = Prefs.mouthOpenThreshold(this);
        String thresholdText = ratioText(threshold);
        double ratio = state.mouthOpenRatio();

        if (visible && ratio >= 0.0) {
            String valueText = ratioText(ratio);
            boolean open = ratio >= threshold;
            mouthValue.setText(valueText);
            mouthValue.setTextColor(getColor(open ? R.color.accent_dark : R.color.text));
            mouthThreshold.setText(getString(R.string.mouth_threshold_state, thresholdText,
                    mouthStateText(ratio, threshold)));
            mouthMeter.setThreshold(threshold);
            mouthMeter.setValue((float) ratio);

            testMouthValue.setText(valueText);
            testMouthValue.setTextColor(getColor(open ? R.color.accent_dark : R.color.text));
        } else {
            mouthValue.setText(R.string.ratio_unknown);
            mouthValue.setTextColor(getColor(R.color.text));
            mouthThreshold.setText(getString(R.string.mouth_threshold_state, thresholdText,
                    getString(R.string.mouth_state_idle)));
            mouthMeter.setThreshold(threshold);
            mouthMeter.setValue(-1f);
            testMouthValue.setText(getString(R.string.ratio_unknown));
            testMouthValue.setTextColor(getColor(R.color.text));
        }
        testThresholdValue.setText(thresholdText);
        chipMouth.setAlpha(visible ? 1f : 0.42f);

        updateTapCountText();

        if (visible) {
            int yaw = (int) Math.round(state.yaw());
            int pitch = (int) Math.round(state.pitch());
            clickAngles.setText(getString(R.string.click_angles, yaw, pitch));
            testLine.setText(getString(R.string.test_line, yaw, pitch,
                    Math.round(state.cursorX() * 100f), Math.round(state.cursorY() * 100f)));
        } else {
            clickAngles.setText(getString(R.string.click_angles, 0, 0));
            testLine.setText(R.string.test_line_idle);
        }

        boolean running = FaceMouseBus.isTrackerRunning();
        if (running != lastRunning) {
            lastRunning = running;
            refreshStatus();
        }
    }

    /** 지금 수치가 어느 단계인지 짧게: 클릭! / 벌림 / 여는 중 / 다뭄. */
    private String mouthStateText(double ratio, float threshold) {
        if (SystemClock.elapsedRealtime() < clickFlashUntilMs) {
            return getString(R.string.mouth_state_click);
        }
        if (ratio >= threshold) {
            return getString(R.string.mouth_state_open);
        }
        if (ratio < 0.035) {
            return getString(R.string.mouth_state_closed);
        }
        return getString(R.string.mouth_state_mid);
    }

    /** 0.021 처럼 세 자리로. 윤곽선이 없으면 —. */
    private String ratioText(double ratio) {
        if (ratio < 0.0) {
            return getString(R.string.ratio_unknown);
        }
        return String.format(Locale.US, "%.3f", ratio);
    }

    private void updateTapCountText() {
        String count = getString(R.string.click_count, taps);
        clickValue.setText(count);
        testClickValue.setText(count);
    }

    /*--------------------------------------------------------------------------------*/
    /* 이벤트                                                                          */
    /*--------------------------------------------------------------------------------*/

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            refreshStatus();
            if (hasCameraPermission() && !FaceMouseBus.isTrackerRunning()) {
                startFaceMouse();
            }
        }
    }

    @Override
    public void onTracking(TrackingSnapshot snapshot) {
    }

    @Override
    public void onMouthClick(long openMs) {
        taps++;
        clickFlashUntilMs = SystemClock.elapsedRealtime() + CLICK_FLASH_MS;
        testPad.playRipple();
        updateTapCountText();
        if (mouthValue.getText().length() > 0) {
            mouthThreshold.setText(getString(R.string.mouth_threshold_state,
                    ratioText(Prefs.mouthOpenThreshold(this)),
                    getString(R.string.mouth_state_click)));
        }
    }

    @Override
    public void onTrackerStateChanged(boolean running) {
        refreshStatus();
    }

    @Override
    public void onZeroRequested() {
    }

    /*--------------------------------------------------------------------------------*/

    private abstract static class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }
}
