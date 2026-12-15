<p align="center">
  <img src=".github/assets/app-icon.svg" width="88" height="88" alt="CBZTagger 앱 아이콘" />
</p>

<h1 align="center">CBZTagger</h1>

<p align="center">
  <a href="README.md">English</a> | <strong>한국어</strong>
</p>

**CBZTagger**는 안드로이드에서 오프라인으로 **CBZ 만화 메타데이터(`ComicInfo.xml`) 편집**과 **ZIP 압축 관리**를 수행하는 앱입니다.

> [!NOTE]
> **AI 활용 개발 안내**  
> 이 프로젝트는 생성형 AI와의 협업을 통해 개발·문서화되었습니다.  
> 중요한 `.cbz` 파일을 대량 편집·재압축·리네임하기 전에는 원본 백업을 권장합니다.

---

## 다운로드

[GitHub Releases](https://github.com/UltraCitra/CBZTagger/releases/latest)에서 최신 APK를 다운로드할 수 있습니다.

- **지원 OS**: Android 8.0 이상
- **저장 공간**: 편집할 단일 CBZ 파일 크기의 2배 이상 여유 공간 권장

---

## 주요 기능

### 1. 완전 오프라인 · 안전한 파일 처리
- `INTERNET` 권한 없이 기기 내부 저장소에서만 동작합니다.
- 폴더와 하위 폴더, 개별 `.cbz` 파일을 열 수 있으며 기존 `ComicInfo.xml`의 확장 태그도 손실 없이 보존합니다.

### 2. 메타데이터 편집 및 페이지 관리
- 시리즈, 권호, 제목, 출판사, 발행일, 장르, 읽기 방향, 줄거리, 메모, 작가 정보를 편집할 수 있습니다.
- 한국어·영문 파일명에서 메타데이터를 자동 추출하고, 시리즈·번호 기반 제목을 한 번에 채울 수 있습니다.
- 앞표지, 본문, 뒷표지, 양면 페이지 등 페이지 속성을 개별 또는 범위 지정으로 일괄 편집할 수 있습니다.
- 개별·일괄 북마크 관리를 지원합니다.

### 3. ZIP 압축 관리 및 일괄 작업
- 이미지 재압축 없이 태그만 빠르게 갱신하는 **기존 유지** 모드와 **0~9단계 압축** 모드를 지원합니다.
- 압축 비효율 이미지는 압축 시 더 작아질 때만 자동 압축하며, 설정에서 건너뛰기를 켤 수 있습니다.
- 라이브러리에서 **일괄 압축**, **일괄 태그 편집**, **일괄 파일명 파싱**, **일괄 리네임**, **일괄 삭제**를 수행할 수 있습니다.

### 4. 외부 이미지 폴더 불러오기
- 외부 이미지 폴더와 하위 폴더 구조를 유지한 채 단일 `.cbz` 파일로 묶어 가져옵니다.
- 기본으로 원본 파일명을 유지하며, 순번 일괄 정리 및 불러오기 후 원본 폴더 삭제 옵션을 켜고 끌 수 있습니다.
- `ComicInfo.xml`을 CBZ 최상층에 자동 배치하며, 하위 폴더에 여러 개가 있으면 가장 최근 수정된 파일만 최상층으로 올리고 나머지는 `.bak`으로 보존합니다.

### 5. E-Ink 모드 및 라이브러리 캐시
- 고대비 라이트·다크 테마와 화면 깜빡임을 줄인 전용 UI로 구성된 **E-Ink 모드**를 제공합니다.
- 스크롤 대신 페이지 넘김 방식으로 동작하며, 스와이프·페이지 바로 이동 및 볼륨키·페이지키·방향키 이동을 지원합니다.
- **라이브러리 캐시**로 앱 실행 시 목록 로딩을 빠르게 하며, 설정에서 사용 여부 전환과 용량 확인·삭제가 가능합니다.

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
