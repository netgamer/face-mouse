package com.netgamer.facemouse.core;

/**
 * ML Kit 얼굴 윤곽선에서 "입 벌림 비율(mouthOpenRatio)" 을 계산한다.
 *
 * <p>ML Kit 는 얼굴 윤곽선을 {@code CONTOUR_MODE_ALL} 로 켜면 입술 안쪽 경계를
 * 두 줄로 준다.
 * <ul>
 *   <li>{@code FaceContour.UPPER_LIP_BOTTOM} — 윗입술의 <b>아랫</b> 경계 (9점)</li>
 *   <li>{@code FaceContour.LOWER_LIP_TOP} — 아랫입술의 <b>윗</b> 경계 (9점)</li>
 * </ul>
 * 입을 다물면 이 두 경계가 거의 붙어 있고, 벌리면 사이가 벌어진다.
 * 그 간격(px)을 얼굴 크기(바운딩 박스 높이, px)로 나눠 0~ 값으로 만든다.
 * 얼굴이 카메라에서 멀어져 작게 잡혀도, 폰을 조금 내려다보거나 고개를 돌려
 * 얼굴이 기울어도 "얼굴 높이 대비 비율" 이라 값이 비슷하게 유지된다.
 *
 * <p>입꼬리 쪽 점은 고개를 좌우로 돌리면 크게 흔들리므로, 윤곽선 <b>가운데 3점</b>만
 * 쓴다. 그 3점의 <b>중앙값</b>을 쓰는 이유는 점 하나가 튀어도 값이 흔들리지 않게
 * 하기 위해서다.
 *
 * <p>순수 자바(안드로이드 의존 없음)라 JVM 단위 테스트로 검증한다.
 */
public final class MouthOpenCalculator {

    /** 계산할 수 없는 프레임(윤곽선 없음·점 부족·얼굴 크기 0). */
    public static final double INVALID = -1.0;

    /** 가운데에서 쓸 점 개수. */
    static final int CENTER_SAMPLES = 3;

    /** 윤곽선이 망가졌을 때를 대비한 상한(얼굴 높이의 절반). */
    static final double MAX_RATIO = 0.5;

    private MouthOpenCalculator() {
    }

    /**
     * 입 벌림 비율을 계산한다.
     *
     * @param upperLipBottomY 윗입술 아래 경계 점들의 Y(이미지 좌표, 위가 작음)
     * @param lowerLipTopY    아랫입술 위 경계 점들의 Y
     * @param faceHeightPx    얼굴 바운딩 박스 높이(px)
     * @return 0 이상의 비율, 계산할 수 없으면 {@link #INVALID}
     */
    public static double ratio(double[] upperLipBottomY, double[] lowerLipTopY, double faceHeightPx) {
        if (upperLipBottomY == null || lowerLipTopY == null) {
            return INVALID;
        }
        if (upperLipBottomY.length < 3 || lowerLipTopY.length < 3) {
            return INVALID;
        }
        if (!(faceHeightPx > 0.0) || Double.isInfinite(faceHeightPx)) {
            return INVALID;
        }

        double upper = centerMedian(upperLipBottomY);
        double lower = centerMedian(lowerLipTopY);
        if (Double.isNaN(upper) || Double.isNaN(lower)) {
            return INVALID;
        }

        // 이미지 좌표는 아래로 갈수록 Y 가 커진다. 아랫입술이 윗입술보다 아래(큰 Y).
        double gap = lower - upper;
        if (gap < 0.0) {
            // 윤곽선이 뒤집혀 나온 프레임: 다문 것으로 본다(음수 비율 금지).
            gap = 0.0;
        }
        double ratio = gap / faceHeightPx;
        if (Double.isNaN(ratio) || Double.isInfinite(ratio)) {
            return INVALID;
        }
        return Math.min(ratio, MAX_RATIO);
    }

    /** 점 배열 가운데 3점의 중앙값(작은 순서로 정렬한 가운데 값). */
    static double centerMedian(double[] ys) {
        int n = ys.length;
        int span = Math.min(CENTER_SAMPLES, n);
        int start = (n - span) / 2;

        double[] sample = new double[span];
        int count = 0;
        for (int i = start; i < start + span; i++) {
            double y = ys[i];
            if (!Double.isNaN(y) && !Double.isInfinite(y)) {
                sample[count++] = y;
            }
        }
        if (count == 0) {
            return Double.NaN;
        }
        if (count == 1) {
            return sample[0];
        }
        java.util.Arrays.sort(sample, 0, count);
        if (count % 2 == 1) {
            return sample[count / 2];
        }
        return (sample[count / 2 - 1] + sample[count / 2]) / 2.0;
    }
}
