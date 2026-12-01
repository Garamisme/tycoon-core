# HANDOFF — DonglelandCore 구현 지시문 v1.0

> 대상: Claude Code (신규 레포, 처음부터 시작)
> 기준 문서: `SPEC_CLIENT_MOD_v0.2.md` (본 지시문과 충돌 시 명세서가 우선, 단 충돌 발견 시 작업 중단 후 보고)
> 목표: Minecraft: Java Edition **26.1.x** 위에서 모드로더 없이 동작하는 클라이언트 모드 (Java Agent 방식)

---

## 0. 절대 규칙 (위반 금지)

1. **Minecraft client.jar를 레포에 커밋하지 않는다.** 빌드 태스크가 Mojang 서버에서 다운로드한다. `.gitignore`에 반드시 포함.
2. **`CoreTransformer`(ASM)에는 기능 로직을 쓰지 않는다.** 대상 메서드에 `Hooks.xxx(...)` 정적 호출 1줄 삽입이 전부다. 로직이 필요하면 전부 `Hooks` 이하 일반 Java 코드에 작성한다.
3. **모든 `Hooks` 메서드는 body 전체를 try-catch로 감싼다.** 예외는 자체 로그에 기록하고 삼킨다. 모드 오류로 게임이 죽는 것을 금지한다.
4. **Phase 순서를 건너뛰지 않는다.** 각 Phase의 "검증" 항목을 통과하기 전에 다음 Phase 착수 금지. 검증 실패 시 원인을 재현 확인하고 고친 뒤 진행 (추측 수정 금지).
5. **과설계 금지.** 이벤트버스, DI 컨테이너, 플러그인 시스템, 추상 팩토리 등을 만들지 않는다. 명세에 없는 계층을 추가하고 싶으면 먼저 보고한다.
6. **바닐라가 이기게 한다.** 모든 훅은 "우리가 처리하지 않으면 바닐라 원래 동작"이 되는 구조여야 한다.
7. **커밋 단위 = 검증 통과한 작업 단위.** 커밋 메시지에 Phase 번호를 접두어로 붙인다 (예: `P2: agent skeleton + H1`).

---

## Phase 0 — 프로젝트 골격과 빌드 파이프라인

### 0-1. 환경 확인
```bash
java -version    # 25.x 확인. 아니면 Temurin 25 설치 후 진행
```

### 0-2. 레포 구조 생성
```
dongleland-core/
 ├─ build.gradle.kts
 ├─ settings.gradle.kts
 ├─ gradle/ (wrapper)
 ├─ .gitignore              # minecraft/, build/, .gradle/, run/
 ├─ docs/
 │   ├─ SPEC_CLIENT_MOD_v0.2.md   (사본)
 │   └─ HOOKS.md            # Phase 2에서 생성 — 훅 대상 시그니처 대장
 ├─ run/                    # 개발용 게임 실행 작업 디렉터리 (gitignore)
 └─ src/
     ├─ main/java/kr/dongleland/core/...
     └─ test/java/kr/dongleland/core/...
```

### 0-3. build.gradle.kts 요구사항
- 플러그인: `java`, `com.gradleup.shadow` (agent jar에 ASM shade)
- `java.toolchain.languageVersion = 25`
- 의존성:
  - `implementation("org.ow2.asm:asm:9.x")`, `asm-tree` (shade 대상)
  - `compileOnly(files(minecraftClientJar))` — 아래 0-4 태스크 산출물
  - `testImplementation` JUnit 5
- jar 매니페스트:
  ```
  Premain-Class: kr.dongleland.core.agent.AgentMain
  ```
- shadow 설정: ASM을 `kr.dongleland.core.shadow.asm`으로 relocate (게임 라이브러리와의 클래스 충돌 예방)

### 0-4. `downloadMinecraft` Gradle 태스크 작성
처음 하는 사람 기준으로 절차를 명시한다:
1. `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json` 다운로드
2. `versions[]`에서 id가 `26.1`(또는 지정된 26.1.x 패치 버전)인 항목의 `url` → 버전 json 다운로드
3. 버전 json의 `downloads.client.url` → `minecraft/client-26.1.jar`로 저장 (sha1 검증 필수)
4. 버전 json 자체도 `minecraft/version-26.1.json`으로 보관 — Phase 2의 실행 스크립트가 라이브러리 목록을 여기서 읽는다
- 태스크는 파일이 이미 있고 sha1이 맞으면 스킵 (증분)

### 0-5. 검증
- [ ] `./gradlew downloadMinecraft` 성공, sha1 일치 로그 출력
- [ ] `./gradlew build` 성공 (아직 소스는 빈 AgentMain 하나여도 됨)
- [ ] `jar tf build/libs/dongleland-core.jar`에 relocate된 ASM 경로 확인
- [ ] `git status`에 minecraft/ 미포함 확인

---

## Phase 1 — CalcEngine (게임 의존 0, 병렬 가능)

### 1-1. 구현
`kr.dongleland.core.features.calc.CalcEngine`
- 파이프라인: **Tokenizer → Shunting-yard(중위→후위) → BigDecimal 평가**
- 지원: `+ - * / % ( )`, 단항 마이너스, 소수
- **K/M/B 접미사**: Tokenizer 단계에서 숫자 리터럴로 정규화 (`1.5M` → `1500000`). 대소문자 무시
- 오류 모델: 파싱/평가 실패 시 예외 대신 `CalcResult { ok, value, errorMessage }` 반환 (UI가 그대로 표시)
- 나눗셈: `MathContext(16)`, 0 나누기는 오류 결과
- 외부 라이브러리 금지

### 1-2. 테스트 (JUnit, 최소 20케이스)
필수 포함: `1+2*3=7` / `(1+2)*3=9` / `10/4=2.5` / `-5+3=-2` / `2*-3=-6` / `1.5M*3=4500000` / `2K+500=2500` / `1B/1M=1000` / `10%3=1` / `((2))=2` / 빈 입력 오류 / `1++2` 오류 / `(1+2` 오류 / `1/0` 오류 / `abc` 오류 / 공백 혼입 `1 + 2` / 큰 수 `999B*999` / 소수 접미사 `0.5K=500` / 연속 연산 `1-2-3=-4` / 우선순위 `2+3*4-1=13`

### 1-3. 검증
- [ ] `./gradlew test` 전체 통과
- [ ] CalcEngine이 `net.minecraft.*`를 import하지 않음 (grep으로 확인)

---

## Phase 2 — Agent 골격 + H1 (최대 난관, 시간 배분 최다)

### 2-1. 훅 대상 시그니처 조사 (코드 작성 전 필수)
26.1은 비난독화이므로 jar에서 직접 확인한다:
```bash
unzip -l minecraft/client-26.1.jar | grep -i "KeyboardHandler\|MouseHandler\|GameRenderer\|Camera\|KeyboardInput\|client/Minecraft\|gui/Gui"
javap -cp minecraft/client-26.1.jar -p net.minecraft.client.KeyboardHandler
# H1~H8 대상 클래스 전부에 대해 반복
```
결과를 **`docs/HOOKS.md`에 표로 기록**: 훅ID / 클래스 FQCN / 메서드명 / 디스크립터 / 삽입 위치. 이 문서가 이후 모든 ASM 작업과 버전 업데이트 검증의 유일한 기준이다. 명세서의 클래스명은 1.21 시절 기준 추정이므로 **26.1 실물과 다르면 HOOKS.md가 우선**하고, 차이를 명세서에 주석으로 남긴다.

### 2-2. AgentMain
```java
public static void premain(String args, Instrumentation inst) {
    // 1) 로그 초기화 (run/dongleland-core.log 별도 파일, 게임 로그와 분리)
    // 2) Config.load()
    // 3) inst.addTransformer(new CoreTransformer())
    // 4) log "[DonglelandCore] agent loaded, targets=8"
}
```
premain에서 예외가 새어 나가면 JVM이 기동 실패한다 — **premain 전체 try-catch, 실패 시 로그만 남기고 return** (게임은 순정으로 뜬다).

### 2-3. CoreTransformer
- `transform()` 첫 줄에서 대상 클래스명(내부명, `/` 구분) 화이트리스트 비교 → 불일치 시 **즉시 null 반환** (전 클래스 통과 비용 최소화)
- ASM: `ClassReader` → `ClassWriter(COMPUTE_MAXS)` — HEAD에 정적 호출 삽입은 스택프레임 구조를 바꾸지 않으므로 MAXS로 충분. `COMPUTE_FRAMES`는 클래스 로딩을 유발해 부트스트랩 중 순환 문제를 일으킬 수 있으므로 **사용 금지** (필요해지면 보고)
- 삽입 패턴 (H1 예시): `keyPress` HEAD에
  ```
  INVOKESTATIC kr/dongleland/core/Hooks.onKeyPress(JIIII)Z
  IFEQ <원본 계속>
  RETURN            // Hooks가 true 반환 = 이벤트 소비, 바닐라 스킵
  ```
  즉 훅의 boolean 반환값으로 "소비/통과"를 표현한다. 이 패턴을 가로채기형 훅(H1 H6 H7 H8)의 공통 규약으로 삼는다. 관찰형 훅(H2 H3)은 반환값 없이 호출만.
- transform 내부 예외는 잡아서 로그 + **원본 바이트 그대로 반환** (규칙 6)

### 2-4. Hooks + 빈 Screen
- `Hooks.onKeyPress`: C키(설정값) && 인게임 && screen==null → `Minecraft.getInstance().setScreen(new QuickMenuScreen(...))`, true 반환
- `QuickMenuScreen`: 이 단계에서는 제목 텍스트 1줄만 렌더하는 빈 Screen. ESC/C로 닫힘
- 클래스로더 주의: `-javaagent` jar는 system classpath에 붙는다. 바닐라 클라이언트가 게임 클래스를 어느 로더로 올리는지 **첫 실행 로그에서 확인**하고 (`Minecraft.class.getClassLoader()` 로깅), Hooks가 게임 클래스를 참조 가능한지 검증한다. 불가 판명 시 작업 중단 후 보고 (해결책 논의 필요 — 섣불리 리플렉션 우회로 짜지 말 것)

### 2-5. 개발용 실행 스크립트 `run_dev` 작성
바닐라 클라이언트를 런처 없이 띄우는 스크립트. 절차:
1. `version-26.1.json`의 `libraries[]`를 순회해 각 artifact를 `minecraft/libraries/`로 다운로드 (os rules 필터 적용, sha1 검증, 증분)
2. assets: `assetIndex` json 다운로드 → objects를 `minecraft/assets/`로 (첫 회만, 증분 필수 — 수 GB 아님, 수백 MB)
3. classpath = 모든 라이브러리 + client jar / natives 경로 구성
4. 실행:
   ```
   java -javaagent:build/libs/dongleland-core.jar \
        -cp <classpath> <version json의 mainClass> \
        --version dev --gameDir run/ --assetsDir minecraft/assets \
        --assetIndex <id> --accessToken dummy --username Dev
   ```
   (정확한 게임 인자는 version json의 `arguments.game`을 따른다. 오프라인 더미 토큰은 싱글월드 테스트용)

### 2-6. 검증
- [ ] `run_dev`로 게임이 정상 기동하고 싱글 월드 진입 가능
- [ ] 자체 로그에 `agent loaded` + 대상 8클래스 각각의 `transformed <class>` 출력
- [ ] 인게임 C키 → 빈 Screen 열림, ESC로 닫힘, 채팅창 열린 상태에서는 미반응
- [ ] agent 제거하고 실행 시 순정과 동일 동작 (폴백 확인)
- [ ] 부팅 시간: agent 유/무 3회씩 측정, 증가분 < 1초

---

## Phase 3 — 퀵메뉴 + 계산기 UI

- QuickMenuScreen: 바닐라 `Button` 3개 가로 배열, `1/2/3` 단축키, 각 버튼이 하위 Screen으로 전환
- CalcScreen: `EditBox`(수식) + 4×5 `Button` 키패드 + 결과/히스토리 5건 표시. 키보드 직접 입력 지원 (`charTyped`/`keyPressed` 오버라이드), Enter=계산, 결과 클립보드 복사 버튼 (`Minecraft.keyboardHandler.setClipboard`)
- 이 Phase는 훅 추가 없음 — Screen 세계 안에서만 작업

**검증**: 마우스/키보드 양쪽으로 `1.5M*3` 입력 → `4,500,000` 표시(천단위 구분 설정 반영), 잘못된 수식은 빨간 오류 텍스트, 히스토리 클릭 시 수식 복원

---

## Phase 4 — 타이머 (H2, H3)

- H2: `Minecraft.tick` TAIL → `Hooks.onClientTick()` → `TimerService.update()`
- `TimerService`: 상태머신 IDLE/RUNNING/PAUSED/FINISHED, 시간 기준은 `System.nanoTime()` (명세 §6 — 틱 기준 금지)
- H3: `Gui.render` TAIL → `Hooks.onHudRender(GuiGraphics, ...)` → `TimerHud.render()` — 설정된 모서리에 잔여시간, FINISHED 후 3초 점멸
- TimerScreen: EditBox 시:분:초 + 프리셋 + 시작/일시정지/리셋
- 종료 알림: 사운드 1회 (`SoundManager` 경유) — FINISHED **전이 시점에만** 재생 (매 틱 재생 버그 주의)

**검증**: 10초 타이머 → Screen 닫고 대기 → HUD 카운트 감소 → 0에서 사운드 1회 + 점멸 → 스톱워치 모드 60초 실측 오차 < 100ms → 게임 일시정지(ESC) 중에도 현실 시간 기준으로 진행함을 확인

---

## Phase 5 — 줌 (H4, H7)

- H4: FOV 계산 메서드(HOOKS.md 기재분) RETURN 직전 → `Hooks.modifyFov(double)` — 목표 FOV로 매 프레임 lerp(200ms ease)
- 감도 보정: 줌 활성 중 H6(다음 Phase에서 작성하므로 이 시점엔 `MouseHandler` 감도 경로 확인만) — **줌 Phase에서는 우선 FOV만 완성하고, 감도 축소는 Phase 6에서 H6와 함께 구현**해도 된다 (중복 작업 방지)
- H7: `onScroll` HEAD — 이 Phase에서는 줌 배율 조절로 먼저 배선, Phase 6에서 포토 모드 분기 추가

**검증**: Z 홀드 → 부드러운 줌인/아웃 (스냅 없음), 스크롤로 배율 10~50 조절, 줌 중 핫바 슬롯이 바뀌지 않음

---

## Phase 6 — 포토 모드 코어 (H5, H6) ★핵심

- 토글: H1에서 photoToggle 키 → `PhotoModeController.toggle()`
- 진입 시퀀스: 현재 카메라 각도를 `camYaw/camPitch`에 복사 → 시점 3인칭 강제(원래 시점 기억) → `options.hideGui` 저장 후 설정 반영 → smoothFollow 초기화
- H6: `turnPlayer` HEAD 가로채기 — photoMode 중 마우스 delta를 `camYaw += dx*감도`, `camPitch` (±89.9 클램프)에 반영하고 true(소비) 반환. **플레이어 회전 코드에 도달하지 않음** = 회전 패킷 미발생
- H5: `Camera.setup` HEAD — photoMode 중 인자로 받은 각도를 무시하고 `camYaw/camPitch`, 오빗 중심 `anchorPos`(smoothFollow lerp), 거리 `orbitDistance` 적용. **바닐라의 벽 충돌 보정 경로는 그대로 태운다** (직접 재구현 금지)
- H7 확장: photoMode 중 스크롤 = orbitDistance 1~15
- 해제 시퀀스: 시점/hideGui 복원, 짧은 보간 복귀
- 관전자 모드 진입 시 자동 해제

**검증 (전부 필수)**:
- [ ] 포토 모드 중 **마우스를 움직여도 F3 디버그의 플레이어 yaw/pitch 불변**
- [ ] 진입 순간 화면 점프 없음 (각도 복사 확인)
- [ ] 플레이어가 (자동 걷기 등으로) 이동해도 카메라 각도 불변, 위치만 추종
- [ ] 벽에 카메라가 밀착해도 지형 뚫림 없음
- [ ] 멀티(로컬 2클라이언트): 상대 화면에서 내 캐릭터 머리가 고정되어 있고 회전 패킷 스팸 없음
- [ ] ESC 해제 시 원래 시점 복원

---

## Phase 7 — 카메라 기준 이동(H8) + 촬영 보조

- H8: 이동 입력 벡터 계산부(HOOKS.md 기재분)에서 photoMode 중 WASD 방향을 `camYaw` 기준으로 회전 변환. **수영/엘리트라/탈것 상태에서는 바이패스** (R6)
- 촬영키: 바닐라 `Screenshot` 유틸 직접 호출 + 셔터 사운드 → 상태 유지(연속 촬영)
- G: 3분할 구도선 — H3 경로에서 `GuiGraphics.fill` 선 4개 (1px, 반투명 흰색)
- CameraScreen: 퀵메뉴 카메라 버튼 → zoomFov/smoothFollow/hideHud/gridlines/키 안내 표시 + "포토 모드 시작" 버튼

**검증**: 카메라를 플레이어 정면 반대편에 두고 W → 화면 기준으로 멀어지는 방향 이동 확인 / 구도선 토글 / 스크린샷이 `run/screenshots/`에 저장되고 HUD·구도선이 사진에 포함되지 않음(hideGui 상태) / 사다리·물속에서 이동 정상

---

## Phase 8 — 마감

- [ ] Config 라운드트립 테스트: 저장 → 재기동 → 값 유지, 파일 훼손 시 기본값 폴백
- [ ] 훅 검증 리포트: 부팅 시 8개 훅 각각 OK/FAIL 로그, FAIL 시 해당 기능만 비활성 동작 확인 (HOOKS.md의 메서드명 하나를 일부러 틀려서 테스트)
- [ ] 30분 연속 플레이 스모크: 메모리 누수/프레임 저하 없음 (F3 프레임타임 육안 비교)
- [ ] README.md: 빌드/실행/훅 갱신 절차 요약
- [ ] `docs/HOOKS.md` 최종본 커밋 — 다음 버전(26.2) 대응 시 이 문서부터 갱신

---

## 트러블슈팅 사전 지식

| 증상 | 원인 후보 | 조치 |
|---|---|---|
| 게임 기동 자체 실패 (agent 추가 후) | premain 예외 누출 / transform이 깨진 바이트 반환 | premain try-catch 확인, transform 실패 시 원본 반환 확인, `-Djdk.attach...` 아님 — 로그 첫 줄부터 볼 것 |
| `VerifyError` | 삽입 바이트코드의 스택 불일치 | 삽입 시퀀스의 스택 수지 재계산. COMPUTE_FRAMES로 도망치지 말고 삽입 코드를 단순화 |
| `NoClassDefFoundError: kr/dongleland/...` (게임 코드에서) | 게임 클래스가 별도 클래스로더에 로드됨 | 2-4의 클래스로더 로깅 결과 확인 후 보고. 임의 우회 금지 |
| C키 훅이 두 번 발화 | keyPress가 press/release 양쪽 호출 | action 파라미터(GLFW_PRESS=1)로 필터 |
| 사운드가 매 틱 재생 | 상태 전이가 아닌 상태값으로 트리거 | FINISHED "전이 시점" 1회 조건 확인 |
| 포토 모드 중 카메라가 플레이어 회전을 따라옴 | H5가 인자를 무시하지 않고 가산하고 있음 | 절대 각도 대체(명세 §6) 재확인 — 오프셋 방식은 폐기된 설계다 |

## 작업 스타일 요구

- 각 Phase 완료 시: 변경 파일 목록 + 검증 결과 표로 보고
- 원인 불명 버그는 재현 절차를 먼저 확보하고 수정 (추측 패치 금지)
- 한 번에 여러 훅/기능을 건드리지 않는다 — 단순하게, 하나씩
