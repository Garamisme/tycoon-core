# HOOKS.md — 훅 대상 시그니처 대장 (Minecraft 26.1)

> 이 문서가 이후 모든 ASM 작업과 버전 업데이트 검증의 **유일한 기준**이다.
> 명세서(SPEC §5)의 클래스명은 1.21 시절 추정이므로, 26.1 실물과 다르면 **본 문서가 우선**한다.
>
> - 조사 대상: `minecraft/client-26.1.jar` (sha1 `191771837687b766537a8c4607cb6fad79c533a1`)
> - 도구: JDK 25 `javap -s -p` / `-c`
> - 조사일: 2026-07-11
> - 비난독화 확인: 클래스/메서드명이 모장 공식명 그대로 노출됨

---

## 확정 훅 표 (8훅 / 6클래스)

| # | 클래스 (internal name) | 메서드 | 디스크립터 | 삽입 | 규약 | 상태 |
|---|---|---|---|---|---|---|
| H1 | `net/minecraft/client/KeyboardHandler` | `keyPress` | `(JILnet/minecraft/client/input/KeyEvent;)V` | HEAD | 가로채기(boolean) | ✅ 확정 |
| H2 | `net/minecraft/client/Minecraft` | `tick` | `()V` | TAIL | 관찰 | ✅ 확정 |
| H3 | `net/minecraft/client/gui/Gui` | `extractRenderState` | `(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V` | TAIL | 관찰(그리기) | ✅ 확정 (재타겟) |
| H4 | `net/minecraft/client/Camera` | `calculateFov` | `(F)F` | RETURN 수정 | 값 수정 | ✅ 확정 (이동) |
| H5 | `net/minecraft/client/Camera` | `setRotation` / `getMaxZoom` | `(FF)V` / `(F)F` | HEAD arg-rewrite | 인자 대체 | ✅ 확정 |
| H6 | `net/minecraft/client/MouseHandler` | `turnPlayer` | `(D)V` | HEAD + self | 가로채기(boolean) | ✅ 확정 |
| H7 | `net/minecraft/client/MouseHandler` | `onScroll` | `(JDD)V` | HEAD | 가로채기(boolean) | ✅ 확정 |
| H8 | `net/minecraft/client/player/KeyboardInput` | `tick` | `()V` | TAIL + self | 값 재매핑 | ✅ 확정 |
| H9 | `net/minecraft/client/MouseHandler` | `onButton` | `(JLnet/minecraft/client/input/MouseButtonInfo;I)V` | HEAD | 가로채기(boolean) | ✅ 확정 (명세 외, 휠클릭 촬영) |

가로채기형 훅(H1 H6 H7) 공통 규약: `Hooks.xxx(...)` 가 **true 반환 = 이벤트 소비 → 원본 메서드 즉시 RETURN**, false = 바닐라 계속. 관찰형(H2 H3)은 반환값 없이 호출만.

CoreTransformer 화이트리스트(6개 internal name): `KeyboardHandler`, `Minecraft`, `gui/Gui`, `Camera`, `MouseHandler`, `player/KeyboardInput`.

---

## SPEC(§5) 대비 26.1 실물 차이 — 반드시 인지

| 훅 | 명세(1.21 추정) | 26.1 실물 | 영향 |
|---|---|---|---|
| H1 | `keyPress(J,I,I,I,I)` — int 5개(window,key,scancode,action,mods) | `keyPress(long window, int action, **KeyEvent** event)` — key/scancode/modifiers는 `KeyEvent` 레코드가 보유 | Hooks 시그니처를 `onKeyPress(long, int action, KeyEvent)` 로. 키코드는 `event.key()`, 필터는 `action`(GLFW_PRESS=1) |
| H3 | `Gui.render` TAIL → `onHudRender(GuiGraphics …)`, `GuiGraphics.fill` | `Gui.render`/`GuiGraphics` **없음**. HUD는 `Gui.extractRenderState(GuiGraphicsExtractor, DeltaTracker)` → GuiRenderer 리테인드 파이프라인 | 타겟을 `extractRenderState` TAIL로, 그리기는 `GuiGraphicsExtractor.fill(x1,y1,x2,y2,argb)` 로. 기능 동일 |
| H4 | `GameRenderer` FOV 계산부 | FOV가 **`Camera`로 이동**: `Camera.calculateFov(float):float` | 타겟을 Camera로. RETURN 값을 `Hooks.modifyFov(float)` 로 후처리 |
| H5 | `Camera.setup` HEAD | `setup` 없음. `setupPerspective(FFFFF)`, `setRotation(FF)`, `alignWithEntity(F)` | Phase 6에서 절대각도 주입 지점 확정 필요 |
| H8 | `net.minecraft.client.KeyboardInput` | `net.minecraft.client.**player**.KeyboardInput` | 패키지 경로만 변경 |
| — | "targets=8 / 대상 8클래스" | 8훅이 **6클래스**에 분포 (Camera·MouseHandler가 각 2훅) | premain 로그/검증은 "6 classes, 8 hooks" 기준 |

---

## 보조 사실 (구현 시 참조)

- `net.minecraft.client.input.KeyEvent` = `record(int key, int scancode, int modifiers)` + `key()/scancode()/modifiers()/input()`. keyPress의 2번째 `int` 인자가 GLFW action (KeyEvent가 이미 key를 보유하므로 소거법上 action; 런타임 1회 로깅으로 확정할 것).
- `GuiGraphicsExtractor.fill(int x1,int y1,int x2,int y2,int argb)` 존재 — 구도선 4개(H3)·HUD 배경에 사용.
- `Gui.extractRenderState` 는 `GameRenderer` 렌더 경로에서 호출됨(디컴파일 offset 113 확인).
- `Camera` FOV 계열: `calculateFov(F)F`, `calculateHudFov(F)F`, `tickFov()`, `modifyFovBasedOnDeathOrFluid(FF)F`, `getFov()F`.

## H5/H6/H8 확정 상세 (디컴파일 근거)

- **H5**: `Camera.alignWithEntity`가 `setRotation(playerYaw, playerPitch)`로 각도를, `getMaxZoom(baseDist)`→`move()`로 벽충돌 보정 3인칭 오프셋을 적용한다. 포토 모드 중 **arg-rewrite**로 `setRotation` 인자를 절대각도(camYaw/camPitch), `getMaxZoom` 입력을 orbitDistance로 대체 → **벽충돌 보정은 바닐라 경로 그대로**. 분기 없음 → 프레임 안전.
- **H6**: `turnPlayer`는 `this.accumulatedDX`(→yaw), `this.accumulatedDY`(→pitch)로 회전을 계산한다. HEAD에서 `this`를 넘겨받아 이 필드를 리플렉션으로 읽어 camYaw/camPitch에 반영·0으로 리셋 후 소비 → 플레이어 회전/패킷 미발생. param `double`은 최종 회전에 미사용.
- **H8**: `KeyboardInput.tick` 끝에서 `ClientInput.moveVector`(Vec2, 정규화)를 쓴다. TAIL에서 `this`를 받아 moveVector를 (camYaw−playerYaw)만큼 회전(리플렉션). 수영/엘리트라/탈것 바이패스(R6).

## ASM 삽입 방식 (CoreTransformer)

- **HEAD 가로채기**: 모든 인자 → 훅(...)Z, `IFEQ`로 소비/통과 (F_SAME 프레임 수동). H1 H7 H9, self 포함형 H6.
- **TAIL 관찰**: 각 RETURN 직전 삽입(분기 없음). H2 H3, self 포함형 H8.
- **반환값 변조**: RETURN 직전 top-of-stack을 훅(T)T로 교체. H4.
- **인자 재작성**: HEAD에서 인자 슬롯을 훅(T)T 결과로 덮어쓰기(분기 없음). H5.

## 검증 규약 (R1)

CoreTransformer는 각 훅의 (메서드, 디스크립터) 매칭 여부를 확인 → 불일치 시 **원본 바이트 그대로 반환(기능만 비활성) + `HOOK MISSING:` 로그**. 게임 기동·다른 기능은 영향 없음. 26.1.x/26.2 업데이트 시 이 표부터 갱신한다.

---

## Fabric 런처 통합 (검증 완료)

동글랜드 런처는 Fabric 프로필로 게임을 띄운다. 코어 모드는 **`-javaagent` 로만** 붙이고
**mods/·fabric.mod.json 을 쓰지 않는다** (모드 목록 미노출 = 서버 미허용 모드 검사 통과).

Knot 클래스로더가 시스템 클래스패스의 우리 클래스를 게임에 노출하지 않는 문제는,
`agent/KnotExposure` 가 `CoreTransformer.transform()` 에서 Knot 로더를 감지하면 1회
`FabricLauncherBase.getLauncher().addToClassPath(우리jar)` 를 호출해 해결한다. 이러면 Knot 이
우리 클래스를 직접 로드해 `net.minecraft.*` 참조가 게임과 동일 사본이 된다(모드 등록 아님).

시도했다 버린 방법(반복 금지): mods/+fabric.mod.json(→검사에 걸림),
`-Dfabric.debug.disableClassPathIsolation=true`(→app 로더 위임으로 loader constraint LinkageError).
바닐라(runDev)에선 KnotExposure 가 no-op.

상세: 런처 저장소의 `DONGLELANDCORE_INTEGRATION.md`.
