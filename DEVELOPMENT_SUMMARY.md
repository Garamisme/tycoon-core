# DonglelandCore — 모드 개발 종합 정리

> 세션 마무리 문서 (2026-07-12). 이 모드가 무엇이고, 어떻게 만들었고, 어떤 함정을
> 어떻게 넘었는지, 그리고 앞으로 어떻게 유지·배포하는지를 한 파일에 정리한다.
> 세부 근거는 `docs/HOOKS.md`(훅 대장)와 `README.md`(빌드/실행), 런처 쪽
> `DONGLELANDCORE_INTEGRATION.md`(통합)를 참조.

---

## 1. 무엇인가

- **DonglelandCore**: 모드로더 없이 **비난독화 Minecraft: Java Edition 26.1.x** 위에서 도는
  클라이언트 전용 모드. 주입은 **Java Agent(`-javaagent`) + ASM 바이트코드**. Mixin/Fabric 모드 아님.
- **기능**: 퀵메뉴(C) · 계산기 · 타이머(현실시간 HUD) · 줌(Z 홀드) · **셀프 카메라**(Left Alt, 절대각도 오빗 포토모드).
- **설계 3원칙**: ① Transformer는 삽입 1줄만(로직은 일반 Java) ② 기능 4개는 서로 독립
  ③ 미처리 시 바닐라 그대로(모든 Hook은 try-catch, 실패해도 순정 동작).
- **서버 영향 0**: 패킷 추가/변조 없음. 셀프 카메라도 회전 패킷 미발생 → 서버엔 순정 클라이언트로 보임.

## 2. 기술 스택 / 빌드

| 레이어 | 선택 |
|---|---|
| JDK | Java 25 (26.1 요구). Gradle foojay가 자동 provisioning (이 머신엔 JRE25+JDK24만 있어 JDK25는 자동 설치) |
| 빌드 | Gradle 9.5.1 (wrapper), shadow 9.5.1로 ASM을 `kr.dongleland.core.shadow.asm`로 relocate |
| 바이트코드 | ASM 9.10.1 |
| 게임 의존 | `client-26.1.jar`를 `compileOnly` (Mojang 매니페스트에서 sha1 검증 다운로드, 레포 커밋 금지). 게임 라이브러리 타입은 compileOnly로 추가: gson·brigadier·jspecify·fastutil·joml·authlib·datafixerupper |
| 테스트 | JUnit 5.14.4, CheckClassAdapter(asm-util)로 ASM 삽입 오프라인 검증 |

```
./gradlew build          # 빌드 → build/libs/dongleland-core.jar
./gradlew downloadMinecraft   # client jar 다운로드 (-PmcVersion=26.1.2 로 버전 변경)
./gradlew test           # ~50 단위테스트
./gradlew runDev         # 바닐라 + agent 로 오프라인 실행(개발 검증)
```

## 3. 훅 (H1~H10) — 요약

권위 문서는 `docs/HOOKS.md`. 명세(§5)의 클래스명은 1.21 추정이라 26.1 실물과 다르면 HOOKS.md가 우선.

| # | 대상 | 방식 | 용도 |
|---|---|---|---|
| H1 | KeyboardHandler.keyPress | HEAD 가로채기 | 키 감지(퀵메뉴/줌/포토/구도선) |
| H2 | Minecraft.tick | TAIL | 타이머 갱신·포토 관전자 해제·키바인딩 감시 |
| H3 | Gui.extractRenderState | TAIL | 타이머 HUD·구도선 (GuiGraphicsExtractor.fill) |
| H4 | Camera.calculateFov | 반환값 변조 | 줌 FOV 보간 |
| H5 | Camera.setRotation / getMaxZoom | 인자 재작성 | 포토 절대각도 + 오빗거리(벽충돌은 바닐라) |
| H6 | MouseHandler.turnPlayer | HEAD+self | 포토 중 마우스→카메라, 플레이어 회전/패킷 미발생 |
| H7 | MouseHandler.onScroll | HEAD | 줌 배율 / 포토 오빗거리 |
| H8 | player.KeyboardInput.tick | TAIL+self | 포토 중 WASD 카메라 기준 이동 |
| H9 | MouseHandler.onButton | HEAD | 휠클릭 스크린샷 |
| H10 | GameRenderer.render | TAIL | 프레임 끝 — 구도선 뺀 스크린샷 캡처 지점 |

**ASM 삽입 4종**: HEAD 가로채기(boolean 소비, 수동 F_SAME 프레임) / TAIL 관찰 / 반환값 변조 / 인자 재작성.
COMPUTE_MAXS만 사용(COMPUTE_FRAMES 금지 — 부트스트랩 클래스로딩 유발). 분기 추가하는 HEAD 가로채기만
`F_SAME` 프레임을 수동 삽입, 나머지는 분기 없어 프레임 무관. 전부 CheckClassAdapter로 오프라인 검증.

**R1(버전 내구성)**: 시그니처 불일치 시 트랜스포머가 `HOOK MISSING:` 로그 + 원본 바이트 반환
→ **그 기능만 비활성**, 게임·다른 훅은 무관.

## 4. 26.1 실물에서 배운 것 (명세 대비 차이)

- `keyPress`는 int 5개가 아니라 `(long, int action, KeyEvent)` — key/scancode는 KeyEvent 레코드.
- `Gui.render`/`GuiGraphics` **사라짐** → HUD는 `Gui.extractRenderState(GuiGraphicsExtractor,..)` 리테인드 파이프라인. `GuiGraphicsExtractor.fill/text`로 그림.
- FOV가 GameRenderer→**Camera**로 이동(`calculateFov`).
- `Camera.setup` 없음 → `alignWithEntity`가 `setRotation`+`getMaxZoom`+`move`로 3인칭 오프셋. 절대각도는 **인자 재작성**으로 주입.
- `turnPlayer`는 `accumulatedDX/DY` 필드에서 delta를 읽음(리플렉션 접근).
- `KeyboardInput`은 `net.minecraft.client.player` 패키지.
- 26.1 → 26.1.2 훅 시그니처 **전부 동일**(재확인 완료).

## 5. 런처 통합 (Fabric 위에서 미검출) — 핵심 성과

동글랜드 런처는 **Fabric 프로필**로 실행하고(다른 모드 Xaero/Iris 사용), 서버는 미허용 모드를 검사한다.
요구: 우리 모드는 바닐라처럼 숨기되 Fabric 로더는 유지.

**정답 (실서버 검증 완료)**:
1. 코어는 **`-javaagent`로만** 붙인다. **mods/ 아님 + fabric.mod.json 없음 → Fabric 모드 목록에 없음 → 서버 검사 통과.**
2. Knot(Fabric) 클래스로더가 시스템 클래스패스의 우리 클래스를 게임에 안 노출하는 문제는,
   agent의 `KnotExposure`가 `CoreTransformer.transform()`에서 Knot 로더 감지 시 1회
   **`FabricLauncherBase.getLauncher().addToClassPath(우리jar)`**(Fabric 공식 API) 호출로 해결.
   → Knot이 우리 클래스를 직접 로드 → `net.minecraft.*` 참조가 게임과 동일 사본. (모드 등록 아님 → 목록 미노출)
3. 바닐라(runDev)에선 `KnotExposure`가 no-op.

**버린 방법 (반복 금지)**:
- mods/ + fabric.mod.json → 동작하나 **모드 목록에 등록 → 서버에 걸림.**
- 그냥 -javaagent → `NoClassDefFoundError: kr/dongleland/core/Hooks ... hasn't been exposed to the game`.
- `-Dfabric.debug.disableClassPathIsolation=true` → `LinkageError(loader constraint)`: Hooks가 'app' 로더에 로드돼 게임(knot)과 net.minecraft 사본이 달라짐.

## 6. 배포

- **Java 정합성 완벽**: 26.1.2 버전 JSON이 요구하는 런타임 = Mojang `java-runtime-epsilon` **major 25**.
  우리 jar 클래스파일 = major **69(Java 25)**. 런처가 버전 JSON대로 Mojang Java 25를 인스턴스에 자동 설치·사용
  → 대상 PC에 Java 없어도 됨.
- **패키징**: 런처를 PyInstaller onefile로 빌드(`build.bat`). `dongleland-core.jar`를 `--add-data`로 번들.
  런처 `_core_mod_jar()`가 `_MEIPASS`(frozen) 또는 소스 폴더(dev)에서 jar를 찾아 **인스턴스 폴더에 안정 사본 복사**
  (onefile 임시폴더가 런처 종료 시 삭제돼도 게임이 계속 참조). 인스턴스 **루트**에 두므로 mods 스캔 대상 아님.
- **릴리스 절차**: `gradlew build` → `build/libs/dongleland-core.jar`를 런처 폴더로 복사 → `build.bat`
  → `dist/Dongleland_Launcher.exe`(코어 번들 포함) 하나만 배포.
- **검증됨**: exe를 뜯어 번들 jar 무결성(122 클래스, Premain-Class, Java25) 확인. frozen 경로 로직 시뮬 통과.
- **주의**: `build.bat`은 **ASCII만**(cmd cp949에서 한글이 파싱을 깨뜨림). 코어 jar에는 fabric.mod.json이 **없어야** 함.

## 7. 충돌 표면 — 없음 확인

- ASM relocate로 타 모드 ASM 무충돌. 네임스페이스 `kr.dongleland`만. 파일(`dongleland-core.log`,`mod_config.json`)은 인스턴스 루트.
- 소소한 유의점: 키바인딩을 `Options.keyMappings`에 리플렉션으로 등록(동작 확인됨, 극단적 타이밍 이론상 존재).
  `mod_config.json` 이름이 다소 일반적(원하면 `donglelandcore_config.json`으로 변경 가능).

## 8. 저장소 위치

- 코어 모드: `C:\Users\rlark\Documents\dev_Launcher\dongleland-core` (git, ~60 커밋)
- 런처 테스트베드: `C:\Users\rlark\Documents\dev_Launcher\launcher_testbed_3.0.1` (git)
- 문서: 코어 `docs/HOOKS.md`·`README.md`·본 파일 / 런처 `DONGLELANDCORE_INTEGRATION.md`

## 9. 다음에 할 만한 것 (미완/후속)

- 정식 런처(3.0.1 본체)에 테스트베드의 배선(launcher.py `_core_mod_jvm_args`/`_core_mod_jar`, KnotExposure 기반) 이식.
- 다른 PC/클린 계정에서 exe 최종 실기 검증.
- 30분 연속 플레이 스모크(메모리/프레임), 멀티 2클라 셀프 카메라 재확인.
- smoothFollow(시네마틱 랙)·해제 보간 등 포토 모드 refinement(명세엔 있으나 코어에선 후순위로 남김).
- GUI 폴리시(현재는 기능 우선, 레이아웃은 기능 검증용).
- 버전 업(26.2 등) 시: HOOKS.md 재확인 → jar 재빌드 → 런처 폴더 교체.
