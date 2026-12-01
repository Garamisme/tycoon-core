package kr.tycoon.client.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.List;
import kr.tycoon.client.CoreLog;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * ASM 트랜스포머. <b>멍청하게</b> — 대상 메서드에 {@code Hooks.xxx()} 정적 호출 1줄을 심는 것 외의
 * 로직은 없다. 화이트리스트 밖 클래스는 즉시 null(원본 통과). 변환 실패 시에도 원본 바이트를 반환한다
 * (규칙 6: 바닐라가 이긴다).
 *
 * <p>활성 훅: H1(KeyboardHandler.keyPress, HEAD 가로채기), H2(Minecraft.tick, TAIL 관찰),
 * H3(Gui.extractRenderState, TAIL 관찰+GuiGraphicsExtractor 전달).
 */
public final class CoreTransformer implements ClassFileTransformer {

    private static final String HOOKS = "kr/tycoon/client/Hooks";

    private static final String KEYBOARD_HANDLER = "net/minecraft/client/KeyboardHandler";
    private static final String MINECRAFT = "net/minecraft/client/Minecraft";
    private static final String GUI = "net/minecraft/client/gui/Gui";
    // 26.2 부터 HUD 그리기가 Gui 에서 갈라져 나온 클래스. 메서드 시그니처는 26.1 Gui 와 같다.
    private static final String HUD = "net/minecraft/client/gui/Hud";
    private static final String GUI_GRAPHICS_EXTRACTOR = "net/minecraft/client/gui/GuiGraphicsExtractor";
    private static final String CAMERA = "net/minecraft/client/Camera";
    private static final String MOUSE_HANDLER = "net/minecraft/client/MouseHandler";
    private static final String KEYBOARD_INPUT = "net/minecraft/client/player/KeyboardInput";
    private static final String GAME_RENDERER = "net/minecraft/client/renderer/GameRenderer";
    private static final String CHAT_COMPONENT = "net/minecraft/client/gui/components/ChatComponent";
    private static final String LIGHTMAP_EXTRACTOR = "net/minecraft/client/renderer/LightmapRenderStateExtractor";
    private static final String SKY_RENDERER = "net/minecraft/client/renderer/SkyRenderer";
    private static final String CLIENT_CLOCK = "net/minecraft/client/ClientClockManager";
    // 26.3 부터 시각 조회가 매니저에서 빠져 인스턴스의 totalTicks() 로 옮겨 갔다.
    private static final String CLIENT_CLOCK_INSTANCE =
        "net/minecraft/client/ClientClockManager$ClientClockInstance";
    private static final String LEVEL_RENDERER = "net/minecraft/client/renderer/LevelRenderer";
    private static final String SOUND_ENGINE = "net/minecraft/client/sounds/SoundEngine";
    private static final String ADVANCEMENT_WIDGET =
        "net/minecraft/client/gui/screens/advancements/AdvancementWidget";
    private static final String ADVANCEMENTS_SCREEN =
        "net/minecraft/client/gui/screens/advancements/AdvancementsScreen";
    private static final String MOB_EFFECT_FOG =
        "net/minecraft/client/renderer/fog/environment/MobEffectFogEnvironment";
    private static final String ENCHANTMENT = "net/minecraft/world/item/enchantment/Enchantment";
    private static final String PROFILE_KEY_MANAGER =
        "net/minecraft/client/multiplayer/AccountProfileKeyPairManager";
    private static final String USER_API_SERVICE = "com/mojang/authlib/minecraft/UserApiService";
    private static final String USER = "net/minecraft/client/User";
    private static final String ENTITY_RENDERER ="net/minecraft/client/renderer/entity/EntityRenderer";
    private static final String ENTITY_RENDER_STATE =
        "net/minecraft/client/renderer/entity/state/EntityRenderState";
    private static final String HUMANOID_MODEL = "net/minecraft/client/model/HumanoidModel";
    private static final String HUMANOID_RENDER_STATE =
        "net/minecraft/client/renderer/entity/state/HumanoidRenderState";
    private static final String TTF_DEF =
        "net/minecraft/client/gui/font/providers/TrueTypeGlyphProviderDefinition";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        // Fabric(Knot) 로더 위라면 우리 jar 를 Knot 클래스패스에 노출한다(1회). 그래야 게임이
        // 삽입된 Hooks 를 Knot 로 로드해 net.minecraft 참조가 게임과 동일 사본이 된다.
        KnotExposure.ensureExposed(loader);
        if (className == null) {
            return null;
        }
        try {
            switch (className) {
                case KEYBOARD_HANDLER -> {
                    byte[] out = injectHeadIntercept(classfileBuffer, "keyPress",
                        "(JILnet/minecraft/client/input/KeyEvent;)V", HOOKS, "onKeyPress");
                    CoreLog.info("transformed " + KEYBOARD_HANDLER + ".keyPress [H1]");
                    return out;
                }
                case MINECRAFT -> {
                    byte[] out = injectTailCall(classfileBuffer, "tick", "()V",
                        HOOKS, "onClientTick", "()V", List.of());
                    CoreLog.info("transformed " + MINECRAFT + ".tick [H2]");
                    return out;
                }
                case GUI, HUD -> {
                    // HUD 를 그리는 클래스는 26.1 이면 Gui, 26.2 부터는 Hud 다. 둘 다 화이트리스트에
                    // 두고, 이 버전에서 HUD 를 안 그리는 쪽(26.2 의 Gui)은 손대지 않는다 —
                    // 그냥 주입을 걸면 없는 메서드라 MISSING 으로 잡혀 부팅 리포트가 거짓말을 한다.
                    String extractDesc =
                        "(L" + GUI_GRAPHICS_EXTRACTOR + ";Lnet/minecraft/client/DeltaTracker;)V";
                    if (!hasMethod(classfileBuffer, "extractRenderState", extractDesc)) {
                        return null;
                    }
                    byte[] out = injectTailCall(classfileBuffer, "extractRenderState", extractDesc,
                        HOOKS, "onHudRender", "(L" + GUI_GRAPHICS_EXTRACTOR + ";)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1)));
                    // H16: extractEffects HEAD 가로채기 — 우리 물약 효과 HUD가 켜져 있으면
                    // 바닐라 물약 아이콘을 소비해 같은 정보가 두 군데 나오지 않게 한다.
                    out = injectHeadIntercept(out, "extractEffects", extractDesc,
                        HOOKS, "onExtractEffects");
                    CoreLog.info("transformed " + className + ".extractRenderState[H3] + extractEffects[H16]");
                    return out;
                }
                case CAMERA -> {
                    byte[] out = injectReturnTransform(classfileBuffer, "calculateFov", "(F)F",
                        HOOKS, "modifyFov"); // H4
                    // H5: 포토 모드 절대각도 + 오빗 거리 (벽충돌 보정은 바닐라 그대로).
                    out = injectArgRewrite(out, "setRotation", "(FF)V", List.of(
                        new ArgRewrite(1, Type.FLOAT_TYPE, HOOKS, "photoYaw"),
                        new ArgRewrite(2, Type.FLOAT_TYPE, HOOKS, "photoPitch")));
                    out = injectArgRewrite(out, "getMaxZoom", "(F)F", List.of(
                        new ArgRewrite(1, Type.FLOAT_TYPE, HOOKS, "photoOrbitDistance")));
                    CoreLog.info("transformed " + CAMERA + ".calculateFov[H4] + setRotation/getMaxZoom[H5]");
                    return out;
                }
                case MOUSE_HANDLER -> {
                    byte[] out = injectHeadIntercept(classfileBuffer, "onScroll", "(JDD)V",
                        HOOKS, "onScroll"); // H7
                    out = injectHeadIntercept(out, "onButton",
                        "(JLnet/minecraft/client/input/MouseButtonInfo;I)V", HOOKS, "onMouseButton"); // H9
                    // H6: 포토 모드 중 마우스 회전 가로채기(플레이어 회전/패킷 미발생). self 전달.
                    out = injectHeadInterceptWithSelf(out, "turnPlayer", "(D)V",
                        HOOKS, "onTurnPlayer", MOUSE_HANDLER);
                    CoreLog.info("transformed " + MOUSE_HANDLER + ".onScroll[H7] + onButton[H9] + turnPlayer[H6]");
                    return out;
                }
                case KEYBOARD_INPUT -> {
                    // H8: tick TAIL — 계산된 moveVector 를 포토 모드 시 카메라 기준으로 재매핑.
                    byte[] out = injectTailCallWithSelf(classfileBuffer, "tick", "()V",
                        HOOKS, "onMovementInput", KEYBOARD_INPUT);
                    CoreLog.info("transformed " + KEYBOARD_INPUT + ".tick [H8]");
                    return out;
                }
                case LEVEL_RENDERER -> {
                    // H23: submitEntities TAIL — 엔티티 제출 직후에 우리 빔을 같은 수집기로 제출한다.
                    // PoseStack(슬롯1) + SubmitNodeCollector(슬롯3) 전달.
                    byte[] out = injectTailCall(classfileBuffer, "submitEntities",
                        "(Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/state/level/LevelRenderState;"
                            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
                        HOOKS, "onSubmitEntities",
                        "(Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1), new ArgLoad(Opcodes.ALOAD, 3)));
                    CoreLog.info("transformed " + LEVEL_RENDERER + ".submitEntities [H23]");
                    return out;
                }
                case ENTITY_RENDERER -> {
                    // H27: extractRenderState TAIL — 상태가 다 채워진 뒤 빈 scoreText 줄에 체력을 넣는다.
                    // 서브클래스는 super 를 먼저 부르고 scoreText 를 다시 쓰지 않는다(26.1 javap 확인).
                    byte[] out = injectTailCall(classfileBuffer, "extractRenderState",
                        "(Lnet/minecraft/world/entity/Entity;L" + ENTITY_RENDER_STATE + ";F)V",
                        HOOKS, "onEntityExtract",
                        "(Lnet/minecraft/world/entity/Entity;L" + ENTITY_RENDER_STATE + ";F)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1), new ArgLoad(Opcodes.ALOAD, 2),
                            new ArgLoad(Opcodes.FLOAD, 3)));
                    CoreLog.info("transformed " + ENTITY_RENDERER + ".extractRenderState [H27]");
                    return out;
                }
                case HUMANOID_MODEL -> {
                    // H37: setupAnim TAIL(+self) — 바닐라 포즈가 다 정해진 뒤 이모트 뼈대를 덮어쓴다.
                    // PlayerModel.setupAnim 은 보이기 설정 후 마지막에 super 를 부르고, 갑옷 모델은
                    // HumanoidModel 그 자체라 한 곳으로 몸·갑옷이 같이 따라간다(26.1 javap 확인).
                    byte[] out = injectTailCallWithSelf(classfileBuffer, "setupAnim",
                        "(L" + HUMANOID_RENDER_STATE + ";)V", HOOKS, "onHumanoidPose", HUMANOID_MODEL);
                    CoreLog.info("transformed " + HUMANOID_MODEL + ".setupAnim [H37]");
                    return out;
                }
                case ADVANCEMENT_WIDGET -> {
                    // H30: setProgress HEAD(+self) — 진행도가 private 필드라 들어올 때 받아 둔다(소비 안 함).
                    byte[] out = injectHeadInterceptWithSelf(classfileBuffer, "setProgress",
                        "(Lnet/minecraft/advancements/AdvancementProgress;)V",
                        HOOKS, "onAdvancementProgress", ADVANCEMENT_WIDGET);
                    // H31: extractHover TAIL(+self) — 마우스가 올라간 위젯을 표시만 한다.
                    // 26.3 은 extractHover 인자가 int 하나 늘었다.
                    String hover = "(L" + GUI_GRAPHICS_EXTRACTOR + ";IIFII)V";
                    if (!hasMethod(classfileBuffer, "extractHover", hover)) {
                        hover = "(L" + GUI_GRAPHICS_EXTRACTOR + ";IIFIII)V";
                    }
                    out = injectTailCallWithSelf(out, "extractHover", hover,
                        HOOKS, "onAdvancementHover", ADVANCEMENT_WIDGET);
                    // H33: 생성자 TAIL — 제목·설명(DisplayInfo)을 받아 둔다.
                    // 26.3 은 생성자에서 AdvancementTab 이 빠져 DisplayInfo 슬롯이 4 → 3 으로 당겨졌다.
                    String widgetTail = "Lnet/minecraft/client/Minecraft;"
                        + "Lnet/minecraft/advancements/AdvancementNode;Lnet/minecraft/advancements/DisplayInfo;)V";
                    String widgetInit = "(Lnet/minecraft/client/gui/screens/advancements/AdvancementTab;" + widgetTail;
                    int displaySlot = 4;
                    if (!hasMethod(classfileBuffer, "<init>", widgetInit)) {
                        widgetInit = "(" + widgetTail;
                        displaySlot = 3;
                    }
                    out = injectTailCall(out, "<init>", widgetInit,
                        HOOKS, "onAdvancementWidget",
                        "(L" + ADVANCEMENT_WIDGET + ";Lnet/minecraft/advancements/DisplayInfo;)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 0), new ArgLoad(Opcodes.ALOAD, displaySlot)));
                    CoreLog.info("transformed " + ADVANCEMENT_WIDGET
                        + ".setProgress[H30] + extractHover[H31] + <init>[H33]");
                    return out;
                }
                case ADVANCEMENTS_SCREEN -> {
                    // H32: extractRenderState TAIL — 화면 좌표계(마우스 그대로)에서 조건 목록 툴팁을 띄운다.
                    byte[] out = injectTailCall(classfileBuffer, "extractRenderState",
                        "(L" + GUI_GRAPHICS_EXTRACTOR + ";IIF)V",
                        HOOKS, "onAdvancementsScreen", "(L" + GUI_GRAPHICS_EXTRACTOR + ";II)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1), new ArgLoad(Opcodes.ILOAD, 2),
                            new ArgLoad(Opcodes.ILOAD, 3)));
                    // H34·H35: 클릭 RETURN — 누른 자리 기억 / 제자리에서 떼면 자세히 보기 화면.
                    // 누를 때 바로 열지 않는다: 위젯 위에서 시작한 지도 끌기와 구분해야 한다.
                    out = injectReturnTransformWithArg(out, "mouseClicked",
                        "(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z",
                        HOOKS, "onAdvancementsClick", "(ZLnet/minecraft/client/input/MouseButtonEvent;)Z",
                        new ArgLoad(Opcodes.ALOAD, 1));
                    out = injectReturnTransformWithArg(out, "mouseReleased",
                        "(Lnet/minecraft/client/input/MouseButtonEvent;)Z",
                        HOOKS, "onAdvancementsRelease", "(ZLnet/minecraft/client/input/MouseButtonEvent;)Z",
                        new ArgLoad(Opcodes.ALOAD, 1));
                    // H36: 생성자 TAIL — 이 화면을 연 화면(슬롯2)을 기억한다. 자세히 보기에서 돌아갈 때
                    // 새 발전과제 화면을 만들며 그대로 넘겨 준다(같은 객체 재사용은 리스너가 끊긴다).
                    out = injectTailCall(out, "<init>",
                        "(Lnet/minecraft/client/multiplayer/ClientAdvancements;"
                            + "Lnet/minecraft/client/gui/screens/Screen;)V",
                        HOOKS, "onAdvancementsScreenCreate",
                        "(L" + ADVANCEMENTS_SCREEN + ";Lnet/minecraft/client/gui/screens/Screen;)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 0), new ArgLoad(Opcodes.ALOAD, 2)));
                    CoreLog.info("transformed " + ADVANCEMENTS_SCREEN
                        + ".extractRenderState[H32] + mouseClicked[H34] + mouseReleased[H35] + <init>[H36]");
                    return out;
                }
                case MOB_EFFECT_FOG -> {
                    // H25: isApplicable RETURN(+self) — 어둠 안개만 "해당 없음"으로. 안개 설정·색·밝기
                    // 보정이 전부 이 판정 뒤에 있다. Darkness 는 오버라이드가 없어 부모를 후킹한다.
                    byte[] out = injectReturnTransformWithArg(classfileBuffer, "isApplicable",
                        "(Lnet/minecraft/world/level/material/FogType;Lnet/minecraft/world/entity/Entity;)Z",
                        HOOKS, "fogApplicable", "(ZL" + MOB_EFFECT_FOG + ";)Z",
                        new ArgLoad(Opcodes.ALOAD, 0));
                    CoreLog.info("transformed " + MOB_EFFECT_FOG + ".isApplicable [H25]");
                    return out;
                }
                case ENCHANTMENT -> {
                    // H26: static getFullname(Holder, int) RETURN — 만렙 노랑 / 그 외 초록(저주는 그대로).
                    // 툴팁·인챈트 테이블·마법 부여된 책이 전부 이 한 곳에서 이름을 만든다.
                    byte[] out = injectReturnTransformWithArg(classfileBuffer, "getFullname",
                        "(Lnet/minecraft/core/Holder;I)Lnet/minecraft/network/chat/Component;",
                        HOOKS, "enchantName",
                        "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/core/Holder;I)"
                            + "Lnet/minecraft/network/chat/Component;",
                        new ArgLoad(Opcodes.ALOAD, 0), new ArgLoad(Opcodes.ILOAD, 1));
                    CoreLog.info("transformed " + ENCHANTMENT + ".getFullname [H26]");
                    return out;
                }
                case PROFILE_KEY_MANAGER -> {
                    // H28: 키 재발급에 쓸 UserApiService 를 갱신된 토큰의 것으로 바꾼다(없으면 원본).
                    byte[] out = injectArgRewrite(classfileBuffer, "fetchProfileKeyPair",
                        "(L" + USER_API_SERVICE + ";)Lnet/minecraft/world/entity/player/ProfileKeyPair;",
                        List.of(new ArgRewrite(1, Type.getObjectType(USER_API_SERVICE), HOOKS, "profileKeyApi")));
                    CoreLog.info("transformed " + PROFILE_KEY_MANAGER + ".fetchProfileKeyPair [H28]");
                    return out;
                }
                case USER -> {
                    // H29: 서버 접속 인증(joinServer)이 쓰는 토큰. 갱신 전에는 원본 그대로.
                    byte[] out = injectReturnTransform(classfileBuffer, "getAccessToken",
                        "()Ljava/lang/String;", HOOKS, "accessToken");
                    CoreLog.info("transformed " + USER + ".getAccessToken [H29]");
                    return out;
                }
                case CLIENT_CLOCK -> {
                    // H20: 하늘 렌더 중에만 시각을 갈아끼운다. 그 밖에서는 서버 시간 그대로.
                    String ticksDesc = "(Lnet/minecraft/core/Holder;)J";
                    if (!hasMethod(classfileBuffer, "getTotalTicks", ticksDesc)) {
                        return null;   // 26.3+ 는 CLIENT_CLOCK_INSTANCE 쪽에 붙는다
                    }
                    byte[] out = injectReturnTransform(classfileBuffer, "getTotalTicks",
                        ticksDesc, HOOKS, "skyClockTime");
                    CoreLog.info("transformed " + CLIENT_CLOCK + ".getTotalTicks [H20]");
                    return out;
                }
                case CLIENT_CLOCK_INSTANCE -> {
                    byte[] out = injectReturnTransform(classfileBuffer, "totalTicks",
                        "()J", HOOKS, "skyClockTime");
                    CoreLog.info("transformed " + CLIENT_CLOCK_INSTANCE + ".totalTicks [H20]");
                    return out;
                }
                case GAME_RENDERER -> {
                    // H10: render TAIL — 프레임 끝(스크린샷 캡처 지점).
                    // 26.3 은 render 인자가 없어졌다(프레임 값은 extract 가 받는다).
                    String renderDesc = "(Lnet/minecraft/client/DeltaTracker;Z)V";
                    if (!hasMethod(classfileBuffer, "render", renderDesc)) {
                        renderDesc = "()V";
                    }
                    byte[] out = injectTailCall(classfileBuffer, "render",
                        renderDesc, HOOKS, "onFrameEnd", "()V", List.of());
                    // H19: extract 구간 — 하늘·라이트맵·안개 render state 가 전부 여기서 뽑힌다.
                    // 이 구간에서만 시계를 갈아끼우면 화면 환경 전체가 한 시각으로 일관되게 나온다.
                    String extractDesc = "(Lnet/minecraft/client/DeltaTracker;Z)V";
                    out = injectHeadIntercept(out, "extract", extractDesc, HOOKS, "onExtractBegin");
                    out = injectTailCall(out, "extract", extractDesc,
                        HOOKS, "onExtractEnd", "()V", List.of());
                    CoreLog.info("transformed " + GAME_RENDERER + ".render[H10] + extract[H19]");
                    return out;
                }
                case CHAT_COMPONENT -> {
                    // H11: addMessage TAIL 관찰 — Component(슬롯1) + GuiMessageSource(슬롯3)를 넘긴다.
                    // source 로 서버 시스템 메시지만 걸러 플레이어 공개채팅 위조를 차단(보안). 관찰만(바닐라 그대로).
                    byte[] out = injectTailCall(classfileBuffer, "addMessage",
                        "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;"
                            + "Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;"
                            + "Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
                        HOOKS, "onChatMessage",
                        "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1), new ArgLoad(Opcodes.ALOAD, 3)));
                    // H17: 크기 계산 3종 반환값 변조. 모듈 OFF 면 바닐라 값을 그대로 돌려준다.
                    out = injectReturnTransform(out, "getWidth", "()I", HOOKS, "chatWidth");
                    out = injectReturnTransform(out, "getHeight", "()I", HOOKS, "chatHeight");
                    out = injectReturnTransform(out, "getScale", "()D", HOOKS, "chatScale");
                    // H18: 표시용 Component 앞머리(타임스탬프). 전송 경로와 무관.
                    out = injectArgRewrite(out, "addMessage",
                        "(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;"
                            + "Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;"
                            + "Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
                        List.of(new ArgRewrite(1, Type.getObjectType("net/minecraft/network/chat/Component"),
                            HOOKS, "decorateChatLine")));
                    CoreLog.info("transformed " + CHAT_COMPONENT
                        + ".addMessage[H11·H18] + getWidth/getHeight/getScale[H17]");
                    return out;
                }
                case LIGHTMAP_EXTRACTOR -> {
                    String desc = "(Lnet/minecraft/client/renderer/state/LightmapRenderState;F)V";
                    // H21: extract HEAD — 라이트맵 구간에도 직접 시간 창을 연다. H19(추출 단계 전체)가
                    // 이미 감싸고 있지만, 라이트맵만 별도 경로로 불릴 때를 놓치지 않으려고 겹쳐 둔다.
                    // 중첩은 깊이 카운터로 안전하다(안쪽이 끝나도 바깥 창은 유지).
                    // self 를 받아야 한다 — 라이트맵은 자기 needsUpdate 가 설 때만 다시 샘플링하는데,
                    // 모듈을 켜는 것만으로는 그 플래그가 안 선다(첫 입장엔 전부 dirty 라 우연히 먹었다).
                    byte[] out = injectHeadInterceptWithSelf(classfileBuffer, "extract", desc,
                        HOOKS, "onLightmapExtractBegin", LIGHTMAP_EXTRACTOR);
                    // H12: extract TAIL — 밝기 조절 적용 + 시간 창 닫기.
                    out = injectTailCall(out, "extract", desc,
                        HOOKS, "onLightmapExtract",
                        "(Lnet/minecraft/client/renderer/state/LightmapRenderState;)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1)));
                    CoreLog.info("transformed " + LIGHTMAP_EXTRACTOR + ".extract [H12·H21]");
                    return out;
                }
                case SOUND_ENGINE -> {
                    // H13: calculateVolume(SoundInstance) RETURN — 반환 볼륨 + SoundInstance 를 훅에 넘겨 조절.
                    byte[] out = injectReturnTransformWithArg(classfileBuffer, "calculateVolume",
                        "(Lnet/minecraft/client/resources/sounds/SoundInstance;)F",
                        HOOKS, "modifyFishingVolume",
                        "(FLnet/minecraft/client/resources/sounds/SoundInstance;)F",
                        new ArgLoad(Opcodes.ALOAD, 1));
                    // H15: play(SoundInstance) 의 인자를 훅에 통과시켜 재생 직전 볼륨을 조정한다.
                    // (play 는 calculateVolume(SoundInstance) 를 호출하지 않는다 — 26.1 확인)
                    out = injectArgRewrite(out, "play",
                        "(Lnet/minecraft/client/resources/sounds/SoundInstance;)"
                        + "Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
                        List.of(new ArgRewrite(1,
                            Type.getObjectType("net/minecraft/client/resources/sounds/SoundInstance"),
                            HOOKS, "prepareSound")));
                    CoreLog.info("transformed " + SOUND_ENGINE + ".calculateVolume [H13] + play [H15]");
                    return out;
                }
                case TTF_DEF -> {
                    // H24: 생성자 인자 재작성 — 리소스팩이 적어 둔 글꼴 크기에 사용자 배율을 곱한다.
                    // 슬롯: 0=this 1=location 2=size 3=oversample 4=shift 5=skip.
                    // 어느 글꼴인지 알아야 배율을 고를 수 있으므로 location(슬롯1)도 함께 넘긴다.
                    byte[] out = injectArgRewrite(classfileBuffer, "<init>",
                        "(Lnet/minecraft/resources/Identifier;FFL" + TTF_DEF + "$Shift;"
                            + "Ljava/lang/String;)V",
                        List.of(new ArgRewrite(2, Type.FLOAT_TYPE, HOOKS, "fontSize",
                            List.of(new ArgLoad(Opcodes.ALOAD, 1)),
                            "Lnet/minecraft/resources/Identifier;")));
                    CoreLog.info("transformed " + TTF_DEF + ".<init> [H24]");
                    return out;
                }
                default -> {
                    return null; // 화이트리스트 외 즉시 통과
                }
            }
        } catch (Throwable t) {
            CoreLog.error("transform failed for " + className + ", returning original bytes", t);
            return null; // 원본 바이트 그대로
        }
    }

    // =========================================================================
    // HEAD 가로채기 — void 인스턴스 메서드의 모든 인자를 그대로 훅에 넘기고 boolean 소비 판정.
    //   H1 (keyPress: J I KeyEvent), H7 (onScroll: J D D) 공용.
    // =========================================================================

    /**
     * <pre>
     *   (모든 인자 로드)
     *   INVOKESTATIC hookOwner.hookName (원본 인자들)Z
     *   IFEQ cont                                       // false → 바닐라 계속
     *   RETURN                                          // true  → 소비(원본 스킵)
     * cont:                                             // 원본 메서드 시작 (F_SAME)
     * </pre>
     *
     * 새 분기 타겟 {@code cont} 는 메서드 진입 상태와 동일하므로 {@code F_SAME} 프레임을 수동 삽입한다.
     * COMPUTE_MAXS만 사용(COMPUTE_FRAMES는 부트스트랩 중 클래스 로딩을 유발하므로 금지).
     */
    static byte[] injectHeadIntercept(byte[] input, String targetMethod, String targetDesc,
                                      String hookOwner, String hookName) {
        if (Type.getReturnType(targetDesc).getSort() != Type.VOID) {
            throw new IllegalArgumentException("head-intercept target must be void: " + targetDesc);
        }
        Type[] args = Type.getArgumentTypes(targetDesc);
        StringBuilder desc = new StringBuilder("(");
        for (Type a : args) {
            desc.append(a.getDescriptor());
        }
        desc.append(")Z");
        String hookDesc = desc.toString();
        return rewrite(input, targetMethod, targetDesc, mv ->
            new HeadInterceptor(mv, hookOwner, hookName, hookDesc, args));
    }

    private static final class HeadInterceptor extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final Type[] args;

        HeadInterceptor(MethodVisitor mv, String hookOwner, String hookName, String hookDesc, Type[] args) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.args = args;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            int slot = 1; // 인스턴스 메서드: 0=this
            for (Type a : args) {
                mv.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
                slot += a.getSize(); // long/double 은 2슬롯
            }
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            Label cont = new Label();
            mv.visitJumpInsn(Opcodes.IFEQ, cont);
            mv.visitInsn(Opcodes.RETURN);
            mv.visitLabel(cont);
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
    }

    // =========================================================================
    // H4: 반환값 변조 — (T)T 메서드의 모든 return 직전에 훅을 끼워 top-of-stack 값을 교체.
    //     분기를 추가하지 않으므로 스택맵 프레임 문제가 없다.
    // =========================================================================

    static byte[] injectReturnTransform(byte[] input, String targetMethod, String targetDesc,
                                        String hookOwner, String hookName) {
        Type ret = Type.getReturnType(targetDesc);
        String hookDesc = "(" + ret.getDescriptor() + ")" + ret.getDescriptor();
        int returnOpcode = ret.getOpcode(Opcodes.IRETURN);
        return rewrite(input, targetMethod, targetDesc, mv ->
            new ReturnTransformer(mv, hookOwner, hookName, hookDesc, returnOpcode));
    }

    private static final class ReturnTransformer extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final int returnOpcode;

        ReturnTransformer(MethodVisitor mv, String hookOwner, String hookName, String hookDesc, int returnOpcode) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.returnOpcode = returnOpcode;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == returnOpcode) { // 반환 직전: top-of-stack 값을 훅으로 교체
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            }
            super.visitInsn(opcode);
        }
    }

    // =========================================================================
    // H13: 반환값 변조 + 인자 전달 — (…)T 메서드의 모든 return 직전에, top-of-stack(반환값)
    //     위로 추가 인자들을 로드해 훅(T, extra…)T 로 교체한다. 분기 없음 → 프레임 문제 없음.
    // =========================================================================

    static byte[] injectReturnTransformWithArg(byte[] input, String targetMethod, String targetDesc,
                                               String hookOwner, String hookName, String hookDesc, ArgLoad... extra) {
        Type ret = Type.getReturnType(targetDesc);
        int returnOpcode = ret.getOpcode(Opcodes.IRETURN);
        return rewrite(input, targetMethod, targetDesc, mv ->
            new ReturnTransformerWithArg(mv, hookOwner, hookName, hookDesc, returnOpcode, extra));
    }

    private static final class ReturnTransformerWithArg extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final int returnOpcode;
        private final ArgLoad[] extra;

        ReturnTransformerWithArg(MethodVisitor mv, String hookOwner, String hookName, String hookDesc,
                                 int returnOpcode, ArgLoad[] extra) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.returnOpcode = returnOpcode;
            this.extra = extra;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == returnOpcode) { // [retVal] → [retVal, extra…] → 훅 → [retVal']
                for (ArgLoad a : extra) {
                    mv.visitVarInsn(a.opcode(), a.slot());
                }
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            }
            super.visitInsn(opcode);
        }
    }

    // =========================================================================
    // H2/H3: TAIL 관찰 — void 메서드의 모든 RETURN 직전에 정적 호출 삽입.
    //        분기를 추가하지 않으므로 스택맵 프레임 문제가 없다.
    // =========================================================================

    /** 삽입 전 로드할 인자(예: GuiGraphicsExtractor = ALOAD 1). */
    record ArgLoad(int opcode, int slot) {
    }

    static byte[] injectTailCall(byte[] input, String targetMethod, String targetDesc,
                                 String hookOwner, String hookName, String hookDesc, List<ArgLoad> args) {
        return rewrite(input, targetMethod, targetDesc, mv ->
            new TailInjector(mv, hookOwner, hookName, hookDesc, args));
    }

    private static final class TailInjector extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final List<ArgLoad> args;

        TailInjector(MethodVisitor mv, String hookOwner, String hookName, String hookDesc, List<ArgLoad> args) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.args = args;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) { // void 메서드의 반환 직전
                for (ArgLoad a : args) {
                    mv.visitVarInsn(a.opcode(), a.slot());
                }
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            }
            super.visitInsn(opcode);
        }
    }

    /** TAIL 관찰 + this 전달 (H8: KeyboardInput.tick 종료 후 moveVector 재매핑). */
    static byte[] injectTailCallWithSelf(byte[] input, String targetMethod, String targetDesc,
                                         String hookOwner, String hookName, String selfInternalName) {
        Type[] args = Type.getArgumentTypes(targetDesc);
        StringBuilder desc = new StringBuilder("(L").append(selfInternalName).append(";");
        for (Type a : args) {
            desc.append(a.getDescriptor());
        }
        desc.append(")V");
        String hookDesc = desc.toString();
        return rewrite(input, targetMethod, targetDesc, mv ->
            new TailInjectorWithSelf(mv, hookOwner, hookName, hookDesc, args));
    }

    private static final class TailInjectorWithSelf extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final Type[] args;

        TailInjectorWithSelf(MethodVisitor mv, String hookOwner, String hookName, String hookDesc, Type[] args) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.args = args;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == Opcodes.RETURN) {
                mv.visitVarInsn(Opcodes.ALOAD, 0); // this
                int slot = 1;
                for (Type a : args) {
                    mv.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
                    slot += a.getSize();
                }
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            }
            super.visitInsn(opcode);
        }
    }

    // =========================================================================
    // H6: HEAD 가로채기 + this 전달 — turnPlayer(D) 처럼 인스턴스 필드가 필요한 경우.
    // =========================================================================

    static byte[] injectHeadInterceptWithSelf(byte[] input, String targetMethod, String targetDesc,
                                              String hookOwner, String hookName, String selfInternalName) {
        if (Type.getReturnType(targetDesc).getSort() != Type.VOID) {
            throw new IllegalArgumentException("head-intercept target must be void: " + targetDesc);
        }
        Type[] args = Type.getArgumentTypes(targetDesc);
        StringBuilder desc = new StringBuilder("(L").append(selfInternalName).append(";");
        for (Type a : args) {
            desc.append(a.getDescriptor());
        }
        desc.append(")Z");
        String hookDesc = desc.toString();
        return rewrite(input, targetMethod, targetDesc, mv ->
            new HeadInterceptorWithSelf(mv, hookOwner, hookName, hookDesc, args));
    }

    private static final class HeadInterceptorWithSelf extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;
        private final Type[] args;

        HeadInterceptorWithSelf(MethodVisitor mv, String hookOwner, String hookName, String hookDesc, Type[] args) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.args = args;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            mv.visitVarInsn(Opcodes.ALOAD, 0); // this
            int slot = 1;
            for (Type a : args) {
                mv.visitVarInsn(a.getOpcode(Opcodes.ILOAD), slot);
                slot += a.getSize();
            }
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            Label cont = new Label();
            mv.visitJumpInsn(Opcodes.IFEQ, cont);
            mv.visitInsn(Opcodes.RETURN);
            mv.visitLabel(cont);
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        }
    }

    // =========================================================================
    // H5: 인자 재작성 — HEAD에서 특정 인자 슬롯을 passthrough 훅(T)T 결과로 덮어쓴다.
    //     분기 없음 → 프레임 문제 없음. 훅이 원본을 그대로 반환하면 무동작.
    // =========================================================================

    /** (인자 슬롯, 타입, 훅 소유자, 훅 이름) — 훅 시그니처는 (T)T. */
    /**
     * 인자 하나를 훅의 반환값으로 갈아끼운다. {@code extra} 를 주면 <b>판단에 쓸 다른 인자</b>도
     * 함께 넘긴다(예: 글꼴 크기를 바꿀 때 어느 글꼴인지 알아야 한다).
     */
    record ArgRewrite(int slot, Type type, String hookOwner, String hookName,
                      List<ArgLoad> extra, String extraDesc) {

        ArgRewrite(int slot, Type type, String hookOwner, String hookName) {
            this(slot, type, hookOwner, hookName, List.of(), "");
        }
    }

    static byte[] injectArgRewrite(byte[] input, String targetMethod, String targetDesc, List<ArgRewrite> rewrites) {
        return rewrite(input, targetMethod, targetDesc, mv -> new ArgRewriter(mv, rewrites));
    }

    private static final class ArgRewriter extends MethodVisitor {
        private final List<ArgRewrite> rewrites;

        ArgRewriter(MethodVisitor mv, List<ArgRewrite> rewrites) {
            super(Opcodes.ASM9, mv);
            this.rewrites = rewrites;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            for (ArgRewrite r : rewrites) {
                String d = r.type().getDescriptor();
                mv.visitVarInsn(r.type().getOpcode(Opcodes.ILOAD), r.slot());
                for (ArgLoad a : r.extra()) {
                    mv.visitVarInsn(a.opcode(), a.slot());
                }
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, r.hookOwner(), r.hookName(),
                    "(" + d + r.extraDesc() + ")" + d, false);
                mv.visitVarInsn(r.type().getOpcode(Opcodes.ISTORE), r.slot());
            }
        }
    }

    // =========================================================================

    private interface MethodRewriter {
        MethodVisitor wrap(MethodVisitor mv);
    }

    /**
     * 부팅 검증용 집계. 훅은 클래스가 로드될 때 하나씩 붙는데, 그때마다 찍히는 로그는 흩어져 있어
     * "몇 개 중 몇 개가 붙었나"를 한눈에 볼 수 없다. 여기 모아 두고 첫 틱에 한 줄로 보고한다.
     */
    private static final java.util.Set<String> INJECTED = new java.util.LinkedHashSet<>();
    private static final java.util.Set<String> MISSING = new java.util.LinkedHashSet<>();
    private static boolean reported;

    /**
     * 주입이 한바퀴 돈 뒤 1회. 실패한 훅이 있으면 <b>그 기능만</b> 꺼진 채 게임은 정상 동작한다(R1) —
     * 무엇이 빠졌는지 여기서 확인한다.
     *
     * <p><b>반드시 에이전트 쪽(앱 클래스로더)에서 불러야 한다.</b> Fabric 에서는 우리 클래스가
     * 앱 로더와 Knot 로더에 각각 한 벌씩 올라간다 — 변환은 앱 쪽에서 도는데 게임 코드(Hooks)는
     * Knot 쪽이라, 거기서 부르면 <b>빈 집계를 읽어 늘 0/0 이 찍힌다</b>(실제로 그랬다).
     */
    public static synchronized void logBootReport() {
        if (reported) {
            return;
        }
        reported = true;
        int total = INJECTED.size() + MISSING.size();
        CoreLog.info("hook boot report: " + INJECTED.size() + "/" + total + " injected");
        if (!MISSING.isEmpty()) {
            CoreLog.error("hook boot report: MISSING " + MISSING
                + " — 해당 기능만 비활성(게임은 정상). 26.1.x 업데이트면 docs/HOOKS.md 부터 갱신할 것", null);
        }
    }

    /**
     * 이 클래스가 그 (메서드, 디스크립터)를 실제로 갖고 있는가. 버전마다 대상 클래스가 갈리는
     * 훅에서 <b>주입을 시도하기 전에</b> 묻는다 — 시도했다가 못 찾으면 MISSING 으로 집계돼
     * 부팅 리포트가 "기능이 빠졌다"고 잘못 말한다.
     */
    private static boolean hasMethod(byte[] input, String method, String desc) {
        boolean[] found = {false};
        new ClassReader(input).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                if (name.equals(method) && descriptor.equals(desc)) {
                    found[0] = true;
                }
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return found[0];
    }

    /** 시그니처가 안 맞아 빠진 훅들({@code 클래스.메서드}). 버전 드리프트 테스트가 읽는다. */
    public static synchronized java.util.Set<String> missingHooks() {
        return java.util.Set.copyOf(MISSING);
    }

    private static byte[] rewrite(byte[] input, String targetMethod, String targetDesc, MethodRewriter rewriter) {
        ClassReader cr = new ClassReader(input);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        boolean[] matched = {false};
        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (name.equals(targetMethod) && descriptor.equals(targetDesc)) {
                    matched[0] = true;
                    return rewriter.wrap(mv);
                }
                return mv;
            }
        };
        cr.accept(cv, 0); // 원본 프레임 유지 (SKIP/EXPAND 하지 않음)
        String id = simpleName(cr.getClassName()) + "." + targetMethod;
        if (!matched[0]) {
            // R1: 시그니처 불일치(버전 변경 등) → 원본 그대로 반환(해당 기능만 비활성) + 로그.
            MISSING.add(id);
            CoreLog.error("HOOK MISSING: " + targetMethod + " " + targetDesc
                + " not found; feature disabled (bytecode unchanged)", null);
            return input;
        }
        INJECTED.add(id);
        return cw.toByteArray();
    }

    private static String simpleName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        return slash < 0 ? internalName : internalName.substring(slash + 1);
    }
}
