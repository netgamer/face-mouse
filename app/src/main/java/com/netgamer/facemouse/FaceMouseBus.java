package com.netgamer.facemouse;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 앱 안에서만 쓰는 아주 작은 이벤트 버스.
 *
 * 카메라 서비스(추적·입 벌림 판정)와 화면 쪽(접근성 오버레이, 메인 액티비티)이
 * 같은 프로세스에서 도니 바인더나 브로드캐스트 없이 이 객체 하나로 주고받는다.
 */
public final class FaceMouseBus {

    public interface Listener {
        /** 카메라 프레임 하나의 추적 결과. */
        void onTracking(TrackingSnapshot snapshot);

        /** 입을 벌렸다 닫아 클릭이 확정됐을 때. openMs = 입을 벌리고 있던 시간. */
        void onMouthClick(long openMs);

        /** 추적 시작/중지. */
        void onTrackerStateChanged(boolean running);

        /** 사용자가 [영점] 을 눌렀을 때(따라서 지금 자세를 영점으로 잡으라는 신호). */
        void onZeroRequested();
    }

    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile TrackingSnapshot latest = TrackingSnapshot.missing(0L);
    private static volatile boolean trackerRunning;

    private FaceMouseBus() {
    }

    public static void addListener(Listener l) {
        if (l != null && !LISTENERS.contains(l)) {
            LISTENERS.add(l);
        }
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    public static TrackingSnapshot latest() {
        return latest;
    }

    public static boolean isTrackerRunning() {
        return trackerRunning;
    }

    public static void publish(TrackingSnapshot snapshot) {
        latest = snapshot;
        for (Listener l : LISTENERS) {
            l.onTracking(snapshot);
        }
    }

    public static void publishMouthClick(long openMs) {
        for (Listener l : LISTENERS) {
            l.onMouthClick(openMs);
        }
    }

    public static void publishTrackerState(boolean running) {
        trackerRunning = running;
        for (Listener l : LISTENERS) {
            l.onTrackerStateChanged(running);
        }
    }

    public static void publishZeroRequest() {
        for (Listener l : LISTENERS) {
            l.onZeroRequested();
        }
    }
}
