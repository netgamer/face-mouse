<div align="center">

<img src="docs/assets/face-mouse-v4-icon.png" width="112" alt="얼굴 마우스 아이콘">

# 얼굴 마우스 (Face Mouse)

**고개로 커서를 움직이고, 입을 벌렸다 다물어 클릭하는 안드로이드 앱**

[![CI](https://github.com/netgamer/face-mouse/actions/workflows/ci.yml/badge.svg)](https://github.com/netgamer/face-mouse/actions/workflows/ci.yml)
[![최신 릴리즈](https://img.shields.io/github/v/release/netgamer/face-mouse?color=12B886)](https://github.com/netgamer/face-mouse/releases/latest)
[![라이선스: MIT](https://img.shields.io/badge/license-MIT-12B886.svg)](LICENSE)
[![최소 버전](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](#요구-사항)
[![인터넷 권한 없음](https://img.shields.io/badge/permissions-zero%20internet-12B886.svg)](#개인정보-100-온디바이스)
[![웹사이트](https://img.shields.io/badge/website-netgamer.github.io%2Fface--mouse-191F28.svg)](https://netgamer.github.io/face-mouse/)

[**웹사이트**](https://netgamer.github.io/face-mouse/) · [**APK 다운로드**](https://github.com/netgamer/face-mouse/releases/latest) · [**English README**](README.md)

</div>

---

설거지처럼 두 손을 못 쓰는 상황에서, 안드로이드 폰을 거치대에 세워 두고 **고개 움직임으로 커서를 옮기고 입을 벌렸다 닫으면 클릭**하는 앱입니다. 커서와 조작 패널은 접근성 서비스로 **다른 앱 위에** 떠 있어서 브라우저·메신저·동영상 어디서든 그대로 쓸 수 있습니다.

모든 처리는 기기 안에서 끝납니다. ML Kit 얼굴 모델이 APK 안에 들어 있고, 앱은 **인터넷 권한을 아예 선언하지 않습니다**.

## 스크린샷

| 홈 | 테스트 | 설정 | 다른 앱 위 커서 |
|:---:|:---:|:---:|:---:|
| <img src="docs/assets/face-mouse-v4-home.png" width="200"> | <img src="docs/assets/face-mouse-v4-test.png" width="200"> | <img src="docs/assets/face-mouse-v4-settings.png" width="200"> | <img src="docs/assets/face-mouse-v4-overlay.png" width="200"> |
| 히어로 전원 토글·권한 벤토·입 벌림 수치 | 실시간 커서 패드와 각도·클릭 수 | 커서 속도·떨림 방지·입 벌림 민감도·반전 | 동영상 앱 위에 뜬 커서와 조작 패널 |

## 기능

| | |
|---|---|
| **고개 추적 커서** | 전면 카메라의 ML Kit 얼굴 윤곽선과 고개 각도(Euler)로 화면 좌표(0~1)를 만들고, 흰 원판 + 청록 이중 링 + 조준 눈금 커서로 그립니다. |
| **입 벌림 클릭** | 입을 100ms 이상 벌렸다가 다물면 커서 위치에 `dispatchGesture()` 로 터치 1회. 눈 깜빡임 판정은 없애서 얼굴만 움직여도 클릭되지 않습니다. |
| **모든 앱 위에서 동작** | `TYPE_ACCESSIBILITY_OVERLAY` + `canPerformGestures="true"` 접근성 서비스. 화면 내용은 읽지 않습니다(`canRetrieveWindowContent="false"`). |
| **앱을 벗어나도 추적** | `camera` 타입 포그라운드 서비스로 다른 앱을 쓰는 동안에도 추적 유지(Android 14+ 필수 조건 충족). |
| **떨림 없는 커서** | 중앙값 → One-Euro → 히스테리시스 데드존 3단 파이프라인. **고개를 가만히 두면 커서는 1픽셀도 움직이지 않고**, 의도적으로 돌리면 0.2초 안에 따라갑니다. |
| **앱 안 테스트 패드** | 접근성을 켜지 않아도 커서 패드와 각도·입 벌림 수치·기준값·클릭 수를 바로 확인할 수 있습니다. |
| **자동 영점** | 시작할 때 처음 8프레임을 평균 내어 영점으로 잡고, 패널의 **영점** 버튼으로 언제든 다시 잡을 수 있습니다. |
| **세부 조절** | 커서 속도, 떨림 방지(컷오프 0.08~3.0Hz), 입 벌림 민감도(0.05~0.14), 좌우 반전·상하 반전, 기본값 복원. |
| **네트워크 없음** | 모델 내장, `INTERNET`·`ACCESS_NETWORK_STATE` 권한 병합 제거, 카메라 영상은 기기 밖으로 나가지 않습니다. |

## 동작 원리

### 커서: `CursorPipeline`

```mermaid
flowchart LR
    A["전면 카메라<br/>CameraX 960×720"] --> B["ML Kit 얼굴 검출<br/>CONTOUR_MODE_ALL<br/>Euler Y / X"]
    B --> C["중앙값 프리필터<br/>5프레임"]
    C --> D["영점 보정<br/>자동 8프레임 / 수동"]
    D --> E["One-Euro 필터<br/>minCutoff 0.30Hz<br/>beta 7.0"]
    E --> F{"히스테리시스 데드존<br/>출발 1.2% · 정지 0.6%"}
    F -->|"고개 정지"| G["커서 완전 고정<br/>0px 이동"]
    F -->|"의도적 회전"| H["커서 0~1<br/>→ 화면 좌표"]
    H --> I["접근성 오버레이<br/>+ dispatchGesture()"]
```

| 단계 | 없애는 것 | 값 |
|---|---|---|
| **1. 중앙값 프리필터** | 검출 잡음으로 생기는 한 프레임짜리 스파이크 | 5프레임 창, 축별 |
| **2. One-Euro 필터** (Casiez et al., 2012) | 정지 시 떨림, 이동 시 지연 | `컷오프 = minCutoff + beta·\|속도\|`, `minCutoff 0.30Hz`, `beta 7.0`, 속도 컷오프 1Hz |
| **3. 히스테리시스 데드존** | 미세 흔들림·경계 채터링 | 화면의 1.2% 이상 움직여야 출발, 0.6% 안으로 들어오면 정지(비대칭) |

데드존이 히스테리시스라서, 고개를 가만히 두면 **커서는 실제로 0픽셀**입니다(±0.5° 잡음 + 2.5° 스파이크 300프레임 단위 테스트로 고정). 반대로 0.2초짜리 의도적 회전은 그대로 따라갑니다.

### 클릭: `MouthClickDetector`

`MouthOpenCalculator` 가 ML Kit 입술 윤곽선에서 `UPPER_LIP_BOTTOM`(윗입술 아래 경계)과 `LOWER_LIP_TOP`(아랫입술 위 경계)의 **가운데 3점 중앙값** Y 차이를 얼굴 바운딩 박스 높이로 나눠 `mouthOpenRatio` 를 만듭니다. 고개를 돌리면 크게 흔들리는 입꼬리 점은 쓰지 않고, 점 하나가 튀어도 중앙값이라 값이 흔들리지 않습니다.

판정은 히스테리시스와 쿨다운을 가진 작은 상태 머신입니다.

| 단계 | 조건 | 결과 |
|---|---|---|
| **대기(Armed)** | `ratio < 0.035` 가 3프레임 연속 | 감지 시작 (이 전에는 절대 클릭 없음) |
| **열림(Opened)** | `ratio ≥ 0.075` 가 **100ms 이상** + 2프레임 이상 유지 | 열림 인정 |
| **닫힘(Closed)** | 열린 상태에서 `ratio < 0.045` | **클릭 1회** + 700ms 쿨다운 |
| 너무 짧음 | 100ms 미만(1프레임 스파이크 포함) | 무시, 다시 다문 확인부터 |
| 너무 김 | 2000ms 초과(하품·딴짓) | 무시, 다시 다문 확인부터 |
| 윤곽선 없음 | `ratio` 없음 | 그 프레임 건너뜀, 1초 넘으면 판정 리셋 |
| 얼굴 놓침 | 검출 끊김 | 판정 리셋, 커서 멈춤 |

닫힘 임계값(0.045)을 열림 임계값(0.075)보다 낮게 둔 **히스테리시스** 덕분에 경계에서 값이 흔들려도 클릭이 두 번 나지 않습니다.

## 개인정보: 100% 온디바이스

* `face-detection` (모델 내장 번들판, `play-services` 판 아님)을 쓰므로 모델을 내려받지 않고 첫 실행부터 네트워크가 필요 없습니다.
* `AndroidManifest.xml` 에서 라이브러리가 병합하는 `INTERNET`·`ACCESS_NETWORK_STATE` 권한을 **명시적으로 제거**합니다.

  ```xml
  <uses-permission android:name="android.permission.INTERNET" tools:node="remove" />
  <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" tools:node="remove" />
  ```

  APK 에서 직접 확인할 수 있습니다: `aapt2 dump badging app-release.apk` 결과에 `android.permission.INTERNET` 이 없습니다.
* 접근성 서비스는 `canRetrieveWindowContent="false"` 입니다. 화면에 그리기와 터치는 할 수 있지만 화면 내용을 읽지는 않습니다.

| 권한 | 왜 필요한가 |
|---|---|
| `CAMERA` | 전면 카메라로 고개·입을 읽음 |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA` | 다른 앱을 쓰는 동안에도 추적 유지(Android 14+) |
| `POST_NOTIFICATIONS` | "추적 중" 상시 알림(Android 13+) |
| 접근성 서비스 | 다른 앱 위에 커서를 그리고 그 자리에 터치를 넣음 |

## 요구 사항

* Android 8.0(API 26) 이상, 전면 카메라.
* 화면은 세로 고정이며, 폰을 거치대에 세워 두는 사용을 전제로 합니다.
* 릴리즈 APK 는 약 39MB(얼굴 모델 포함).

## 설치

1. [Releases](https://github.com/netgamer/face-mouse/releases/latest) 에서 `face-mouse-v1.0.3.apk` 를 내려받습니다.
2. 안드로이드가 물으면 "이 출처 허용"을 선택하고 앱을 엽니다.
3. **홈** 탭에서 **카메라** 카드를 탭해 허용하고, **접근성** 카드를 탭해 "얼굴 마우스"를 켭니다.
4. 히어로 카드의 **전원 토글**을 누릅니다. 이때의 고개 자세가 화면 중앙(영점)이 됩니다.
5. 고개를 살짝 움직여 커서를 옮기고, 옮길 곳에서 **입을 벌렸다가 다문다** → 클릭.
   **테스트** 탭의 `입 벌림 / 기준값 / 클릭` 타일과 패드에서 바로 확인할 수 있습니다.

다른 앱 위 커서 옆 패널: **영점**(지금 자세를 중앙으로) · **정지/재개** · **종료**.

## 소스에서 빌드

```bash
git clone https://github.com/netgamer/face-mouse.git
cd face-mouse
./build-apk.sh              # 단위 테스트 → 디버그 APK
./build-apk.sh test         # JVM 단위 테스트만
./gradlew :assembleRelease  # 서명 없는 릴리즈 APK
```

**JDK 17** 과 **Android SDK 플랫폼 36** 이 필요합니다(`ANDROID_HOME` 또는 `local.properties` 의 `sdk.dir`). Gradle 8.13 은 wrapper 가 받고, AGP 8.13.2 와 의존성은 Gradle 이 내려받습니다.

릴리즈 서명 정보는 저장소에 넣지 않습니다. 직접 만든 키스토어로 서명하려면:

```bash
export FACE_MOUSE_KEYSTORE=/절대/경로/release.jks
export FACE_MOUSE_STORE_PASSWORD=…
export FACE_MOUSE_KEY_ALIAS=…
export FACE_MOUSE_KEY_PASSWORD=…
./gradlew :assembleRelease
```

같은 값을 Gradle 속성(`-PfaceMouse.keystore=…`)이나 `local.properties` 로 넘길 수도 있습니다. 지정하지 않으면 서명 없이 빌드되며 빌드 자체는 성공합니다.

## 파일 구조

이 저장소는 **루트 프로젝트가 곧 앱 모듈**인 단일 모듈 프로젝트입니다(`build.gradle.kts` 의 `sourceSets` 참고).

```
app/src/main/java/com/netgamer/facemouse/
  MainActivity.java                  홈·테스트·설정 3탭
  CameraTrackerService.java          CameraX + ML Kit 추적 + 입 벌림 판정(포그라운드 서비스)
  FaceMouseAccessibilityService.java 오버레이 커서·조작 패널·터치 실행
  CursorOverlayView.java             커서/파문 그리기
  TestPadView.java                   앱 안 테스트 패드
  FaceMouseState.java                영점·스무딩·커서·입 벌림 수치 공유
  FaceMouseBus.java                  프로세스 내부 이벤트 버스
  TrackingSnapshot.java              프레임 결과(각도·입 벌림 비율·얼굴 크기)
  Prefs.java                         설정 저장
  ui/PowerToggleView.java            히어로 전원 토글
  ui/MeterView.java                  입 벌림 게이지(기준값 눈금)
  ui/ToggleSwitchView.java           좌우/상하 반전 스위치
  core/                              순수 자바 — JVM 단위 테스트 대상
    CursorPipeline.java              중앙값 → 영점 → One-Euro → 히스테리시스 데드존
    MedianFilter.java                5프레임 중앙값 프리필터
    OneEuroFilter.java               속도 적응형 저역통과 필터
    HeadCursorMapper.java            각도 → 좌표, 영점 보정, 클램핑
    MouthOpenCalculator.java         윤곽선 → mouthOpenRatio
    MouthClickDetector.java          대기 → 열림 → 닫힘 상태 머신
    CursorSettings.java              설정 값 묶음
    SmoothingFilter.java             EMA 유틸 + 0~1 클램프
app/src/test/java/…                  99개 JVM 단위 테스트(로직 + Robolectric 화면 렌더)
docs/                                GitHub Pages 랜딩 페이지 (/face-mouse/)
```

## 테스트

**99개 JVM 테스트, 실패 0.** 푸시·PR 마다 CI 가 실행합니다.

* 필터: 중앙값 스파이크 제거, One-Euro 정지 고정성·빠른 이동 추종, dt 방어.
* 파이프라인: ±0.5° 잡음 + 2.5° 스파이크 300프레임에서 **커서 완전 고정**, 의도적 회전 0.2초 추종, 영점·클램핑·중복 프레임.
* 입 벌림 비율: 다문/벌림, 거리 무관, 입꼬리 무시, 점 하나 튐, 점 부족·얼굴 높이 0·뒤집힌 윤곽선.
* 클릭 판정: 다문 3프레임 준비, 150ms 벌림 → 닫힘 = 클릭 1회, 1프레임·66ms 튐 무시, 2.5초 하품 무시, 쿨다운, 히스테리시스, 기준값 한계, 윤곽선 끊김, 얼굴 놓침, 3연속 클릭.
* Robolectric 이 홈·테스트·설정 화면과 오버레이·런처 아이콘을 PNG 로 렌더해 `build/preview/` 에 남깁니다(기기 없이 레이아웃 회귀 확인).

```bash
./gradlew :testDebugUnitTest
```

## 알려진 한계

* Robolectric 렌더와 단위 테스트로 검증했고, 실제 얼굴에서 입 벌림 수치가 어디까지 올라가는지는 카메라 거리에 따라 다릅니다. 그래서 테스트 탭에 실시간 수치를 두고 기준값을 0.05~0.14 로 조절할 수 있게 했습니다.
* `PERFORMANCE_MODE_ACCURATE` 를 씁니다. ML Kit 은 `FAST` + `CONTOUR_MODE_ALL` + `LANDMARK_MODE_NONE` + `CLASSIFICATION_MODE_NONE` 조합에서 고개 각도를 주지 않으므로, `FAST` 로 바꾸려면 `LANDMARK_MODE_ALL` 도 함께 켜야 합니다.
* 윙크·두 번 깜빡임 같은 추가 제스처는 없습니다. 화면 회전은 세로 고정입니다.
* 앱 화면 문구는 현재 한국어입니다. 영어 문자열은 로드맵에 있습니다.

## 기여

실기기에서 테스트 탭의 입 벌림 수치와 함께 보내 주는 제보를 특히 환영합니다. [CONTRIBUTING.md](CONTRIBUTING.md) 와 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) 를 봐 주세요.

## 라이선스

[MIT](LICENSE) © 2026 netgamer
