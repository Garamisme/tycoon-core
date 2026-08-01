package kr.dongleland.core.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.List;
import kr.dongleland.core.CoreLog;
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

    private static final String HOOKS = "kr/dongleland/core/Hooks";

    private static final String KEYBOARD_HANDLER = "net/minecraft/client/KeyboardHandler";
    private static final String MINECRAFT = "net/minecraft/client/Minecraft";
    private static final String GUI = "net/minecraft/client/gui/Gui";
    private static final String GUI_GRAPHICS_EXTRACTOR = "net/minecraft/client/gui/GuiGraphicsExtractor";
    private static final String CAMERA = "net/minecraft/client/Camera";
    private static final String MOUSE_HANDLER = "net/minecraft/client/MouseHandler";
    private static final String KEYBOARD_INPUT = "net/minecraft/client/player/KeyboardInput";
    private static final String GAME_RENDERER = "net/minecraft/client/renderer/GameRenderer";
    private static final String CHAT_COMPONENT = "net/minecraft/client/gui/components/ChatComponent";
    private static final String LIGHTMAP_EXTRACTOR = "net/minecraft/client/renderer/LightmapRenderStateExtractor";
    private static final String SKY_RENDERER = "net/minecraft/client/renderer/SkyRenderer";
    private static final String CLIENT_CLOCK = "net/minecraft/client/ClientClockManager";
    private static final String LEVEL_RENDERER = "net/minecraft/client/renderer/LevelRenderer";
    private static final String SOUND_ENGINE = "net/minecraft/client/sounds/SoundEngine";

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
                case GUI -> {
                    byte[] out = injectTailCall(classfileBuffer, "extractRenderState",
                        "(L" + GUI_GRAPHICS_EXTRACTOR + ";Lnet/minecraft/client/DeltaTracker;)V",
                        HOOKS, "onHudRender", "(L" + GUI_GRAPHICS_EXTRACTOR + ";)V",
                        List.of(new ArgLoad(Opcodes.ALOAD, 1)));
                    // H16: extractEffects HEAD 가로채기 — 우리 물약 효과 HUD가 켜져 있으면
                    // 바닐라 물약 아이콘을 소비해 같은 정보가 두 군데 나오지 않게 한다.
                    out = injectHeadIntercept(out, "extractEffects",
                        "(L" + GUI_GRAPHICS_EXTRACTOR + ";Lnet/minecraft/client/DeltaTracker;)V",
                        HOOKS, "onExtractEffects");
                    CoreLog.info("transformed " + GUI + ".extractRenderState[H3] + extractEffects[H16]");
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
                case CLIENT_CLOCK -> {
                    // H20: 하늘 렌더 중에만 시각을 갈아끼운다. 그 밖에서는 서버 시간 그대로.
                    byte[] out = injectReturnTransform(classfileBuffer, "getTotalTicks",
                        "(Lnet/minecraft/core/Holder;)J", HOOKS, "skyClockTime");
                    CoreLog.info("transformed " + CLIENT_CLOCK + ".getTotalTicks [H20]");
                    return out;
                }
                case GAME_RENDERER -> {
                    // H10: render TAIL — 프레임 끝(스크린샷 캡처 지점).
                    byte[] out = injectTailCall(classfileBuffer, "render",
                        "(Lnet/minecraft/client/DeltaTracker;Z)V", HOOKS, "onFrameEnd", "()V", List.of());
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
    //     위로 추가 인자 1개를 로드해 훅(T, extra)T 로 교체한다. 분기 없음 → 프레임 문제 없음.
    // =========================================================================

    static byte[] injectReturnTransformWithArg(byte[] input, String targetMethod, String targetDesc,
                                               String hookOwner, String hookName, String hookDesc, ArgLoad extra) {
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
        private final ArgLoad extra;

        ReturnTransformerWithArg(MethodVisitor mv, String hookOwner, String hookName, String hookDesc,
                                 int returnOpcode, ArgLoad extra) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
            this.returnOpcode = returnOpcode;
            this.extra = extra;
        }

        @Override
        public void visitInsn(int opcode) {
            if (opcode == returnOpcode) { // [retVal] → [retVal, extra] → 훅 → [retVal']
                mv.visitVarInsn(extra.opcode(), extra.slot());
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
    record ArgRewrite(int slot, Type type, String hookOwner, String hookName) {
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
                mv.visitMethodInsn(Opcodes.INVOKESTATIC, r.hookOwner(), r.hookName(), "(" + d + ")" + d, false);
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
