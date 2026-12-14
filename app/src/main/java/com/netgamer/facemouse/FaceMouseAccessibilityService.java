package com.netgamer.facemouse;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 얼굴 마우스의 화면 쪽 담당(접근성 서비스).
 *
 * 접근성 서비스이기 때문에 할 수 있는 일:
 *   - TYPE_ACCESSIBILITY_OVERLAY: 유튜브·브라우저·메신저 등 "어떤 앱 위에도" 커서와
 *     작은 조작 패널을 띄운다(다른 앱 권한 필요 없음).
 *   - dispatchGesture: 커서 위치에 실제 터치를 넣는다. 다른 앱 화면에서도 클릭이 된다.
 *
 * 카메라 추적은 CameraTrackerService 가 하고, 여기서는 그 결과(FaceMouseState)를 읽어
 * 커서를 옮기고 입 벌림 클릭을 실행한다.
 */
public class FaceMouseAccessibilityService extends AccessibilityService implements FaceMouseBus.Listener {

    private static final String TAG = "FaceMouseA11y";
    private static final long FRAME_INTERVAL_MS = 20L;
    /** 오버레이가 없을 때는 자주 깨지 않는다(배터리). */
    private static final long IDLE_INTERVAL_MS = 400L;
    private static final long MIN_CLICK_GAP_MS = 120L;

    private static volatile FaceMouseAccessibilityService instance;

    /** 접근성 서비스가 연결돼 있으면(오버레이를 띄울 수 있으면) 그 인스턴스. */
    public static FaceMouseAccessibilityService getInstance() {
        return instance;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    private WindowManager windowManager;
    private CursorOverlayView cursorView;
    private Panel panel;
    private FaceMouseState state;

    private boolean overlayShown;
    private boolean paused;
    private long lastClickAtMs;

    private final Runnable frameTick = new Runnable() {
        @Override
        public void run() {
            syncOverlayVisibility();
            if (overlayShown) {
                updateCursor();
            }
            handler.postDelayed(this, overlayShown ? FRAME_INTERVAL_MS : IDLE_INTERVAL_MS);
        }
    };

    /*--------------------------------------------------------------------------------*/
    /* 생명주기                                                                        */
    /*--------------------------------------------------------------------------------*/

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        state = FaceMouseState.get(this);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        FaceMouseBus.addListener(this);
        handler.post(frameTick);
        Log.i(TAG, "접근성 서비스 연결됨");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 창 전환 이벤트는 쓰지 않는다. 커서 갱신은 프레임 타이머로 한다.
    }

    @Override
    public void onInterrupt() {
        // 시스템이 서비스를 잠시 멈출 때. 오버레이는 그대로 두고 다음 연결을 기다린다.
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        cleanup();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanup();
        super.onDestroy();
    }

    private void cleanup() {
        handler.removeCallbacks(frameTick);
        FaceMouseBus.removeListener(this);
        hideOverlay();
        if (instance == this) {
            instance = null;
        }
    }

    /*--------------------------------------------------------------------------------*/
    /* 이벤트                                                                          */
    /*--------------------------------------------------------------------------------*/

    @Override
    public void onTracking(TrackingSnapshot snapshot) {
        // 커서 갱신은 frameTick 에서 한다(프레임 타이머 하나로 통일).
    }

    @Override
    public void onMouthClick(long openMs) {
        if (!overlayShown || paused || state == null) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - lastClickAtMs < MIN_CLICK_GAP_MS) {
            return;
        }
        lastClickAtMs = now;
        float x = (float) state.cursorX();
        float y = (float) state.cursorY();
        if (cursorView != null) {
            cursorView.playRipple(x, y);
        }
        dispatchTap(x, y);
        Log.d(TAG, "입 벌림 클릭 (입 벌린 시간 " + openMs + "ms)");
    }

    @Override
    public void onTrackerStateChanged(boolean running) {
        syncOverlayVisibility();
    }

    @Override
    public void onZeroRequested() {
        zeroNow();
    }

    /*--------------------------------------------------------------------------------*/
    /* 오버레이                                                                        */
    /*--------------------------------------------------------------------------------*/

    private void syncOverlayVisibility() {
        boolean shouldShow = FaceMouseBus.isTrackerRunning();
        if (shouldShow && !overlayShown) {
            showOverlay();
        } else if (!shouldShow && overlayShown) {
            hideOverlay();
        }
    }

    private void showOverlay() {
        if (windowManager == null || overlayShown) {
            return;
        }
        try {
            cursorView = new CursorOverlayView(this);
            WindowManager.LayoutParams cursorParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            cursorParams.gravity = Gravity.TOP | Gravity.START;
            windowManager.addView(cursorView, cursorParams);

            panel = new Panel(this, panelActions);
            panel.setPaused(paused, false);
            WindowManager.LayoutParams panelParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            panelParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
            panelParams.x = dp(6);
            windowManager.addView(panel, panelParams);
            overlayShown = true;
        } catch (Exception e) {
            Log.e(TAG, "오버레이를 띄우지 못했습니다", e);
            hideOverlay();
        }
    }

    private void hideOverlay() {
        if (windowManager != null) {
            if (cursorView != null) {
                try {
                    windowManager.removeView(cursorView);
                } catch (Exception ignored) {
                }
            }
            if (panel != null) {
                try {
                    windowManager.removeView(panel);
                } catch (Exception ignored) {
                }
            }
        }
        cursorView = null;
        panel = null;
        overlayShown = false;
    }

    private void updateCursor() {
        if (cursorView == null || state == null) {
            return;
        }
        cursorView.setCursor((float) state.cursorX(), (float) state.cursorY());
        float alpha;
        if (paused) {
            alpha = 0.22f;
        } else if (state.isFaceVisibleNow()) {
            alpha = 1.0f;
        } else {
            alpha = 0.35f;
        }
        cursorView.setAlpha(alpha);
    }

    /*--------------------------------------------------------------------------------*/
    /* 동작                                                                            */
    /*--------------------------------------------------------------------------------*/

    private final Panel.Actions panelActions = new Panel.Actions() {
        @Override
        public void onZero() {
            zeroNow();
        }

        @Override
        public void onTogglePause(boolean paused) {
            FaceMouseAccessibilityService.this.paused = paused;
            updateCursor();
            toast(paused ? getString(R.string.toast_paused) : getString(R.string.toast_resumed));
        }

        @Override
        public void onStop() {
            handler.post(() -> {
                CameraTrackerService.stop(FaceMouseAccessibilityService.this);
                hideOverlay();
                toast(getString(R.string.toast_stopped));
            });
        }
    };

    private void zeroNow() {
        if (state == null) {
            return;
        }
        state.zeroNow();
        if (cursorView != null) {
            cursorView.playRipple(0.5f, 0.5f);
        }
        toast(getString(R.string.toast_zeroed));
    }

    /** 커서 위치(0~1)에 실제 터치를 넣는다. */
    private void dispatchTap(float nx, float ny) {
        DisplayMetrics dm = new DisplayMetrics();
        try {
            windowManager.getDefaultDisplay().getRealMetrics(dm);
        } catch (Exception e) {
            dm = getResources().getDisplayMetrics();
        }
        float px = Math.max(1f, Math.min(dm.widthPixels - 2f, nx * dm.widthPixels));
        float py = Math.max(1f, Math.min(dm.heightPixels - 2f, ny * dm.heightPixels));

        Path path = new Path();
        path.moveTo(px, py);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0L, 60L);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        boolean ok = dispatchGesture(gesture, null, null);
        if (!ok) {
            Log.w(TAG, "터치를 넣지 못했습니다");
        }
    }

    private void toast(String msg) {
        try {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /*--------------------------------------------------------------------------------*/
    /* 조작 패널 (프로스티드 화이트 알약 + 벡터 아이콘)                                  */
    /*--------------------------------------------------------------------------------*/

    /**
     * 화면 오른쪽에 붙는 작은 조작 패널: 영점 · 정지/재개 · 종료.
     * 서비스와 화면 캡처 테스트가 같은 뷰를 쓰도록 따로 떼어 두었다.
     */
    public static class Panel extends LinearLayout {

        /** 패널 버튼이 부르는 동작. */
        public interface Actions {
            void onZero();

            void onTogglePause(boolean paused);

            void onStop();
        }

        private final Actions actions;
        private final ImageView pauseIcon;
        private final TextView pauseLabel;
        private boolean paused;

        public Panel(Context context, Actions actions) {
            super(context);
            this.actions = actions;
            setOrientation(VERTICAL);
            setBackgroundResource(R.drawable.panel_bg);
            int pad = dp(6);
            setPadding(pad, pad, pad, pad);
            setElevation(dp(8));

            // 손잡이 느낌의 작은 막대
            View grip = new View(context);
            GradientDrawable gripBg = new GradientDrawable();
            gripBg.setColor(Color.argb(38, 16, 24, 40));
            gripBg.setCornerRadius(dp(2));
            grip.setBackground(gripBg);
            LayoutParams gripLp = new LayoutParams(dp(18), dp(3));
            gripLp.gravity = Gravity.CENTER_HORIZONTAL;
            gripLp.bottomMargin = dp(5);
            addView(grip, gripLp);

            addView(makeItem(context, R.drawable.ic_zero, R.string.panel_zero,
                    R.id.panel_zero_button, v -> actions.onZero()));

            View pause = makeItem(context, R.drawable.ic_pause, R.string.panel_pause,
                    R.id.panel_pause_button, v -> setPaused(!paused));
            pauseIcon = pause.findViewById(R.id.panel_item_icon);
            pauseLabel = pause.findViewById(R.id.panel_item_label);
            addView(pause);

            addView(makeItem(context, R.drawable.ic_close, R.string.panel_stop,
                    R.id.panel_stop_button, v -> actions.onStop()));

            // 손잡이는 항상 맨 위
            removeView(grip);
            addView(grip, 0);

            updatePauseVisuals();
        }

        /** 정지/재개. 누른 것이 아니면(패널을 다시 띄울 때) notify=false 로 소리 없이 맞춘다. */
        public void setPaused(boolean paused) {
            setPaused(paused, true);
        }

        public void setPaused(boolean paused, boolean notify) {
            boolean changed = this.paused != paused;
            this.paused = paused;
            updatePauseVisuals();
            if (notify && changed && actions != null) {
                actions.onTogglePause(paused);
            }
        }

        public boolean isPaused() {
            return paused;
        }

        private void updatePauseVisuals() {
            if (pauseIcon == null || pauseLabel == null) {
                return;
            }
            pauseIcon.setImageResource(paused ? R.drawable.ic_play : R.drawable.ic_pause);
            pauseIcon.setImageTintList(ColorStateList.valueOf(
                    paused ? Palette.ACCENT : Palette.INK));
            pauseLabel.setText(paused ? R.string.panel_resume : R.string.panel_pause);
            pauseLabel.setTextColor(paused ? Palette.ACCENT : Palette.INK);
        }

        private View makeItem(Context context, int iconRes, int labelRes, int id,
                              OnClickListener listener) {
            LinearLayout item = new LinearLayout(context);
            item.setId(id);
            item.setOrientation(VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setBackgroundResource(R.drawable.panel_btn_bg);
            item.setPadding(dp(4), dp(7), dp(4), dp(6));
            item.setClickable(true);
            item.setFocusable(true);
            item.setOnClickListener(listener);
            LayoutParams lp = new LayoutParams(dp(52), LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(3);
            item.setLayoutParams(lp);

            ImageView icon = new ImageView(context);
            icon.setId(R.id.panel_item_icon);
            icon.setImageResource(iconRes);
            icon.setImageTintList(ColorStateList.valueOf(Palette.INK));
            item.addView(icon, new LayoutParams(dp(20), dp(20)));

            TextView label = new TextView(context);
            label.setId(R.id.panel_item_label);
            label.setText(labelRes);
            label.setTextSize(9.5f);
            label.setTextColor(Palette.INK);
            label.setGravity(Gravity.CENTER);
            LayoutParams labelLp = new LayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = dp(3);
            item.addView(label, labelLp);
            return item;
        }

        private int dp(float v) {
            return Math.round(v * getResources().getDisplayMetrics().density);
        }
    }

    /** 패널에서 쓰는 색(테마 없이도 같은 색이 나오도록 상수로 둔다). */
    private static final class Palette {
        static final int ACCENT = Color.rgb(0x12, 0xB8, 0x86);
        static final int INK = Color.rgb(0x19, 0x1F, 0x28);

        private Palette() {
        }
    }
}
