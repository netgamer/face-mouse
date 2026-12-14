package com.netgamer.facemouse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * 버스 → FaceMouseState → 영점/스무딩 → 커서 좌표까지의 실제 배선을 확인한다.
 * (카메라 없이 프레임을 직접 넣어 본다)
 *
 * v3: 프레임이 싣는 값이 눈 뜰 확률에서 입 벌림 비율로 바뀌었고, 클릭 이벤트 이름도
 * onMouthClick 으로 바뀌었다.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class FaceMouseStateTest {

    private static TrackingSnapshot face(long ts, double yaw, double pitch) {
        return new TrackingSnapshot(true, yaw, pitch, 0.02, 0.3, ts);
    }

    @Test
    public void framesMoveCursorAfterAutoCalibration() {
        FaceMouseState state = FaceMouseState.get(ApplicationProvider.getApplicationContext());
        state.requestAutoCalibration();

        // 8프레임 평균 영점(모두 yaw=5, pitch=0) → 그 자세가 중앙
        long t = 1000L;
        for (int i = 0; i < 8; i++) {
            FaceMouseBus.publish(face(t + i * 20L, 5.0, 0.0));
        }
        assertEquals(0.5, state.cursorX(), 0.001);
        assertEquals(0.5, state.cursorY(), 0.001);
        assertTrue(state.isCalibrated());

        // 오른쪽으로 10도 → 오른쪽 절반 이상으로 이동(스무딩 때문에 몇 프레임 필요)
        for (int i = 0; i < 40; i++) {
            FaceMouseBus.publish(face(t + 200L + i * 20L, 15.0, 0.0));
        }
        assertTrue("오른쪽으로 가야 한다: " + state.cursorX(), state.cursorX() > 0.6);
        assertEquals(0.5, state.cursorY(), 0.01);
        assertTrue(state.isFaceVisibleNow());
    }

    @Test
    public void mouthRatioAndClickAreTracked() {
        FaceMouseState state = FaceMouseState.get(ApplicationProvider.getApplicationContext());

        // 프레임의 입 벌림 비율이 그대로 공유된다(테스트 영역 표시용)
        FaceMouseBus.publish(new TrackingSnapshot(true, 0.0, 0.0, 0.091, 0.32, 1000L));
        assertEquals(0.091, state.mouthOpenRatio(), 1e-9);

        // 입 벌렸다 닫은 클릭 이벤트가 세어지고, 벌리고 있던 시간이 남는다
        int before = state.mouthClickCount();
        FaceMouseBus.publishMouthClick(180L);
        assertEquals(before + 1, state.mouthClickCount());
        assertEquals(180L, state.lastMouthOpenMs());

        // 얼굴이 사라지면 비율은 "모름(-1)" 이 되고, 보이는 중이 아니게 된다
        FaceMouseBus.publish(TrackingSnapshot.missing(999999L));
        assertEquals(-1.0, state.mouthOpenRatio(), 1e-9);
        assertTrue(!state.isFaceVisibleNow());
    }

    @Test
    public void zeroButtonRecentersCurrentPosture() {
        FaceMouseState state = FaceMouseState.get(ApplicationProvider.getApplicationContext());
        state.requestAutoCalibration();
        long t = 5000L;
        for (int i = 0; i < 8; i++) {
            FaceMouseBus.publish(face(t + i * 20L, 0.0, 0.0));
        }
        for (int i = 0; i < 40; i++) {
            FaceMouseBus.publish(face(t + 300L + i * 20L, 18.0, 8.0));
        }
        assertTrue(state.cursorX() > 0.7);

        state.zeroNow(); // 여기 자세가 새 중앙
        assertEquals(0.5, state.cursorX(), 0.001);
        assertEquals(0.5, state.cursorY(), 0.001);
        FaceMouseBus.publish(face(t + 2000L, 18.0, 8.0));
        assertEquals(0.5, state.cursorX(), 0.001);
    }

    @Test
    public void trackingStopResetsCursor() {
        FaceMouseState state = FaceMouseState.get(ApplicationProvider.getApplicationContext());
        FaceMouseBus.publishTrackerState(true);
        FaceMouseBus.publishTrackerState(false);
        assertEquals(0.5, state.cursorX(), 0.001);
        assertEquals(0.5, state.cursorY(), 0.001);
    }
}
