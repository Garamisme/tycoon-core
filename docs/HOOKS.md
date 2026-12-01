# HOOKS.md — 훅 대상 시그니처 대장 (Minecraft 26.1 · 26.2)

> 이 문서가 이후 모든 ASM 작업과 버전 업데이트 검증의 **유일한 기준**이다.
> 명세서(SPEC §5)의 클래스명은 1.21 시절 추정이므로, 실물과 다르면 **본 문서가 우선**한다.
>
> - 조사 대상: `minecraft/client-26.1.jar` (sha1 `191771837687b766537a8c4607cb6fad79c533a1`),
>   `minecraft/client-26.2.jar` (2026-08-11 추가 대조)
> - 도구: JDK 25 `javap -s -p` / `-c`
> - 조사일: 2026-07-11 (26.1) / 2026-08-11 (26.2)
> - 비난독화 확인: 클래스/메서드명이 모장 공식명 그대로 노출됨

## 26.3 대응 요약 (2026-11-06) — 코어 jar 한 벌로 **26.1·26.2·26.3**

| 무엇이 | 26.2 까지 | 26.3 | 대응 |
|---|---|---|---|
| H10 | `GameRenderer.render(DeltaTracker,Z)` | `render()` | `hasMethod` 로 시그니처 선택 |
| H20 | `ClientClockManager.getTotalTicks(Holder)J` | `ClientClockManager$ClientClockInstance.totalTicks()J` | 화이트리스트에 둘 다, 없는 쪽은 건너뜀 |
| H31 | `extractHover(...IIFII)` | `extractHover(...IIFIII)` | 시그니처 선택 |
| H33 | `<init>(AdvancementTab,Minecraft,AdvancementNode,DisplayInfo)` 슬롯4 | `<init>(Minecraft,AdvancementNode,DisplayInfo)` 슬롯3 | 시그니처·슬롯 선택 |
| 발전과제 글자 | `DisplayInfo.getTitle/getDescription` | record `title/description` | `McCompat` |
| 키 종류 | `Type.KEYSYM`·`SCANCODE` | `Type.KEYBOARD` | `McCompat.keyboardType()` |
| 책 배경 | `blit(RenderPipeline,...)` | `RenderPipeline` 이 `com.mojang.renderpearl` 로 이사 | 공통 `blit(Identifier,...)` |

⚠ `RenderPipeline` 이사는 **소스 호환이라 컴파일은 통과하고 실행 때만 깨진다.** `VersionDriftTest.everyGameReferenceLinks` 가 이런 경우를 잡는다.

26.4 스냅샷(snapshot-7 기준)은 미지원: `Hud.extractRenderState`(H3)·`AdvancementsScreen.extractRenderState`(H32) 인자가 줄었고 `SoundEvents.NOTE_BLOCK_BELL` 타입이 바뀌었다. 정식 출시 후 `-PmcVersions` 에 넣고 같은 절차로 대응한다.

## 26.2 대응 요약 — 코어 jar 는 **한 벌로 26.1·26.2 둘 다** 탄다

훅 23개를 26.2 실물 jar 로 전수 대조한 결과 **틀어진 것은 HUD 훅 2개(H3·H16)뿐**이다.

| 무엇이 | 26.1 | 26.2 | 대응 |
|---|---|---|---|
| HUD 그리기 | `gui/Gui.extractRenderState` · `extractEffects` | **`gui/Hud`** 로 분리 (시그니처 동일) | `CoreTransformer` 화이트리스트에 `Hud` 추가. 두 클래스 다 받아 두고, 그 버전에서 HUD 를 안 그리는 쪽은 `hasMethod` 로 걸러 손대지 않는다(안 그러면 부팅 리포트에 거짓 MISSING 이 뜬다) |
| 나머지 21훅 | — | 그대로 | 없음 |
| H25~H36 (2026-10-15 추가: 어둠·인챈트색·체력·토큰 갱신·발전과제) | — | 그대로 | 없음 — `VersionDriftTest` 로 두 jar 확인, `-PmcVersion=26.2 compileJava` 통과 |

훅 밖에서 **이사한 게임 API 4종**은 `kr.tycoon.client.McCompat` 한 곳에서만 리플렉션으로 흡수한다.
여기 말고 다른 곳에서는 게임 API 를 리플렉션으로 만지지 않는다.

| 26.1 | 26.2 |
|---|---|
| `Minecraft.screen` (필드) | `Gui.screen()` |
| `Minecraft.setScreen(Screen)` | `Gui.setScreen(Screen)` |
| `Options.hideGui` (필드) | `Gui.hud.isHidden()` / `toggle()` |
| `GameRenderer.getMainCamera()` | `GameRenderer.mainCamera()` |

`ChatFormatting.getColor()` 는 26.2 에서 사라졌다 — 양 버전에 다 있는
`TextColor.fromLegacyFormat(fmt).getValue()` 로 바꿨으므로 shim 대상이 아니다.

### 다음 버전(26.3 …) 대응 절차

1. `build.gradle.kts` 의 `supportedVersions` 에 버전을 추가한다 → `./gradlew downloadMinecraft` 가 실물 jar 를 받는다.
2. `./gradlew test` — `VersionDriftTest` 가 모든 훅 × 모든 버전을 훑어 **시그니처가 바뀐 훅을 이름으로** 알려준다.
3. `./gradlew -PmcVersion=26.3 compileJava` — 훅 밖에서 이사한 게임 API 를 **컴파일러가** 전부 뱉는다.
   이 둘이 초록이면 jar 하나로 그 버전까지 커버된다. 이사한 API 는 `McCompat` 에만 추가한다.
4. 이 문서 갱신 → 코드. 순서는 항상 이쪽이다.

---

## 확정 훅 표 (8훅 / 6클래스)

| # | 클래스 (internal name) | 메서드 | 디스크립터 | 삽입 | 규약 | 상태 |
|---|---|---|---|---|---|---|
| H1 | `net/minecraft/client/KeyboardHandler` | `keyPress` | `(JILnet/minecraft/client/input/KeyEvent;)V` | HEAD | 가로채기(boolean) | ✅ 확정 |
| H2 | `net/minecraft/client/Minecraft` | `tick` | `()V` | TAIL | 관찰 | ✅ 확정 |
| H3 | `net/minecraft/client/gui/Gui` (26.2: `gui/Hud`) | `extractRenderState` | `(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V` | TAIL | 관찰(그리기) | ✅ 확정 (재타겟) |
| H4 | `net/minecraft/client/Camera` | `calculateFov` | `(F)F` | RETURN 수정 | 값 수정 | ✅ 확정 (이동) |
| H5 | `net/minecraft/client/Camera` | `setRotation` / `getMaxZoom` | `(FF)V` / `(F)F` | HEAD arg-rewrite | 인자 대체 | ✅ 확정 |
| H6 | `net/minecraft/client/MouseHandler` | `turnPlayer` | `(D)V` | HEAD + self | 가로채기(boolean) | ✅ 확정 |
| H7 | `net/minecraft/client/MouseHandler` | `onScroll` | `(JDD)V` | HEAD | 가로채기(boolean) | ✅ 확정 |
| H8 | `net/minecraft/client/player/KeyboardInput` | `tick` | `()V` | TAIL + self | 값 재매핑 | ✅ 확정 |
| H9 | `net/minecraft/client/MouseHandler` | `onButton` | `(JLnet/minecraft/client/input/MouseButtonInfo;I)V` | HEAD | 가로채기(boolean) | ✅ 확정 (명세 외, 휠클릭 촬영) |
| H10 | `net/minecraft/client/renderer/GameRenderer` | `render` | `(Lnet/minecraft/client/DeltaTracker;Z)V` | TAIL | 관찰(프레임 끝) | ✅ 확정 (스크린샷 캡처) |
| H11 | `net/minecraft/client/gui/components/ChatComponent` | `addMessage` (private) | `(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V` | TAIL | 관찰(Component+GuiMessageSource 전달) | ✅ 확정 (귓속말 채팅화) |
| H12 | `net/minecraft/client/renderer/LightmapRenderStateExtractor` | `extract` | `(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V` | TAIL | 관찰(상태 수정) | ✅ 확정 (밝기 조절) |
| H13 | `net/minecraft/client/sounds/SoundEngine` | `calculateVolume` (private) | `(Lnet/minecraft/client/resources/sounds/SoundInstance;)F` | RETURN 수정 (+SoundInstance) | 값 수정 | ✅ 확정 (낚시 소리 조절) |
| H15 | `net/minecraft/client/sounds/SoundEngine` | `play` | `(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;` | ARG 재작성 | 인자 변조 | ✅ 확정 |
| H16 | `net/minecraft/client/gui/Gui` (26.2: `gui/Hud`) | `extractEffects` (private) | `(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V` | HEAD | 가로채기(boolean) | ✅ 확정 (바닐라 물약 표시 억제) |
| H17 | `net/minecraft/client/gui/components/ChatComponent` | `getWidth` / `getHeight` / `getScale` (전부 private) | `()I` / `()I` / `()D` | RETURN 수정 | 값 수정 | ✅ 확정 (채팅창 크기) |
| H18 | `net/minecraft/client/gui/components/ChatComponent` | `addMessage` (private) | H11과 동일 | HEAD ARG 재작성 (슬롯1) | 인자 변조 | ✅ 확정 (타임스탬프) |
| H19 | `net/minecraft/client/renderer/GameRenderer` | `extract` | `(Lnet/minecraft/client/DeltaTracker;Z)V` | HEAD + TAIL | 구간 표시(소비 안 함) | ✅ 확정 (사용자 지정 시간) |
| H20 | `net/minecraft/client/ClientClockManager` | `getTotalTicks` | `(Lnet/minecraft/core/Holder;)J` | RETURN 수정 | 값 수정 | ✅ 확정 (시간 구간 중에만) |
| H23 | `net/minecraft/client/renderer/LevelRenderer` | `submitEntities` (private) | `(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V` | TAIL | 관찰(PoseStack+수집기 전달) | ✅ 확정 (아이템 광선) |
| H25 | `net/minecraft/client/renderer/fog/environment/MobEffectFogEnvironment` | `isApplicable` | `(Lnet/minecraft/world/level/material/FogType;Lnet/minecraft/world/entity/Entity;)Z` | RETURN 수정 (+self) | 값 수정 | ✅ 확정 (어둠 효과 제거: Darkness 안개만 false. 맥동은 H12 에서 `darknessEffectScale=0`) |
| H26 | `net/minecraft/world/item/enchantment/Enchantment` | `getFullname` (static) | `(Lnet/minecraft/core/Holder;I)Lnet/minecraft/network/chat/Component;` | RETURN 수정 (+Holder, int) | 값 수정 | ✅ 확정 (인챈트 만렙 색상) |
| H27 | `net/minecraft/client/renderer/entity/EntityRenderer` | `extractRenderState` | `(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V` | TAIL | 관찰(상태 수정: 빈 `scoreText` 줄에 체력) | ✅ 확정 (남은 체력 표시. 서브클래스는 scoreText 를 다시 쓰지 않음) |
| H30 | `net/minecraft/client/gui/screens/advancements/AdvancementWidget` | `setProgress` | `(Lnet/minecraft/advancements/AdvancementProgress;)V` | HEAD + self | 관찰(소비 안 함) | ✅ 확정 (발전과제 자세히: private 진행도 받아 두기) |
| H31 | `net/minecraft/client/gui/screens/advancements/AdvancementWidget` | `extractHover` | `(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIFII)V` | TAIL + self | 관찰 | ✅ 확정 (이번 프레임 호버 위젯 표시) |
| H32 | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen` | `extractRenderState` | `(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V` | TAIL | 관찰(툴팁 예약) | ✅ 확정 (호버 위젯에 "조건 n/m · 클릭해서 자세히" 한 줄) |
| H33 | `net/minecraft/client/gui/screens/advancements/AdvancementWidget` | `<init>` | `(Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;Lnet/minecraft/client/Minecraft;Lnet/minecraft/advancements/AdvancementNode;Lnet/minecraft/advancements/DisplayInfo;)V` | TAIL (+self, DisplayInfo) | 관찰 | ✅ 확정 (제목·설명 받아 두기) |
| H34 | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen` | `mouseClicked` | `(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z` | RETURN (+event) | 관찰(값 그대로) | ✅ 확정 (누른 자리 기억) |
| H35 | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen` | `mouseReleased` | `(Lnet/minecraft/client/input/MouseButtonEvent;)Z` | RETURN (+event) | 값 수정 | ✅ 확정 (제자리 클릭이면 자세히 보기 화면 열고 true) |
| H36 | `net/minecraft/client/gui/screens/advancements/AdvancementsScreen` | `<init>` | `(Lnet/minecraft/client/multiplayer/ClientAdvancements;Lnet/minecraft/client/gui/screens/Screen;)V` | TAIL (+self, 연 화면) | 관찰 | ✅ 확정 (자세히 보기에서 돌아갈 때 **새** 화면을 같은 부모로 연다. 같은 객체 재사용 금지 — 26.x `Screen.init(w,h)` 는 두 번째부터 `init()` 을 건너뛰어 `removed()` 가 뗀 발전과제 리스너가 다시 안 붙고, 탭이 안 눌린다) |
| H37 | `net/minecraft/client/model/HumanoidModel` | `setupAnim` | `(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V` | TAIL (+self) | 값 수정(뼈대 회전) | ✅ 확정 (이모트: `AvatarRenderState` 일 때만 이모트 중인 플레이어 뼈대를 덮어씀. `PlayerModel.setupAnim` 은 보이기 설정 후 마지막에 super 를 부르고 갑옷도 `HumanoidModel` 이라 한 곳으로 몸·갑옷이 같이 따라감 — 26.1 javap. 26.1~26.3 시그니처 동일) |
| H28 | `net/minecraft/client/multiplayer/AccountProfileKeyPairManager` | `fetchProfileKeyPair` (private) | `(Lcom/mojang/authlib/minecraft/UserApiService;)Lnet/minecraft/world/entity/player/ProfileKeyPair;` | HEAD ARG 재작성 | 인자 대체 | ✅ 확정 (장시간 실행 시 갱신된 토큰으로 키 재발급) |
| H29 | `net/minecraft/client/User` | `getAccessToken` | `()Ljava/lang/String;` | RETURN 수정 | 값 수정 | ✅ 확정 (서버 접속 인증에 갱신된 토큰) |

가로채기형 훅(H1 H6 H7 H9 H16) 공통 규약: `Hooks.xxx(...)` 가 **true 반환 = 이벤트 소비 → 원본 메서드 즉시 RETURN**, false = 바닐라 계속. 관찰형(H2 H3 H10 H11)은 반환값 없이 호출만.

H16 근거: 물약 효과 HUD를 우리 위젯으로 옮기면 바닐라 우상단 아이콘과 **같은 정보가 두 군데** 나온다. `Gui.extractEffects` 는 그 아이콘 묶음만 그리는 전용 메서드(반환 void, 다른 HUD 요소와 분리)라 HEAD에서 소비하면 나머지 HUD는 그대로다. **우리 물약 HUD가 켜져 있을 때만** true — 모듈을 끄면 바닐라 표시가 즉시 돌아온다. `GuiInjectionTest` 가 실물 jar 주입 + 바이트코드 검증기 통과를 확인한다(private 메서드라 버전업 때 조용히 사라질 수 있어서).

H9 는 휠클릭 촬영 외에 **좌·우클릭 누름을 CPS 카운터에 기록**한다(키입력 HUD). 인게임(화면 미열림)에서만 세고, 이벤트는 소비하지 않는다.

H11 근거: 화면에 찍히는 모든 채팅 라인(플레이어/시스템/클라)은 private `addMessage` 단일 깔때기를 지난다(public `add*Message`가 전부 위임). 반환 지점 1곳, 슬롯1(Component)·슬롯3(GuiMessageSource) 불변 확인 → H3와 동일한 TAIL 방식에 `ALOAD 1, ALOAD 3` 로 두 인자 전달. `Hooks.onChatMessage` 는 **`GuiMessageSource.SYSTEM_SERVER` 인 라인만** 파싱한다 — 플레이어가 공개 채팅으로 귓속말/이름 라인을 위조하는 것을 차단(보안). 바닐라 채팅은 그대로 두고 관찰만 한다. 상세 SPEC_WHISPER_v0.1.

CoreTransformer 화이트리스트: `KeyboardHandler`, `Minecraft`, `gui/Gui`(H3·H16), `Camera`, `MouseHandler`, `player/KeyboardInput`, `renderer/GameRenderer`, `gui/components/ChatComponent`(H11·H17·H18), `renderer/LightmapRenderStateExtractor`(H12), `sounds/SoundEngine`(H13·H15), `renderer/SkyRenderer`(H19), `ClientClockManager`(H20).

## H17·H18 — 사용자 지정 채팅창 (표시 계층 전용)

**전송 경로는 건드리지 않는다**(규칙 9). 메시지 생성·서명·전송에 일절 개입하지 않고,
이미 화면에 들어온 줄의 크기와 앞머리만 바꾼다.

**H17**: 채팅 크기 계산은 private `getWidth()I` · `getHeight()I` · `getScale()D` 세 곳으로 모인다
(클래스 내 호출 지점 8곳이 전부 이 셋을 지난다 — 디컴파일 확인). 각각 바닐라 계산값에
**배율을 곱하는** RETURN 수정이라 모듈을 끄면 곱이 사라져 **바닐라와 픽셀 단위로 동일**하다.
절대 픽셀을 저장하지 않으므로 해상도·GUI 스케일이 바뀌어도 바닐라 규칙을 그대로 따라간다.
열림/닫힘 높이는 훅 안에서 `screen instanceof ChatScreen` 으로 갈라 쓴다(바닐라 `isChatFocused` 와 같은 판정).

**H18**: `addMessage` 의 슬롯1(Component)을 `Hooks.decorateChatLine` 결과로 덮어써 시각을 앞에 붙인다.
H11(같은 메서드 TAIL 관찰)은 **H18 이 덮어쓴 뒤의 값**을 보므로, 귓속말 파서는
`ChatController.undecorate` 로 앞머리를 뗀 원문을 받는다. 붙이는 쪽과 떼는 쪽이 어긋나면
귓속말 인식이 조용히 멈추므로 `ChatStampTest` 가 왕복을 잠가둔다.

**이번 범위에서 뺀 것** (깨끗한 삽입 지점이 없어서):
- *채팅창 위치 이동* — 위치는 렌더 호출부에서 정해지고 별도 계산 메서드가 없다.
- *페이드아웃 시간* — private `forEachLine` 안 알파 계산 람다에 묻혀 있다.
- *히스토리 보관 줄 수* — `MAX_CHAT_HISTORY` 가 `private static final int` 라 상수 인라인된다.
- *배경·글자 불투명도* — 바닐라에 이미 있는 설정(설정 &gt; 채팅)이라 중복해 만들지 않았다.

`ChatInjectionTest` 가 실물 jar 주입 + 바이트코드 검증기 통과를 확인한다(대상이 전부 private).

## H23 — 떨어진 아이템 광선 (바닐라 신호기 빔 재사용)

명세가 보류했던 "비콘 빔 스타일"을 <b>바닐라 에셋을 그대로 재사용</b>하는 방식으로 채택했다.
직접 지오메트리를 짜는 것과 다르다 — 셰이더팩은 이걸 그냥 신호기 빔으로 취급한다.

`BeaconRenderer` 의 **public static** 진입점을 그대로 부른다(디컴파일로 인자 의미 확정):

```
submitBeaconBeam(PoseStack, SubmitNodeCollector, Identifier texture,
                 float textureScale, float animationTime,
                 int yOffset, int height, int color,
                 float solidRadius, float glowRadius)
```
바닐라 신호기는 `solid = 0.2 × beamRadiusScale`, `glow = 0.25 × beamRadiusScale` 로 부른다.
우리는 굵기 설정값을 그대로 반지름에 넣어 훨씬 얇게 쓴다(기본 0.12).

**H23**: `LevelRenderer.submitEntities(PoseStack, LevelRenderState, SubmitNodeCollector)` TAIL —
엔티티 제출 직후(= 월드 렌더 말미, GUI 이전)라 명세가 요구한 그 지점이다. PoseStack(슬롯1)과
SubmitNodeCollector(슬롯3)를 받아 같은 수집기로 우리 빔을 제출한다. PoseStack 은 카메라 원점
기준이므로 아이템 위치에서 카메라 위치를 빼서 옮긴다(빔 그리기가 내부에서 블록 중앙으로
0.5 옮기므로 그만큼 미리 뺀다).

**빔 정점은 직접 찍는다** (2026-08-01, 3번 시도 끝에). 바닐라 헬퍼
`BeaconRenderer.submitBeaconBeam` 으로는 <b>두께와 알파 페이드를 동시에 낼 수 없다</b>:

| 부분 | 렌더 타입 | 우리가 넘긴 알파 |
|---|---|---|
| 안쪽 심지 | `beaconBeam(texture, false)` → `BEACON_BEAM_OPAQUE` | **무시됨** |
| 바깥 글로우 | `beaconBeam(texture, true)` → `BEACON_BEAM_TRANSLUCENT` | 그대로 적용 |

`BEACON_BEAM_OPAQUE` 파이프라인에는 `ColorTargetState`(=`BlendFunction`) 자체가 없다 —
심지는 **구조적으로** 알파를 못 쓴다. 반면 `BEACON_BEAM_TRANSLUCENT` 는 `BlendFunction.TRANSLUCENT`.

눈에 보이는 두께는 심지가 낸다. 그런데 심지는 알파를 못 쓴다 → **헬퍼로는 답이 없다.**
(심지를 지우려고 반지름에 0 을 넣는 것도 안 된다: 바닐라가 심지의 V 좌표를
`height × textureScale × (0.5f / solidRadius)` 로 계산해서 Infinity 가 정점에 실린다.)

그래서 **`submitCustomGeometry(PoseStack, RenderType, (Pose, VertexConsumer) -> …)`** 로 정점을
직접 찍는다. LootBeams 류 모드가 쓰는 방식과 같다.

- 렌더 타입과 텍스처는 **바닐라 것 그대로**(`RenderTypes.beaconBeam(BEAM_LOCATION, true)`) —
  커스텀 셰이더 없음(규칙 8), 셰이더팩 입장에서는 평범한 신호기 빔 드로우.
- 세로 기둥 4면, 각 면을 위·아래 두 띠로 나눠 **정점 알파**를 `0 → peak → 0` 으로 준다.
  GPU 가 정점 사이를 보간하므로 계단이 아니라 매끄러운 그러데이션이다.
- 굵기·높이·색·진하기(최대 알파)가 전부 우리 손에 있다. 바닐라 헬퍼의 인자 해석에
  의존하지 않으므로 버전이 올라도 어긋날 여지가 적다.
- 양면으로 찍는다(컬링이 켜져 있어도 한쪽만 사라지지 않게).

> ⚠ **이 훅에서 PoseStack 을 push/pop 하지 말 것.** 하나라도 짝이 안 맞으면 바닐라가
> `LevelRenderer.checkPoseStack` 에서 `IllegalStateException: Pose stack not empty` 로 게임을
> 죽인다(아이템을 던지는 순간 크래시로 실제 발생). 위치는 카메라 기준 오프셋을 계산해
> **정점 좌표에 직접 더한다** — 공유 스택을 아예 건드리지 않으면 이 사고가 원천 차단된다.

**파티클 모드도 남겨 뒀다**(모듈 설정 '렌더 방식'). 셰이더팩과 문제가 생기면 파티클로 돌리면
된다 — 파티클은 `level.addParticle` 만 쓰므로 렌더 훅조차 타지 않는다.

`LevelRendererInjectionTest` 가 훅 주입·바이트코드 검증과 함께 **바닐라 빔 API 시그니처가
그대로인지**까지 확인한다(우리 지오메트리를 만들지 않는다는 근거).

성능 대비: 대상 목록은 5틱마다만 다시 만들고(엔티티 질의가 비싸다) 파티클 스폰은 캐시된
목록으로만 한다. 거리 컷오프(기본 32블록)와 개수 상한(기본 64개, 가까운 순 절단)이
대량 드롭 상황을 막는다. 모듈이 꺼져 있으면 tick 첫 줄에서 빠져나가 <b>호출 자체가 없다</b>.

이후 백로그(웨이포인트·엔티티 상태바·데미지 인디케이터)에서 진짜 월드 지오메트리가 필요해지면
그때 훅을 뚫는다 — 지금 미리 만들어 둘 이유가 없다.

## H19·H20 — 사용자 지정 시간 (하늘만, 광원 불변)

26.1 은 하늘을 **데이터 주도 타임라인**에서 뽑는다. 조사 결과(디컴파일):

- `SkyRenderer.extractRenderState` 가 채우는 `SkyRenderState` 의 모든 값 —
  `sunAngle` · `moonAngle` · `starAngle` · `starBrightness` · `moonPhase` · `skyColor` ·
  `sunriseAndSunsetColor` — 은 전부 `EnvironmentAttributeProbe.getValue(속성, partialTick)` 에서 온다.
- 그 속성값은 `world/timeline/AttributeTrackSampler.applyTimeBased(값, tickId)` 가
  **클록 tick 을 키로** 샘플링한다. 클라이언트에서 tick 을 주는 곳은 `ClientClockManager.getTotalTicks`.
- **밝기는 다른 속성이다**: `SKY_LIGHT_FACTOR` · `SKY_LIGHT_COLOR` · `AMBIENT_LIGHT_COLOR` ·
  `BLOCK_LIGHT_TINT` 는 `LightmapRenderStateExtractor`(별도 render state)가 가져간다.

그래서 **H19 로 render state 를 뽑는 구간에 깃발을 세우고, 그 사이의 H20 조회에만 우리 시각을
돌려준다.** 결과적으로 태양·달·별 각도와 하늘·안개 색을 **바닐라가 직접** 우리 시각으로 계산한다 —
하늘 공식을 다시 구현하지 않으므로 버전이 올라도 어긋나지 않는다.

**구간을 `GameRenderer.extract` 로 잡은 이유 (2026-07-31 수정).** 처음에는 `SkyRenderer.extractRenderState`
만 감쌌는데, 그러면 **땅만 밝아지고 하늘은 밤 그대로**였다. 눈에 보이는 하늘 색을 지배하는 것은
`SkyRenderState.skyColor` 가 아니라 **대기 안개(`FOG_COLOR`, 역시 타임라인 값)** 이고, 그 계산은
하늘 렌더러 밖에서 돌기 때문이다. `LevelRenderer.extractLevel`(하늘) · 라이트맵 · 안개가 전부
`GameRenderer.extract` 안에서 만들어지므로, 구간을 거기로 넓히면 화면 환경이 한 시각으로 일관된다.

바뀌는 것과 안 바뀌는 것을 정확히 구분할 것:

| | 바뀌나 | |
|---|---|---|
| 하늘·태양·달·별·별밝기·하늘색 | ✅ | 내 화면만 |
| 대기 안개 색·구름 색 | ✅ | 내 화면만 |
| 라이트맵(화면에 보이는 밝기) | ✅ | 내 화면만 |
| **청크 광원 데이터(F3 light level)** | ❌ | 서버가 준 값 그대로 |
| **몹 스폰·농사·낮밤 판정·서버 시간** | ❌ | 전부 서버 시간 |

즉 게임 로직상의 광원 레벨은 그대로고 **렌더링 결과만** 달라진다. 다만 밤을 낮처럼 보이게
만들 수 있으므로 시각적으로는 밝기 조절과 같은 범주다 — 서버 규정 확인 대상이다.

날짜(총 틱 / 24000)는 유지하고 **하루 안의 시각만** 갈아끼운다 — 달 위상이 날짜에서 나오기 때문이다.

주의: extract 도중 바닐라가 예외를 던지면 TAIL 을 못 지나 깃발이 남는다. H10(프레임 끝)에서
매 프레임 내려 사고를 프레임 단위로 가둔다.

## H12 보충 — 셰이더팩에서 밝기 조절이 듣지 않는 이유 (2026-07-31 조사)

실측 사실 두 가지:

1. **훅은 셰이더팩을 켜도 계속 실행된다.** Iris(`iris-fabric-1.10.9+mc26.1.1`)의 `MixinLightTexture` 는
   `LightmapRenderState` 를 인자로 받아 **darkness 값만 캡처**한다. 라이트맵 상태를 만드는 것은 여전히
   바닐라 `LightmapRenderStateExtractor.extract` 이므로 H12 는 정상적으로 걸린다. "훅이 안 붙어서"가 아니다.
2. `extract` 는 **`needsUpdate` 가 false면 조기 return** 한다(디컴파일 offset 15). H12 는 TAIL(모든 RETURN
   직전)이라 이 경로에서도 실행되고, 우리가 `needsUpdate=true` 로 되돌려 라이트맵을 다시 만들게 한다 —
   바닐라에서 토글이 즉시 반영되는 이유가 이것이다.

→ 남는 원인은 **셰이더팩 쪽**이다. 팩이 바닐라 라이트맵 텍스처를 그대로 샘플링하면 우리 값이 먹고,
자체 조명 모델을 계산하는 팩이면 안 먹는다. 그래서 "어떤 팩은 되고 어떤 팩은 안 된다"로 보인다.
셰이더팩이 공통으로 읽는 값은 `screenBrightness`(= 바닐라 gamma)뿐이라, 팩 적용 중일 때는
`BrightnessController` 가 gamma 도 함께 올리고 끌 때 되돌린다. gamma 는 바닐라가 [0,1]로 제한하므로
셰이더 상태의 밝기 폭은 라이트맵 경로보다 좁다.

미검증 부분(인게임 재현 필요): 토글 시 `tycoon-client.log` 의
`brightness toggle: active=… shaderPack=… iris=…` 한 줄로 어느 경로였는지 확정할 수 있다.

**H13 (낚시 소리, RETURN 수정 + 인자 전달).** 인젝터 `injectReturnTransformWithArg`: 반환값 top-of-stack 위로 인자 1개(SoundInstance 슬롯1)를 로드해 훅 `(T, extra)T` 로 교체. 분기 없음 → 프레임 문제 없음. 로직은 `features/fishing/FishingController` 위임.

> **H14(파티클 투명도)는 2026-07-29 제거됐다.** 서버마다 커스텀 파티클/사운드를 써서 vanilla id 필터를 신뢰할 수 없었다. 낚시 조절은 **타인 입질음 볼륨만** 남았다.

---

## P8 마감 — 부팅 검증 · 환경별 확인 (2026-08-01)

**현재 훅**: H1~H13, H15~H20, H23 (H14 제거됨 · H21/H22 는 H19 로 흡수돼 결번).
번호는 **재사용하지 않는다** — 옛 로그/문서와 어긋나면 추적이 어려워진다.

### 부팅 검증

첫 클라이언트 틱에 로그로 한 줄 나온다:

```
[INFO] hook boot report: 21/21 injected
```

하나라도 못 붙으면 그 줄 다음에 빠진 목록이 `ERROR` 로 찍힌다.
**빠진 훅은 그 기능만 꺼지고 게임은 정상**이다(R1). 26.1.x 업데이트로 시그니처가 바뀌면
이 줄이 먼저 알려주고, 그다음 순서는 항상 **이 문서부터 갱신 → 코드**다.

빌드 단계에서도 실물 jar 로 검사한다(게임을 켜기 전에 깨진다):
`CoreTransformerTest` · `SoundEngineInjectionTest` · `GuiInjectionTest` · `ChatInjectionTest` ·
`SkyInjectionTest` · `LevelRendererInjectionTest` — 이들은 26.1 한 버전을 깊게 본다.
`VersionDriftTest` 는 반대로 **모든 훅 × `minecraft/` 에 있는 모든 버전 jar** 를 얕게 훑어
버전이 올라갔을 때 빠지는 훅을 잡는다(빠진 훅 이름을 그대로 보여준다).

### 로더별

| 환경 | 상태 |
|---|---|
| 바닐라 (`gradlew runDev`) | 전 기능 대상. 개발·검증 기준 환경 |
| Fabric (런처) | `-javaagent` 로만 붙고 mods/ 에 없다 → 모드 목록 미노출. `KnotExposure` 가 클래스 노출 처리 |
| NeoForge | 미검증. 훅이 안 붙으면 부팅 리포트에 뜨고 해당 기능만 비활성 |

같은 클래스를 건드리는 다른 모드(Sodium·Iris 등)와는 **메서드를 지우지 않는 한** 공존한다 —
우리는 기존 메서드에 호출만 끼워 넣기 때문이다. 지워지면 `HOOK MISSING` 으로 드러난다.

### 스모크 체크리스트 (인게임)

- [ ] 전 위젯 동시 활성 30분 — 메모리 증가·프레임 저하 확인 (`-Dtycoon.profile=true` 로 훅별 시간)
- [ ] 아이템 200개 드롭 — 개수 상한 동작, 프레임 저하 제한적
- [ ] 셰이더팩 on/off — 광선·시간·밝기
- [ ] 차원 이동(오버월드↔네더↔엔드) 직후 광선·시간
- [ ] 서버 접속 상태에서 채팅 송수신 · 귓속말 인식(타임스탬프 켠 채로)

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

타이쿤 클라이언트는 Fabric 프로필로 게임을 띄운다. 코어 모드는 **`-javaagent` 로만** 붙이고
**mods/·fabric.mod.json 을 쓰지 않는다** (모드 목록 미노출 = 서버 미허용 모드 검사 통과).

Knot 클래스로더가 시스템 클래스패스의 우리 클래스를 게임에 노출하지 않는 문제는,
`agent/KnotExposure` 가 `CoreTransformer.transform()` 에서 Knot 로더를 감지하면 1회
`FabricLauncherBase.getLauncher().addToClassPath(우리jar)` 를 호출해 해결한다. 이러면 Knot 이
우리 클래스를 직접 로드해 `net.minecraft.*` 참조가 게임과 동일 사본이 된다(모드 등록 아님).

시도했다 버린 방법(반복 금지): mods/+fabric.mod.json(→검사에 걸림),
`-Dfabric.debug.disableClassPathIsolation=true`(→app 로더 위임으로 loader constraint LinkageError).
바닐라(runDev)에선 KnotExposure 가 no-op.

상세: 런처 저장소의 `CORE_INTEGRATION.md`.


---

## H15 보충 — 왜 H13 만으로는 부족한가 (2026-07-29 실측)

`SoundEngine` 에는 `calculateVolume` 오버로드가 **둘** 있다.

| 오버로드 | 호출하는 곳 |
|---|---|
| `calculateVolume(SoundInstance)` | `tickInGameSound()`, `refreshCategoryVolume` 람다 |
| `calculateVolume(float, SoundSource)` | **`play(SoundInstance)`** |

즉 **소리가 처음 재생될 때는 `(SoundInstance)` 오버로드를 거치지 않는다.**
H13(= `(SoundInstance)` 반환 변조)만 걸면 낚시 소리처럼 **일회성 소리에는 전혀 적용되지 않는다**
(재생 중 볼륨 갱신·카테고리 변경 때만 먹는다).

→ **H15**: `play(SoundInstance)` 의 인자를 `Hooks.prepareSound` 로 통과시켜, 엔진이
`getVolume()` 을 읽기 **전에** `AbstractSoundInstance.volume`(final 아님) 을 직접 조정한다.

검증: `SoundEngineInjectionTest` 가 **실제 게임 jar 의 클래스**에 두 훅이 주입되는지 확인한다.
버전이 올라 시그니처가 바뀌면 이 테스트가 먼저 깨진다.
