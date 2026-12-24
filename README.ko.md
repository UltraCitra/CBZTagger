<p align="center">
  <img src=".github/assets/app-icon.svg" width="88" height="88" alt="CBZTagger 앱 아이콘" />
</p>

<h1 align="center">CBZTagger</h1>

<p align="center">
  <a href="README.md">English</a> | <strong>한국어</strong>
</p>

**CBZTagger**는 안드로이드에서 오프라인으로 **CBZ 만화 메타데이터(`ComicInfo.xml`) 편집**과 **ZIP 압축 관리**를 수행하는 앱입니다.

> [!NOTE]
> 중요한 `.cbz` 파일을 대량 편집·재압축·이름 변경 전에는 **원본 백업**을 권장합니다.

---

## 다운로드

[GitHub Releases](https://github.com/UltraCitra/CBZTagger/releases/latest)에서 최신 APK를 다운로드할 수 있습니다.

- **지원 OS**: Android 8.0 이상
- **저장 공간**: 편집할 단일 CBZ 파일 크기의 2배 이상 여유 공간 권장

---

## 스크린샷

| 라이브러리 | 라이브러리 (E-Ink) | 편집기 | 편집기 (E-Ink) |
| :---: | :---: | :---: | :---: |
| <img src=".github/assets/screenshot-library-light.jpg" width="190" alt="라이브러리" /> | <img src=".github/assets/screenshot-library-eink.jpg" width="190" alt="라이브러리 (E-Ink)" /> | <img src=".github/assets/screenshot-editor-light.jpg" width="190" alt="편집기" /> | <img src=".github/assets/screenshot-editor-eink.jpg" width="190" alt="편집기 (E-Ink)" /> |

<sub>스크린샷 샘플 만화: David Revoy의 <a href="https://www.peppercarrot.com/">Pepper&amp;Carrot</a> (CC BY 4.0).</sub>

---

## 주요 기능

### 1. 완전 오프라인 · 안전한 파일 처리
- **인터넷 권한 없이** 기기 내부 저장소에서만 동작합니다.
- 폴더와 하위 폴더, 개별 `.cbz` 파일을 바로 열어 편집할 수 있으며 기존에 저장된 태그 정보를 손실 없이 유지합니다.

### 2. 메타데이터 편집 및 페이지 관리
- 시리즈·권호·작가·줄거리 등 주요 메타데이터를 편집할 수 있습니다.
- 한국어·영문 파일명에서 **메타데이터를 자동 추출**하고, 시리즈·번호 기반 제목을 한 번에 채울 수 있습니다.
- 앞표지, 본문, 뒷표지, 양면 페이지 등 **페이지 속성**을 개별·범위 지정으로 편집하고, 일괄 편집이나 미리보기 길게 누르기로 **북마크**를 관리할 수 있습니다.
- 기존 이미지를 재압축하지 않고 `.cbz` 내부의 **페이지 순서 변경, 이미지 파일 추가·제거**, 챕터 접두사 정리를 수행할 수 있습니다.

### 3. 시리즈 관리
- 라이브러리의 책을 **시리즈별 및 미지정 그룹**으로 모아 보고, 기존 또는 신규 시리즈로 편입·이동·제외할 수 있습니다.
- **시리즈 공통 메타데이터 일괄 편집**, **권호 순서 지정**, **시리즈 일괄 파일명 정리**를 지원합니다.

### 4. ZIP 압축 관리 및 일괄 작업
- 기본 저장 시 **기존 이미지를 재압축하지 않고** 빠르게 갱신하며, 설정에서 저장 시 **매번 재압축** 또는 **추가한 이미지만 바로 압축**을 선택할 수 있습니다.
- 이미지 용량이 커지지 않도록 압축 방식을 자동 최적화합니다.
- 라이브러리에서 **일괄 압축**·**일괄 태그 편집**·**파일명 정보 일괄 추출**·**일괄 이름 변경**·**일괄 삭제**를 지원하며, 작업 도중 안전한 취소와 실패 요약을 제공합니다.

### 5. 외부 이미지 폴더 불러오기
- 외부 이미지 폴더와 하위 폴더 구조를 유지한 채 **단일 `.cbz` 파일**로 묶어 가져옵니다.
- 원본 파일명 유지, 순번 일괄 정리, 가져온 뒤 원본 폴더 삭제를 지원합니다.

### 6. E-Ink 모드 및 라이브러리 캐시
- 고대비 라이트·다크 테마와 화면·팝업 전반의 애니메이션을 제거한 전용 UI로 구성된 **E-Ink 모드**를 제공합니다.
- 스크롤 대신 **페이지 넘김 방식**으로 동작하며, 스와이프·페이지 바로 이동 및 볼륨키·페이지키·방향키 이동(팝업 내부 포함)을 지원합니다.
- **라이브러리 캐시**로 앱 실행 시 목록을 빠르게 불러오며, `.cbz` 파일이 다른 폴더로 이동해도 기존 캐시와 표지 썸네일을 자동으로 재사용합니다.

---

<details>
<summary><strong>직접 빌드하기 및 기술 스택</strong></summary>

### 요구 환경
- **JDK 17**, **Android SDK** (`compileSdk = 35`, `minSdk = 26`), **Gradle 8.11.1** (`./gradlew`)

### 빌드 명령어
```bash
./gradlew testDebugUnitTest   # 단위 테스트 실행
./gradlew assembleDebug       # Debug APK 빌드
./gradlew assembleRelease     # Release APK 빌드
```

> Release 서명 빌드를 하려면 프로젝트 루트에 `keystore.properties`를 작성하세요(`.gitignore`로 제외됨):
> ```properties
> storeFile=your-release-key.jks
> storePassword=YOUR_STORE_PASSWORD
> keyAlias=YOUR_KEY_ALIAS
> keyPassword=YOUR_KEY_PASSWORD
> ```

### 기술 스택
- Kotlin · Jetpack Compose (Material 3) · AndroidX (Lifecycle, ViewModel, Activity Compose, DocumentFile) · Kotlin Coroutines · JUnit 4

</details>

---

## 라이선스

이 프로젝트는 **MIT License** 하에 배포됩니다. 자세한 내용은 [LICENSE](./LICENSE)를 참고하세요.  
생성형 AI와의 협업을 통해 개발·문서화되었습니다.
