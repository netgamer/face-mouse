package com.netgamer.facemouse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.netgamer.facemouse.ui.PowerToggleView;
import com.netgamer.facemouse.ui.ToggleSwitchView;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowApplication;

import java.io.File;
import java.io.FileOutputStream;

/**
 * v4 상용 디자인 화면 검증 + 실제 렌더 PNG 캡처.
 *
 * 확인하는 것
 *   · 메인 레이아웃이 실제로 인플레이트되고 탭 3개가 각각 뜨는지
 *   · 홈: 히어로 문구/전원 토글 상태가 권한·실행 상태에 맞게 바뀌는지
 *   · 테스트 탭: 실시간 입 벌림 수치·기준값·클릭 수가 실제 값으로 그려지는지
 *   · 설정 탭: 슬라이더 값 표시, 커스텀 스위치 저장, 기본값 복원
 *   · 오버레이: 다른 앱 위 커서 + 조작 패널
 *
 * 결과물: downloads/face-mouse-v4-home.png, -test.png, -settings.png, -overlay.png
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ko-rKR-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MainLayoutPreviewTest {

    private static final int WIDTH = 1080;
    private static final int HEIGHT = 2400;

    /*--------------------------------------------------------------------------------*/
    /* 도우미                                                                          */
    /*--------------------------------------------------------------------------------*/

    /** 카메라 권한 + 접근성 서비스를 켠 상태로 만든다(실기기에서 처음 설정을 마친 상태). */
    private static void grantCameraAndA11y(Activity activity) {
        ShadowApplication shadowApp = Shadows.shadowOf(
                (android.app.Application) ApplicationProvider.getApplicationContext());
        shadowApp.grantPermissions(Manifest.permission.CAMERA);
        Settings.Secure.putString(activity.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                activity.getPackageName() + "/" + FaceMouseAccessibilityService.class.getName());
        // 화면 상태(뱃지·카드 상태)를 다시 읽게 한다
        FaceMouseBus.publishTrackerState(false);
    }

    /**
     * 카메라 없이 화면에 "추적 중" 상태를 만들어 준다.
     * (테스트 영역 점·각도·입 벌림 수치가 실제 값으로 그려지도록)
     */
    private static void seedTracking(Activity activity, double mouthRatio) {
        FaceMouseState state = FaceMouseState.get(activity);
        state.requestAutoCalibration();
        long now = SystemClock.elapsedRealtime();
        long t = now - 900L;
        // 자동 영점(8프레임) → 그 자세가 화면 중앙
        for (int i = 0; i < 8; i++) {
            t += 20L;
            FaceMouseBus.publish(new TrackingSnapshot(true, 6.0, 2.0, 0.022, 0.32, t));
        }
        // 살짝 오른쪽·위를 보는 자세 + 입 벌림 수치
        for (int i = 0; i < 40; i++) {
            t += 20L;
            FaceMouseBus.publish(new TrackingSnapshot(true, 13.0, 6.0, mouthRatio, 0.32, t));
        }
        // 화면 갱신 타이머(40ms)를 두세 번 돌려 각도·입 벌림 수치가 그려지게 한다
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200));
    }

    private static void layoutDecor(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        decor.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, WIDTH, HEIGHT);
    }

    private static String text(Activity activity, int id) {
        TextView tv = activity.findViewById(id);
        assertNotNull("뷰가 있어야 한다: " + id, tv);
        return tv.getText().toString();
    }

    @After
    public void resetBus() {
        FaceMouseBus.publishTrackerState(false);
        FaceMouseBus.publish(TrackingSnapshot.missing(0L));
    }

    /*--------------------------------------------------------------------------------*/
    /* 홈                                                                              */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void homeScreenRendersWithHeroBentoAndTabBar() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        Prefs.get(activity).edit().clear().commit();
        grantCameraAndA11y(activity);
        FaceMouseBus.publishTrackerState(true);
        seedTracking(activity, 0.021);

        layoutDecor(activity);

        // 히어로: 권한이 다 있으니 "켜져 있어요"
        assertEquals("얼굴 마우스가 켜져 있어요", text(activity, R.id.hero_title));
        assertEquals("고개로 커서를 옮기고, 입을 벌렸다 다물면 클릭돼요.", text(activity, R.id.hero_sub));
        assertEquals("실행 중", text(activity, R.id.status_text));
        assertEquals("누르면 꺼져요", text(activity, R.id.power_caption));

        // 벤토 4칸
        assertEquals("허용됨", text(activity, R.id.cam_state));
        assertEquals("켜짐", text(activity, R.id.a11y_state));
        assertEquals("0.021", text(activity, R.id.mouth_value));
        assertTrue("기준값과 상태가 같이 보여야 한다: " + text(activity, R.id.mouth_threshold),
                text(activity, R.id.mouth_threshold).contains("0.075"));
        assertTrue("상태 단어가 보여야 한다: " + text(activity, R.id.mouth_threshold),
                text(activity, R.id.mouth_threshold).contains("다뭄"));
        assertEquals("0회", text(activity, R.id.click_value));
        assertTrue("각도가 보여야 한다: " + text(activity, R.id.click_angles),
                text(activity, R.id.click_angles).contains("13°"));

        // 탭 바 3개 라벨
        assertEquals("홈", text(activity, R.id.nav_home_label));
        assertEquals("테스트", text(activity, R.id.nav_test_label));
        assertEquals("설정", text(activity, R.id.nav_settings_label));

        // 전원 토글이 켜짐 상태를 보여 준다
        PowerToggleView toggle = activity.findViewById(R.id.power_toggle);
        assertTrue(toggle.isChecked());

        save(activity, "face-mouse-v4-home.png");
        controller.pause().stop().destroy();
    }

    /** 카메라 권한이 없으면 히어로가 권한 안내로 바뀌고, 토글을 눌러도 켜지지 않는다. */
    @Test
    public void homeWithoutPermissionAsksForPermission() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        Prefs.get(activity).edit().clear().commit();
        Settings.Secure.putString(activity.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "");
        layoutDecor(activity);

        assertEquals("권한 설정이 필요해요", text(activity, R.id.hero_title));
        assertEquals("필요", text(activity, R.id.cam_state));
        assertEquals("꺼짐", text(activity, R.id.a11y_state));

        PowerToggleView toggle = activity.findViewById(R.id.power_toggle);
        assertFalse(toggle.isChecked());
        toggle.performClick();
        assertFalse("권한이 없으면 토글은 다시 꺼진다", toggle.isChecked());

        layoutDecor(activity);
        save(activity, "face-mouse-v4-home-need.png");
        controller.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/
    /* 탭 전환                                                                          */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void tabBarSwitchesBetweenThreePages() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        grantCameraAndA11y(activity);
        layoutDecor(activity);

        View home = activity.findViewById(R.id.page_home);
        View test = activity.findViewById(R.id.page_test);
        View settings = activity.findViewById(R.id.page_settings);
        TextView testLabel = activity.findViewById(R.id.nav_test_label);
        TextView homeLabel = activity.findViewById(R.id.nav_home_label);

        assertEquals(View.VISIBLE, home.getVisibility());
        assertEquals(View.GONE, test.getVisibility());
        assertEquals(View.GONE, settings.getVisibility());
        assertEquals(activity.getColor(R.color.accent_dark), homeLabel.getCurrentTextColor());

        activity.findViewById(R.id.nav_test).performClick();
        assertEquals(View.GONE, home.getVisibility());
        assertEquals(View.VISIBLE, test.getVisibility());
        assertEquals(View.GONE, settings.getVisibility());
        assertEquals(activity.getColor(R.color.accent_dark), testLabel.getCurrentTextColor());
        assertEquals(View.VISIBLE, activity.findViewById(R.id.nav_test_pill).getVisibility());

        activity.findViewById(R.id.nav_settings).performClick();
        assertEquals(View.VISIBLE, settings.getVisibility());
        assertEquals(View.GONE, test.getVisibility());
        assertEquals(View.INVISIBLE, activity.findViewById(R.id.nav_test_pill).getVisibility());

        activity.findViewById(R.id.nav_home).performClick();
        assertEquals(View.VISIBLE, home.getVisibility());
        assertEquals(View.GONE, settings.getVisibility());

        controller.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/
    /* 테스트 탭                                                                        */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void testTabShowsLiveNumbersAndPad() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        Prefs.get(activity).edit().clear().commit();
        grantCameraAndA11y(activity);
        FaceMouseBus.publishTrackerState(true);
        seedTracking(activity, 0.021);

        layoutDecor(activity);
        activity.findViewById(R.id.nav_test).performClick();
        layoutDecor(activity);

        assertEquals("0.021", text(activity, R.id.test_mouth_value));
        assertEquals("0.075", text(activity, R.id.test_threshold_value));
        assertEquals("0회", text(activity, R.id.test_click_value));
        assertTrue("각도·커서 좌표가 보여야 한다: " + text(activity, R.id.test_line),
                text(activity, R.id.test_line).contains("13°"));

        View pad = activity.findViewById(R.id.test_pad);
        assertTrue(pad.getWidth() > 0 && pad.getHeight() > 0);

        save(activity, "face-mouse-v4-test.png");
        controller.pause().stop().destroy();
    }

    /** 입을 벌린 값(기준 초과)은 강조색으로 바뀐다. */
    @Test
    public void testTabHighlightsOpenMouth() {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        Prefs.get(activity).edit().clear().commit();
        grantCameraAndA11y(activity);
        seedTracking(activity, 0.092);
        layoutDecor(activity);

        assertEquals("0.092", text(activity, R.id.mouth_value));
        assertEquals(activity.getColor(R.color.accent_dark),
                ((TextView) activity.findViewById(R.id.mouth_value)).getCurrentTextColor());
        assertTrue(text(activity, R.id.mouth_threshold).contains("벌림"));

        controller.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/
    /* 설정 탭                                                                          */
    /*--------------------------------------------------------------------------------*/

    @Test
    public void settingsTabShowsSlidersSwitchesAndSaves() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        Prefs.get(activity).edit().clear().commit();
        grantCameraAndA11y(activity);
        seedTracking(activity, 0.021);
        layoutDecor(activity);

        activity.findViewById(R.id.nav_settings).performClick();
        layoutDecor(activity);

        // 기본값 표시
        assertEquals("1.0배", text(activity, R.id.value_sensitivity));
        assertEquals("55%", text(activity, R.id.value_smoothing));
        assertEquals("0.075", text(activity, R.id.value_mouth));

        // 커스텀 스위치를 누르면 저장된다
        ToggleSwitchView mirror = activity.findViewById(R.id.switch_mirror);
        assertFalse(mirror.isChecked());
        mirror.performClick();
        assertTrue(mirror.isChecked());
        assertTrue("좌우 반전이 저장돼야 한다",
                Prefs.get(activity).getBoolean(Prefs.KEY_MIRROR_X, false));
        // 캡처용: 애니메이션 프레임 없이 켜진 모양으로 바로 그린다
        mirror.setChecked(true, false);
        layoutDecor(activity);

        save(activity, "face-mouse-v4-settings.png");
        controller.pause().stop().destroy();
    }

    @Test
    public void restoreButtonResetsDefaults() {
        Prefs.get(ApplicationProvider.getApplicationContext()).edit()
                .putFloat(Prefs.KEY_SENSITIVITY, 1.6f)
                .putFloat(Prefs.KEY_SMOOTHING, 0.9f)
                .putFloat(Prefs.KEY_MOUTH_OPEN, 0.12f)
                .putBoolean(Prefs.KEY_MIRROR_X, true)
                .putBoolean(Prefs.KEY_FLIP_Y, true)
                .commit();

        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        Activity a = c.get();
        grantCameraAndA11y(a);
        layoutDecor(a);
        a.findViewById(R.id.nav_settings).performClick();

        assertEquals("1.6배", text(a, R.id.value_sensitivity));

        a.findViewById(R.id.btn_restore).performClick();

        assertEquals(Prefs.DEFAULT_SENSITIVITY,
                Prefs.get(a).getFloat(Prefs.KEY_SENSITIVITY, -1f), 0.001f);
        assertEquals(Prefs.DEFAULT_SMOOTHING,
                Prefs.get(a).getFloat(Prefs.KEY_SMOOTHING, -1f), 0.001f);
        assertEquals(Prefs.DEFAULT_MOUTH_OPEN,
                Prefs.get(a).getFloat(Prefs.KEY_MOUTH_OPEN, -1f), 0.001f);
        assertFalse(Prefs.get(a).getBoolean(Prefs.KEY_MIRROR_X, true));
        assertFalse(Prefs.get(a).getBoolean(Prefs.KEY_FLIP_Y, true));
        assertEquals("1.0배", text(a, R.id.value_sensitivity));
        assertFalse(((ToggleSwitchView) a.findViewById(R.id.switch_mirror)).isChecked());

        c.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/
    /* 오버레이                                                                         */
    /*--------------------------------------------------------------------------------*/

    /** 다른 앱(영상 + 목록) 위에 커서와 조작 패널이 떠 있는 모습. */
    @Test
    public void overlayCursorAndPanelLookRight() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();

        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        // 위: 어두운 영상 화면, 아래: 흰 목록 화면 → 커서와 패널이 양쪽에서 보이는지 확인
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.rgb(16, 16, 18));
        canvas.drawRect(0, 0, WIDTH, 1020, p);
        p.setColor(Color.WHITE);
        canvas.drawRect(0, 1020, WIDTH, HEIGHT, p);

        // 재생 아이콘 + 진행 바
        Path play = new Path();
        play.moveTo(WIDTH / 2f - 34, 420);
        play.lineTo(WIDTH / 2f + 46, 470);
        play.lineTo(WIDTH / 2f - 34, 520);
        play.close();
        p.setColor(Color.argb(210, 255, 255, 255));
        canvas.drawPath(play, p);
        p.setColor(Color.argb(60, 255, 255, 255));
        canvas.drawRoundRect(new RectF(70, 930, WIDTH - 70, 938), 4, 4, p);
        p.setColor(Color.rgb(0x12, 0xB8, 0x86));
        canvas.drawRoundRect(new RectF(70, 930, WIDTH * 0.46f, 938), 4, 4, p);

        // 아래: 목록 카드
        p.setColor(Color.rgb(243, 245, 248));
        for (int i = 0; i < 3; i++) {
            canvas.drawRoundRect(new RectF(48, 1080 + i * 300, WIDTH - 48, 1080 + i * 300 + 260),
                    28, 28, p);
        }
        p.setColor(Color.rgb(180, 188, 198));
        canvas.drawRoundRect(new RectF(84, 1180, WIDTH - 300, 1200), 10, 10, p);
        canvas.drawRoundRect(new RectF(84, 1224, WIDTH - 480, 1240), 8, 8, p);

        CursorOverlayView cursor = new CursorOverlayView(activity);
        cursor.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        cursor.layout(0, 0, WIDTH, HEIGHT);
        cursor.setCursor(0.40f, 0.30f);
        cursor.draw(canvas);

        // 실제 서비스가 띄우는 조작 패널을 그대로 만들어 그린다
        FaceMouseAccessibilityService.Panel panel = new FaceMouseAccessibilityService.Panel(
                activity, new FaceMouseAccessibilityService.Panel.Actions() {
            @Override
            public void onZero() {
            }

            @Override
            public void onTogglePause(boolean paused) {
            }

            @Override
            public void onStop() {
            }
        });
        panel.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int pw = panel.getMeasuredWidth();
        int ph = panel.getMeasuredHeight();
        int px = WIDTH - pw - dp(activity, 12);
        int py = (HEIGHT - ph) / 2;
        panel.layout(px, py, px + pw, py + ph);
        canvas.save();
        canvas.translate(px, py);
        panel.draw(canvas);
        canvas.restore();

        // 두 번째 커서: 흰 화면 위에서도 또렷한지
        CursorOverlayView cursor2 = new CursorOverlayView(activity);
        cursor2.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        cursor2.layout(0, 0, WIDTH, HEIGHT);
        cursor2.setCursor(0.34f, 0.66f);
        cursor2.draw(canvas);

        File dir = previewDir();
        try (FileOutputStream out = new FileOutputStream(new File(dir, "face-mouse-v4-overlay.png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        controller.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/
    /* 앱 아이콘                                                                        */
    /*--------------------------------------------------------------------------------*/

    /** 런처 아이콘(적응형)이 실제로 그려지는지 + 캡처. */
    @Test
    public void appIconRenders() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();

        android.graphics.drawable.Drawable icon = activity.getDrawable(R.mipmap.ic_launcher);
        assertNotNull("런처 아이콘이 있어야 한다", icon);
        int size = 432;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        icon.setBounds(0, 0, size, size);
        icon.draw(canvas);

        File dir = previewDir();
        try (FileOutputStream out = new FileOutputStream(new File(dir, "face-mouse-v4-icon.png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        controller.pause().stop().destroy();
    }

    /*--------------------------------------------------------------------------------*/

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private static void save(Activity activity, String name) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(activity.getColor(R.color.bg));
        activity.getWindow().getDecorView().draw(canvas);
        File dir = previewDir();
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    private static File previewDir() {
        String outDir = System.getProperty("facemouse.previewDir");
        if (outDir == null || outDir.isEmpty()) {
            outDir = new File(System.getProperty("java.io.tmpdir", "."), "face-mouse-preview").getAbsolutePath();
        }
        File dir = new File(outDir);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }
}
