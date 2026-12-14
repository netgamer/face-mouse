package com.netgamer.facemouse.core;

/**
 * "입을 벌렸다 닫으면 클릭" 판정 상태 머신 (v3).
 *
 * <p>v2 는 눈 깜빡임으로 클릭했는데, 지현님이 실기기에서 "얼굴을 움직이기만 하는데도
 * 자꾸 클릭이 된다" 고 했다. 고개를 돌리면 눈 확률이 흔들려 오클릭이 났기 때문이다.
 * v3 는 눈을 아예 보지 않고 <b>입 벌림(입술 안쪽 간격)</b> 만 본다.
 * 입은 고개를 돌린다고 벌어지지 않으므로, 고개만 움직여서는 클릭이 나지 않는다.
 *
 * <p>판정 규칙(모두 만족해야 클릭 1회):
 * <ol>
 *   <li><b>대기(Armed)</b>: {@code mouthOpenRatio < closedThreshold(0.035)} 인 프레임이
 *       {@code armFrames(3)} 개 연속 확인돼야 감지를 시작한다. 즉 입을 다물고 있는
 *       평소 상태를 먼저 확인한다. 이 확인 전에는 절대 클릭하지 않는다.</li>
 *   <li><b>열림(Opened)</b>: {@code ratio >= openThreshold}(기본 0.075, 설정에서
 *       0.05~0.14 조절) 가 <b>100ms 이상</b> 유지되어야 열림으로 인정한다.
 *       한 프레임만 튄 값(스파이크)은 열림이 아니다. 또 <b>2프레임 이상</b> 열린 채로
 *       유지된 것이 확인돼야 한다(프레임이 느리게 들어오는 기기에서도 1프레임 튐을
 *       막기 위해서).</li>
 *   <li><b>닫힘(Closed → 클릭)</b>: 열린 상태에서 {@code ratio < closeThreshold(0.045)}
 *       로 돌아오면 <b>클릭 1회</b>. 닫힘 임계값(0.045)을 열림 임계값(0.075)보다 낮게 둬서
 *       (히스테리시스) 경계에서 값이 흔들려도 클릭이 두 번 나지 않는다.</li>
 *   <li><b>너무 오래 벌리면 무시</b>: {@code 2000ms} 를 넘게 벌리고 있으면 하품·딴짓으로
 *       보고 그 열림은 클릭으로 치지 않는다. 다시 다문 뒤부터 새로 센다.</li>
 *   <li><b>쿨다운</b>: 클릭 뒤 {@code 700ms} 동안은 새 판정을 무시하고, 끝나도 다시
 *       다문 상태 3프레임부터 확인한다.</li>
 *   <li><b>윤곽선 없는 프레임</b>(ratio 없음)은 건너뛴다. 1초 넘게 윤곽선이 안 잡히면
 *       판정을 버리고 대기부터 다시 한다. 얼굴을 놓치면 즉시 버린다.</li>
 * </ol>
 *
 * <p>순수 자바라 JVM 단위 테스트로 전수 검증한다(가짜 시계로 시간 흐름을 만든다).
 */
public final class MouthClickDetector {

    /** 프레임 하나를 먹였을 때의 판정 결과. */
    public enum Result {
        /** 아무 일도 없음(다물고 있음, 벌리는 중, 유지 중 등) */
        NONE,
        /** 벌렸다 닫음 → 클릭 */
        CLICK,
        /** 열린 시간이 너무 짧아 무시(1프레임 튐·자연스러운 입놀림) */
        TOO_SHORT,
        /** 너무 오래 벌리고 있어 무시(하품 등) */
        TOO_LONG
    }

    private enum State {
        /** 아직 "입을 다물고 있다" 는 증거가 모자람. 이 상태에서는 절대 클릭하지 않는다. */
        UNARMED,
        /** 다문 상태 확인됨 — 입 벌림 감지 중 */
        ARMED,
        /** 입을 벌리고 있음 */
        OPEN,
        /** 클릭 직후 쿨다운 */
        COOLDOWN
    }

    /** 민감도 설정. 값이 바뀌면 setConfig 로 갈아 끼운다. */
    public static final class Config {
        /** 이 값 이상이면 "입을 벌렸다" 로 본다. 설정 슬라이더(0.05~0.14)가 이 값을 바꾼다. */
        public double openThreshold;
        /** 이 값 아래로 내려오면 "입을 다물었다" → 클릭. */
        public double closeThreshold;
        /** 이 값보다 낮은 프레임이 armFrames 개 연속이어야 감지를 시작한다. */
        public double closedThreshold;
        /** 대기에 필요한 연속 "다문" 프레임 수. */
        public int armFrames;
        /** 열림으로 인정하려면 최소 이만큼의 프레임이 열림 상태여야 한다. */
        public int minOpenFrames;
        /** 열린 시간이 이 시간(ms) 미만이면 무시. */
        public long minOpenMs;
        /** 열린 시간이 이 시간(ms) 을 넘으면 무시(하품). */
        public long maxOpenMs;
        /** 클릭 뒤 이 시간(ms) 동안 새 판정 무시. */
        public long cooldownMs;
        /** 윤곽선이 이 시간(ms) 넘게 안 잡히면 판정을 버린다. */
        public long staleMs;

        public Config() {
            this.openThreshold = 0.075;
            this.closeThreshold = 0.045;
            this.closedThreshold = 0.035;
            this.armFrames = 3;
            this.minOpenFrames = 2;
            this.minOpenMs = 100L;
            this.maxOpenMs = 2000L;
            this.cooldownMs = 700L;
            this.staleMs = 1000L;
        }

        public Config copy() {
            Config c = new Config();
            c.openThreshold = openThreshold;
            c.closeThreshold = closeThreshold;
            c.closedThreshold = closedThreshold;
            c.armFrames = armFrames;
            c.minOpenFrames = minOpenFrames;
            c.minOpenMs = minOpenMs;
            c.maxOpenMs = maxOpenMs;
            c.cooldownMs = cooldownMs;
            c.staleMs = staleMs;
            return c;
        }

        /** 사용자가 고른 "입 벌림 민감도"(0.05~0.14)를 열림 임계값으로 넣는다. */
        public Config withOpenThreshold(double threshold) {
            double v = threshold;
            if (Double.isNaN(v)) {
                v = new Config().openThreshold;
            }
            this.openThreshold = Math.max(0.02, Math.min(0.30, v));
            return this;
        }
    }

    private Config config = new Config();
    private State state = State.UNARMED;
    private int closedFrames;
    private int openFrames;
    private long openedAtMs;
    private long cooldownUntilMs;
    private long lastValidMs;
    private long lastOpenMs = -1L;
    private int clickCount;

    public MouthClickDetector() {
    }

    public MouthClickDetector(Config config) {
        setConfig(config);
    }

    public void setConfig(Config config) {
        this.config = (config == null) ? new Config() : config;
    }

    public Config getConfig() {
        return config;
    }

    /** 마지막으로 클릭이 된 열림의 지속 시간(ms). 없으면 -1. */
    public long getLastOpenMs() {
        return lastOpenMs;
    }

    public int getClickCount() {
        return clickCount;
    }

    /** 다문 상태 확인을 마치고 입 벌림을 감지 중인지. */
    public boolean isArmed() {
        return state == State.ARMED;
    }

    /** 지금 입을 벌린 상태로 보고 있는지. */
    public boolean isOpen() {
        return state == State.OPEN;
    }

    public void reset() {
        state = State.UNARMED;
        closedFrames = 0;
        openFrames = 0;
        openedAtMs = 0L;
        cooldownUntilMs = 0L;
        lastValidMs = 0L;
        lastOpenMs = -1L;
        clickCount = 0;
    }

    /**
     * 카메라 프레임 한 장을 판정한다.
     *
     * @param nowMs     프레임 시각(ms, 단조 증가)
     * @param ratio     입 벌림 비율(0 이상), 모르면 음수({@link MouthOpenCalculator#INVALID})
     * @param faceFound 얼굴이 검출됐는지
     */
    public Result onFrame(long nowMs, double ratio, boolean faceFound) {
        if (!faceFound) {
            // 얼굴이 사라졌다: 벌리고 있던 판정을 버리고, 돌아오면 다시 다문 확인부터.
            state = State.UNARMED;
            closedFrames = 0;
            openFrames = 0;
            return Result.NONE;
        }
        if (!isValidRatio(ratio)) {
            // 윤곽선이 없는 프레임: 판정 정보가 없으므로 그냥 건너뛴다.
            // (절대 "다물었다" 로 처리하지 않는다 — 그게 오클릭의 원인이 된다)
            if (state != State.UNARMED && nowMs - lastValidMs > config.staleMs) {
                state = State.UNARMED;
                closedFrames = 0;
                openFrames = 0;
            }
            return Result.NONE;
        }
        lastValidMs = nowMs;

        switch (state) {
            case UNARMED:
                if (ratio < config.closedThreshold) {
                    closedFrames++;
                    if (closedFrames >= Math.max(1, config.armFrames)) {
                        state = State.ARMED;
                        closedFrames = 0;
                    }
                } else {
                    // 다물지 않은 프레임이 나오면 처음부터 다시 센다.
                    closedFrames = 0;
                }
                return Result.NONE;

            case ARMED:
                if (ratio >= config.openThreshold) {
                    state = State.OPEN;
                    openedAtMs = nowMs;
                    openFrames = 1;
                }
                // 다문값과 열림값 사이(히스테리시스 구간)는 그대로 대기한다.
                return Result.NONE;

            case OPEN: {
                if (ratio < config.closeThreshold) {
                    long held = Math.max(0L, nowMs - openedAtMs);
                    boolean longEnough = held >= config.minOpenMs
                            && openFrames >= Math.max(1, config.minOpenFrames);
                    if (!longEnough) {
                        // 1프레임만 튀고 바로 닫힌 경우 → 클릭 아님. 다시 다문 확인부터.
                        state = State.UNARMED;
                        closedFrames = 0;
                        openFrames = 0;
                        return Result.TOO_SHORT;
                    }
                    lastOpenMs = held;
                    clickCount++;
                    state = State.COOLDOWN;
                    cooldownUntilMs = nowMs + config.cooldownMs;
                    openFrames = 0;
                    return Result.CLICK;
                }
                // 닫힘 판정에 걸리지 않았다 = 이 프레임도 "벌린 채로 유지" 됐다.
                // (프레임이 느린 기기에서 1프레임 튐이 100ms 를 넘겨 클릭이 되는 것을 막는 두 번째 겹)
                openFrames++;
                if (nowMs - openedAtMs > config.maxOpenMs) {
                    // 하품처럼 너무 오래 벌리고 있다: 이번 열림은 무시하고 닫힘을 기다린다.
                    state = State.UNARMED;
                    closedFrames = 0;
                    openFrames = 0;
                    return Result.TOO_LONG;
                }
                return Result.NONE;
            }

            case COOLDOWN:
            default:
                if (nowMs >= cooldownUntilMs) {
                    // 쿨다운이 끝나도 곧바로 감지 상태로 돌리지 않고, 다문 증거부터 다시 모은다.
                    state = State.UNARMED;
                    closedFrames = (ratio < config.closedThreshold) ? 1 : 0;
                    openFrames = 0;
                }
                return Result.NONE;
        }
    }

    private static boolean isValidRatio(double ratio) {
        return !Double.isNaN(ratio) && !Double.isInfinite(ratio) && ratio >= 0.0;
    }
}
