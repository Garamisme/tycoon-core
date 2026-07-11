# SPEC — 동글랜드 클라이언트 코어 모드 v0.2 (가칭: DonglelandCore)

> 모드로더 없이, 비난독화된 Minecraft: Java Edition 26.1.x 위에서 직접 동작하는 클라이언트 전용 모드.
> 주입은 Java Agent 방식 (주입 주체 통합은 본 명세 범위 외).
> 작성일: 2026-07-11 / 상태: 설계 확정 (구현 전) / 이전판: v0.1

## v0.1 → v0.2 변경 요약

| 항목 | v0.1 | v0.2 |
|---|---|---|
| 대상 버전 | 26.x 권장 (D1 미확정) | **26.1.x 확정** |
| F4 정체성 | 홀드형 프리룩 + 줌 | **포토 모드** (토글형 독립 오빗 카메라 + 촬영 보조) |
| 카메라 모델 | 플레이어 회전 + 오프셋 | **절대 각도** — 플레이어 머리 움직임과 완전 분리 |
| 훅 | H1~H6 | **H1~H8** (스크롤 H7, 이동기준 H8 추가, H5 역할 변경) |
| 이벤트버스 | 미정 | **도입 안 함** — Hooks가 컨트롤러 직접 호출 (과설계 방지) |
| 프리캠(자유비행) | 언급 없음 | **보류** — 벽 너머 정찰 악용 소지, 서버 정책/플러그인 좌표 연동과 함께 별도 결정 |

---

## 0. 전제 사실 (자료조사 결론, v0.1 §0 요약)

- 모장 "공식 모딩" = **난독화 제거** (2025-10-30 발표, 26.1이 첫 완전 비난독화 정식판). 공식 모드 API/로더는 없음.
- 따라서 비난독화 client.jar를 컴파일 의존성으로 직접 사용. 매핑/리매핑 툴체인 불필요.
- 26.1은 **Java 25** 요구. 26.2+에서 OpenGL→Vulkan 전환 진행 중 → GL 직접 호출 금지, `GuiGraphics` 추상화만 사용.
- EULA 불변: 모장 파일 변조·재배포 금지 → jar 패치 방식 기각, agent 방식 채택 근거.

## 1. 제품 개요

| 항목 | 내용 |
|---|---|
| 형태 | 클라이언트 전용 Java Agent jar 1개 (`-javaagent`로 주입) |
| 진입점 | 인게임 `C` 키 → 퀵메뉴: 계산기 / 타이머 / 카메라(포토 모드) |
| 서버 영향 | 없음 — 패킷 추가/변조 없음. 포토 모드 중 회전 패킷 자체가 발생하지 않음 |
| 디자인 | 바닐라 위젯·폰트·사운드 런타임 참조. 커스텀 에셋 v0 목표 0개 |
| 시야 범위 | 바닐라 3인칭과 동일 (오빗 반경 내) → 정찰 악용 불가 |

## 2. 주입 방식 (v0.1 결정 유지)

**Java Agent + ASM 채택.** Transformer는 대상 클래스 8곳의 메서드에 `Hooks.xxx()` 정적 호출 1줄만 삽입하고, 로직은 전부 일반 Java 코드에 둔다. 기각안: classpath 셰도잉(패치 diff 지옥), jar 패치(EULA 위반), Mixin 단독(로더 전제 설계, 비표준).

## 3. 기술 스택

| 레이어 | 선택 | 비고 |
|---|---|---|
| JDK | Java 25 | 26.1 최소 요구와 일치 |
| 빌드 | Gradle. Mojang 버전 매니페스트에서 26.1 client.jar 다운로드 → `compileOnly` | **jar 레포 커밋 금지** |
| 바이트코드 | ASM 9.x (shade) | Transformer 전용 |
| UI | `Screen` + `GuiGraphics` + 바닐라 위젯 (`Button`, `EditBox`) | Vulkan 안전 계층 |
| 설정 | `mod_config.json` (§7) | 깨져도 기본값 폴백, 부팅 불가 상황 원천 차단 |
| 테스트 실행 | 바닐라 실행 커맨드 + `-javaagent:` 인자. 개발 중 오프라인 기동 | **런처 불필요** |

## 4. 아키텍처

```
kr.dongleland.core
 ├─ agent/
 │   ├─ AgentMain            premain(): 버전 검증 → transformer 등록
 │   └─ CoreTransformer      ASM. 대상 클래스만 필터, 삽입 로직 외 금지
 ├─ Hooks                    정적 진입점 전집합. 전 메서드 try-catch, 실패 시 no-op
 ├─ ModContext               전역 상태 (§6)
 ├─ Config                   json load/save, 변경 후 2초 디바운스 저장
 └─ features/                서로 독립. core에만 의존
     ├─ quickmenu/QuickMenuScreen
     ├─ timer/   TimerService · TimerScreen · TimerHud
     ├─ calc/    CalcEngine · CalcHistory · CalcScreen
     └─ camera/  PhotoModeController · CameraScreen
```

설계 원칙 3: ① Transformer는 멍청하게(삽입 1줄), ② 기능 3개는 서로 모른다(하나가 죽어도 나머지 생존), ③ 바닐라가 이기게 한다(미처리 시 바닐라 그대로, 모드가 죽어도 순정 동작). 이벤트버스는 도입하지 않는다 — 훅 8곳/소비자 3개 규모에서 간접층은 과설계. 애드온 생태계 단계에서 재평가.

## 5. 훅 맵 (ASM 삽입 대상, 총 8개)

> 26.1.x 마이너 업데이트 시 검증 체크리스트. 부팅 시 리플렉션으로 존재 검증, 불일치 시 해당 기능만 비활성 + 로그.

| # | 대상 (모장 공식명) | 삽입 | 용도 |
|---|---|---|---|
| H1 | `KeyboardHandler.keyPress` | HEAD | C키/포토토글/줌키/구도선키 감지 |
| H2 | `Minecraft.tick` | TAIL | 타이머 갱신, 포토 모드 상태머신 |
| H3 | `Gui.render` | TAIL | 타이머 HUD, 구도선 오버레이 |
| H4 | `GameRenderer` FOV 계산부 | RETURN 수정 | 줌 (FOV 보간) |
| H5 | `Camera.setup` | HEAD | **포토 모드 시 yaw/pitch 인자를 무시하고 절대 각도(camYaw/camPitch) + orbitDistance로 대체** |
| H6 | `MouseHandler.turnPlayer` | HEAD 가로채기 | 포토 모드 중 마우스 delta → camYaw/camPitch 직접 갱신, 원본 return (회전 패킷 미발생) |
| H7 | `MouseHandler.onScroll` | HEAD 조건부 | 포토 모드 중 오빗 거리 조절 (핫바 스크롤 차단) |
| H8 | `KeyboardInput.tick` (이동 벡터 계산부) | 수정 | 포토 모드 중 WASD를 **카메라 기준**으로 재매핑 |

- F1~F3: H1~H3만 사용 — 난이도 낮음, 선행
- F4: H4~H8 — 렌더/입력 파이프라인 개입, 후행

## 6. 상태 모델 — ModContext

| 상태 | 타입 | 비고 |
|---|---|---|
| `timerState` | IDLE / RUNNING / PAUSED / FINISHED | Screen과 독립, 백그라운드 생존 |
| `timerEndNanos` | long | **`System.nanoTime()` 기준** — 현실 시간 타이머. 게임 틱은 표시 갱신 트리거로만 사용 (틱 기준이면 서버렉에 시간이 밀림) |
| `photoMode` | boolean | 토글 |
| `camYaw / camPitch` | float | **절대 각도가 진실.** 플레이어 회전값을 읽지 않음. pitch ±89.9° 클램프. 진입 시 현재 시점을 1회 복사(화면 점프 방지) |
| `orbitDistance` | float | 1~15 블록, 스크롤 제어 |
| `anchorPos` | Vec3 | 오빗 중심 = 플레이어 눈 위치. `smoothFollow` on 시 ~100ms lerp 추종 (시네마틱 무빙샷) |
| `zoomActive / zoomFov` | boolean / float | 목표값. 실제 FOV는 프레임마다 lerp(200ms) |

**카메라 멘탈 모델**: "플레이어라는 삼각대에 얹힌 볼헤드 카메라." 위치만 플레이어에 앵커, 회전은 완전 독립. 플레이어가 고개를 어디로 돌리든 구도 불변.

## 7. 기능 명세

### F1. 퀵메뉴 (C 키)
- 열림 조건: `screen == null && 인게임`. 바닐라 `Button` 3개: `[계산기] [타이머] [카메라]`
- `1/2/3` 숫자키, `ESC`/`C` 재입력으로 닫기. 카메라 버튼 = 포토 모드 설정 패널 + 토글
- `C` 키의 26.1.x 바닐라 기본 바인딩 충돌 여부 구현 전 확인 (R4). 키 리바인딩 설정 필수

### F2. 타이머
- 카운트다운/스톱워치. `EditBox` 시:분:초 + 프리셋 `[1분][5분][10분]`
- Screen 닫아도 백그라운드 진행. HUD 오버레이(모서리 4택), 종료 시 바닐라 사운드(`block.note_block.bell`) + 점멸 3초
- 흐름: H2에서 `TimerService.update()` → FINISHED 전이 시 1회 알림 → H3에서 `TimerHud.render`

### F3. 계산기
- 사칙연산 + 괄호 + 백분율 + **K/M/B 접미사** (`1.5M*3` = 4,500,000, 토크나이저에서 정규화)
- 엔진: 토크나이저 → Shunting-yard → BigDecimal. **게임 의존 0 → JUnit 단위 테스트 대상 (모드 내 유일한 CI 테스트 지점)**
- 4×5 키패드 + 키보드 직접 입력, 결과 복사, 히스토리 5건

### F4. 포토 모드 (핵심 기능)

**목적**: 타이쿤 서버에서 "사진 찍기"를 재미 요소로 성립시키는 촬영 도구. 전투 보조가 아님.

**상태머신**
```
NORMAL ──(토글키/퀵메뉴)──▶ PHOTO ──(토글키/ESC)──▶ NORMAL
                              │
                              └─ 촬영키 → 스크린샷 (상태 유지, 연속 촬영)
```

**PHOTO 상태 조작계**

| 입력 | 동작 | 훅 |
|---|---|---|
| 마우스 | 카메라 절대 각도 직접 제어 (플레이어 몸/머리 고정, 패킷 미발생) | H5 H6 |
| 스크롤 | 오빗 거리 1~15 | H7 H5 |
| Z 홀드 | FOV 줌(기본 30) + **감도 FOV 비례 축소** (미보정 시 조작 불가) | H1 H4 |
| WASD | **카메라 기준** 이동 (구도 미세조정. 몸 기준이면 카메라 반대편에서 W가 화면상 뒤로 감 — 직관 붕괴) | H8 |
| 촬영키 | 바닐라 `Screenshot` 직접 호출 + 셔터 사운드(바닐라 UI음) | 훅 불필요 |
| G | 3분할 구도선 오버레이 토글 (`GuiGraphics.fill` 선 4개) | H3 |

**세부 규칙**
- 진입: 현재 시점 각도를 절대값으로 복사 → 점프 없는 진입. 1인칭이었으면 기억 후 3인칭 강제, 해제 시 복원
- 해제: 짧은 보간 복귀 허용 (전투 긴급성 없음, 연출 우선)
- HUD 자동 숨김: 진입 시 `options.hideGui` 저장/복원 (F1과 동일 경로, 렌더 훅 불필요). 기본 on
- 벽 충돌: `Camera.setup`의 바닐라 충돌 보정 경로를 그대로 타므로 목표 거리만 주입하면 벽 뚫림 없음 (오빗 방식의 구조적 장점)
- 스크린샷 저장은 바닐라 `screenshots/` 유지 — 추후 타이쿤 클라이언트 소셜 기능(사진첩/공유)이 이 폴더를 읽는 확장 경로 확보
- 관전자 모드에서는 비활성
- **프리캠(자유비행)은 보류**: 항공샷 자유도 ↔ 벽 너머 정찰 악용. 부지 내 허용 같은 제한은 서버 플러그인 좌표 연동 필요 → 서버 정책과 함께 별도 결정

## 8. 설정 스키마 (`mod_config.json`)

```json
{
  "version": 1,
  "keys":   { "quickmenu": "key.keyboard.c", "photoToggle": "key.keyboard.left.alt",
              "zoom": "key.keyboard.z", "gridlines": "key.keyboard.g" },
  "timer":  { "hudCorner": "TOP_RIGHT", "sound": true, "soundId": "block.note_block.bell" },
  "calc":   { "thousandsSeparator": true, "kmbNotation": true },
  "photo":  { "zoomFov": 30.0, "smoothFollow": true, "hideHud": true,
              "gridlinesDefault": false, "shutterSound": true }
}
```

`version`은 마이그레이션용. 알 수 없는 키 무시 + 기본값 폴백.

## 9. 리스크

| ID | 내용 | 대응 |
|---|---|---|
| R1 | 마이너 업데이트마다 훅 시그니처 변경 가능 | 부팅 시 H1~H8 리플렉션 검증 → 불일치 기능만 비활성 + 로그 |
| R2 | Vulkan 전환(26.2+) 렌더 변동 | GL 직접 호출 0건, `GuiGraphics`만 사용 |
| R3 | 크래시 리포트에 agent 스택 노출 | 훅 전체 try-catch + 자체 로그 분리 |
| R4 | `C`/`LEFT_ALT`/`Z`/`G` 바닐라 바인딩 충돌 | 구현 전 26.1 컨트롤 기본값 확인, 리바인딩 제공 |
| R5 | 타 서버 접속 시 독립 카메라 규정 위반 소지 | 동글랜드 서버 접속 시에만 포토 모드 활성 옵션 검토 |
| R6 | H8(이동 재매핑)이 수영/엘리트라 등 특수 이동과 간섭 | 특수 이동 상태에서는 H8 바이패스(바닐라 이동) |

## 10. 구현 순서

| 순서 | 작업 | 완료 판정 |
|---|---|---|
| 1 | `CalcEngine` + JUnit 20케이스 | 게임 없이 테스트 통과 (훅 인프라와 병렬 가능) |
| 2 | agent 골격 + H1 + 빈 Screen | C키 → 화면 열림/닫힘. 순정 대비 부팅 지연 < 1초 |
| 3 | 퀵메뉴 + 계산기 UI | 키패드·키보드 입력 계산 |
| 4 | 타이머 (H2 H3) | 백그라운드 진행, HUD, 종료음 |
| 5 | 줌 (H4 H7) | 보간·감도 보정 체감 확인 |
| 6 | 포토 모드 코어 (H5 H6) | 절대 각도 검증: **플레이어 고개를 돌려도 카메라 부동**, F3로 몸 방향 고정 확인, 멀티 타 클라이언트 시점 검증 |
| 7 | 카메라 기준 이동 (H8) + 촬영 보조 | 구도선/셔터/HUD숨김/smoothFollow 통합 |
