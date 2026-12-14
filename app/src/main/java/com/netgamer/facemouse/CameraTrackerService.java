package com.netgamer.facemouse;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.PointF;
import android.graphics.Rect;
import android.media.Image;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceContour;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.netgamer.facemouse.core.MouthClickDetector;
import com.netgamer.facemouse.core.MouthOpenCalculator;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 전면 카메라로 얼굴을 추적하는 포그라운드 서비스(Android 14+ camera 타입).
 *
 * - CameraX ImageAnalysis 로 프레임을 받아 ML Kit 얼굴 검출에 넘긴다.
 * - ML Kit 얼굴 <b>윤곽선</b>(입술 안쪽 경계)으로 입 벌림 비율을 재고,
 *   {@link MouthClickDetector} 로 "입을 벌렸다 닫으면 클릭" 을 판정한다.
 * - 결과는 FaceMouseBus 로 화면 쪽(접근성 오버레이 / 메인 액티비티)에 전달한다.
 *
 * v3 변경: 눈 깜빡임(분류 모드) 대신 윤곽선 모드를 쓴다. 눈 확률은 고개를 돌리기만 해도
 * 0.2~0.4 로 흔들려 오클릭이 났지만, 입술 간격은 고개를 돌린다고 벌어지지 않는다.
 *
 * 서비스가 따로 있는 이유: 액티비티가 화면에서 사라져도(다른 앱을 쓰는 동안에도)
 * 카메라 추적이 계속되어야 하고, Android 14 부터는 포그라운드(camera) 서비스에서만
 * 백그라운드 카메라 접근이 허용되기 때문이다.
 */
public class CameraTrackerService extends Service implements LifecycleOwner {

    private static final String TAG = "FaceMouseCamera";
    private static final String CHANNEL_ID = "face_mouse_tracking";
    private static final int NOTIFICATION_ID = 4242;
    private static final long CONFIG_REFRESH_MS = 1000L;

    /**
     * 윤곽선 검출은 얼굴이 화면에서 200x200px 이상이어야 정확하다는 ML Kit 권고가 있다.
     * 640x480 은 얼굴이 조금만 멀어져도 그 아래로 내려가므로 4:3 의 960x720 을 요청한다.
     */
    private static final Size TARGET_RESOLUTION = new Size(960, 720);

    private final LifecycleRegistry lifecycleRegistry = new LifecycleRegistry(this);
    private ExecutorService analysisExecutor;
    private ImageAnalysis imageAnalysis;
    private ProcessCameraProvider cameraProvider;
    private FaceDetector detector;
    private MouthClickDetector mouthClickDetector;

    private volatile boolean started;
    private long lastConfigRefreshMs;

    /*--------------------------------------------------------------------------------*/
    /* 시작 / 중지                                                                     */
    /*--------------------------------------------------------------------------------*/

    public static void start(Context context) {
        Intent i = new Intent(context, CameraTrackerService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, CameraTrackerService.class));
    }

    /*--------------------------------------------------------------------------------*/
    /* 서비스 생명주기                                                                 */
    /*--------------------------------------------------------------------------------*/

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        analysisExecutor = Executors.newSingleThreadExecutor();

        /*
         * v3 검출 옵션: 윤곽선(입술 간격)만 쓴다. 분류(눈/웃음)는 끈다.
         *
         * - PERFORMANCE_MODE_ACCURATE 를 쓰는 이유: ML Kit 문서에 "LANDMARK_MODE_NONE +
         *   CONTOUR_MODE_ALL + CLASSIFICATION_MODE_NONE + PERFORMANCE_MODE_FAST 를 함께 쓰면
         *   고개 각도(Euler X/Y/Z)를 보고하지 않는다" 고 되어 있다. 고개 각도가 없으면
         *   커서가 움직이지 않으므로, 각도를 확실히 받는 ACCURATE 모드로 둔다.
         * - enableTracking() 은 쓰지 않는다: 윤곽선을 켜면 가장 큰 얼굴 하나만 검출되고,
         *   ML Kit 도 윤곽선+추적 동시 사용을 권하지 않는다.
         * - 모델은 APK 안에 들어 있는 번들 모델(contours.tfl, MFT_fssd_accgray.pb)만 쓴다.
         *   인터넷 권한이 없어도 동작한다.
         */
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.2f)
                .build();
        detector = FaceDetection.getClient(options);
        mouthClickDetector = new MouthClickDetector();
        refreshDetectorConfig();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!hasCameraPermission()) {
            Log.w(TAG, "카메라 권한이 없어 추적을 시작할 수 없습니다");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!started) {
            startForegroundCompat();
            bindCamera();
            FaceMouseState.get(this).requestAutoCalibration();
            FaceMouseBus.publishTrackerState(true);
            started = true;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        started = false;
        FaceMouseBus.publishTrackerState(false);
        if (cameraProvider != null) {
            try {
                cameraProvider.unbindAll();
            } catch (Exception ignored) {
            }
            cameraProvider = null;
        }
        if (detector != null) {
            detector.close();
            detector = null;
        }
        if (analysisExecutor != null) {
            analysisExecutor.shutdownNow();
            analysisExecutor = null;
        }
        lifecycleRegistry.setCurrentState(Lifecycle.State.DESTROYED);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public Lifecycle getLifecycle() {
        return lifecycleRegistry;
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    /*--------------------------------------------------------------------------------*/
    /* 포그라운드 알림                                                                 */
    /*--------------------------------------------------------------------------------*/

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(getString(R.string.notif_channel_desc));
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
    }

    private void startForegroundCompat() {
        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        Notification notification = builder
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(R.drawable.ic_stat_eye)
                .setContentIntent(open)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    /*--------------------------------------------------------------------------------*/
    /* 카메라                                                                          */
    /*--------------------------------------------------------------------------------*/

    private void bindCamera() {
        final ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
            } catch (Exception e) {
                Log.e(TAG, "카메라를 열 수 없습니다", e);
                stopSelf();
                return;
            }
            ResolutionSelector resolutionSelector = new ResolutionSelector.Builder()
                    .setResolutionStrategy(new ResolutionStrategy(
                            TARGET_RESOLUTION, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build();

            imageAnalysis = new ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setResolutionSelector(resolutionSelector)
                    .build();
            imageAnalysis.setAnalyzer(analysisExecutor, this::analyze);

            lifecycleRegistry.setCurrentState(Lifecycle.State.RESUMED);
            try {
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, imageAnalysis);
            } catch (Exception e) {
                Log.e(TAG, "전면 카메라를 붙이지 못했습니다", e);
                stopSelf();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    /*--------------------------------------------------------------------------------*/
    /* 프레임 분석                                                                     */
    /*--------------------------------------------------------------------------------*/

    @ExperimentalGetImage
    private void analyze(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        FaceDetector localDetector = detector;
        if (mediaImage == null || mediaImage.getFormat() != ImageFormat.YUV_420_888 || localDetector == null) {
            imageProxy.close();
            return;
        }
        InputImage input = InputImage.fromMediaImage(
                mediaImage, imageProxy.getImageInfo().getRotationDegrees());
        final int imageWidth = imageProxy.getWidth();
        final long now = SystemClock.elapsedRealtime();

        localDetector.process(input)
                .addOnSuccessListener(ContextCompat.getMainExecutor(this), faces -> onFaces(faces, imageWidth, now))
                .addOnCompleteListener(ContextCompat.getMainExecutor(this), task -> imageProxy.close());
    }

    private void onFaces(@NonNull List<Face> faces, int imageWidth, long nowMs) {
        refreshDetectorConfigIfNeeded(nowMs);

        Face best = null;
        int bestArea = 0;
        for (Face f : faces) {
            Rect box = f.getBoundingBox();
            int area = box.width() * box.height();
            if (area > bestArea) {
                bestArea = area;
                best = f;
            }
        }

        if (best == null) {
            FaceMouseBus.publish(TrackingSnapshot.missing(nowMs));
            mouthClickDetector.onFrame(nowMs, MouthOpenCalculator.INVALID, false);
            return;
        }

        double yaw = best.getHeadEulerAngleY();
        double pitch = best.getHeadEulerAngleX();
        Rect box = best.getBoundingBox();
        double faceSize = imageWidth > 0 ? (double) box.width() / imageWidth : 0.0;
        double mouthOpenRatio = mouthRatio(best, box);

        FaceMouseBus.publish(new TrackingSnapshot(
                true, yaw, pitch, mouthOpenRatio, faceSize, nowMs));

        MouthClickDetector.Result result =
                mouthClickDetector.onFrame(nowMs, mouthOpenRatio, true);
        if (result == MouthClickDetector.Result.CLICK) {
            FaceMouseBus.publishMouthClick(mouthClickDetector.getLastOpenMs());
        }
    }

    /**
     * 입술 안쪽 간격을 얼굴 높이로 나눈 비율. 윤곽선이 없으면 INVALID.
     *
     * 얼굴을 좌우/상하로 돌려도 ML Kit 는 윤곽선을 계속 주지만, 점이 흔들리거나
     * 일부만 오는 프레임이 있다. 그래서 null·점 부족은 전부 INVALID 로 흘려보내고
     * 판정 쪽에서 "정보 없는 프레임" 으로 건너뛴다.
     */
    private static double mouthRatio(Face face, Rect box) {
        if (box == null || box.height() <= 0) {
            return MouthOpenCalculator.INVALID;
        }
        double[] upper = contourYs(face.getContour(FaceContour.UPPER_LIP_BOTTOM));
        double[] lower = contourYs(face.getContour(FaceContour.LOWER_LIP_TOP));
        return MouthOpenCalculator.ratio(upper, lower, box.height());
    }

    private static double[] contourYs(FaceContour contour) {
        if (contour == null) {
            return null;
        }
        List<PointF> points = contour.getPoints();
        if (points == null || points.isEmpty()) {
            return null;
        }
        double[] ys = new double[points.size()];
        for (int i = 0; i < points.size(); i++) {
            PointF p = points.get(i);
            ys[i] = (p == null) ? Double.NaN : p.y;
        }
        return ys;
    }

    private void refreshDetectorConfig() {
        MouthClickDetector local = mouthClickDetector;
        if (local == null) {
            return;
        }
        MouthClickDetector.Config cfg = local.getConfig().copy()
                .withOpenThreshold(Prefs.mouthOpenThreshold(this));
        local.setConfig(cfg);
        lastConfigRefreshMs = SystemClock.elapsedRealtime();
    }

    private void refreshDetectorConfigIfNeeded(long nowMs) {
        if (nowMs - lastConfigRefreshMs >= CONFIG_REFRESH_MS) {
            refreshDetectorConfig();
        }
    }
}
