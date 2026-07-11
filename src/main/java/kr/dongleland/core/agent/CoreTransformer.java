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

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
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
                    CoreLog.info("transformed " + GUI + ".extractRenderState [H3]");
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
    // H1: HEAD 가로채기 — (J, I, L<ref>;)V 형태 인스턴스 메서드
    // =========================================================================

    /**
     * <pre>
     *   INVOKESTATIC hookOwner.hookName (J I L&lt;ref&gt;;)Z   // (window, action, event)
     *   IFEQ cont                                              // false → 바닐라 계속
     *   RETURN                                                 // true  → 소비(원본 스킵)
     * cont:                                                    // 원본 메서드 시작 (F_SAME)
     * </pre>
     *
     * 새 분기 타겟 {@code cont} 는 메서드 진입 상태와 동일하므로 {@code F_SAME} 프레임을 수동 삽입한다.
     * COMPUTE_MAXS만 사용(COMPUTE_FRAMES는 부트스트랩 중 클래스 로딩을 유발하므로 금지).
     */
    static byte[] injectHeadIntercept(byte[] input, String targetMethod, String targetDesc,
                                      String hookOwner, String hookName) {
        Type[] args = Type.getArgumentTypes(targetDesc);
        if (args.length != 3
            || args[0].getSort() != Type.LONG
            || args[1].getSort() != Type.INT
            || args[2].getSort() != Type.OBJECT) {
            throw new IllegalArgumentException("unexpected target descriptor for head-intercept: " + targetDesc);
        }
        String hookDesc = "(JIL" + args[2].getInternalName() + ";)Z";
        return rewrite(input, targetMethod, targetDesc, mv ->
            new HeadInterceptor(mv, hookOwner, hookName, hookDesc));
    }

    private static final class HeadInterceptor extends MethodVisitor {
        private final String hookOwner;
        private final String hookName;
        private final String hookDesc;

        HeadInterceptor(MethodVisitor mv, String hookOwner, String hookName, String hookDesc) {
            super(Opcodes.ASM9, mv);
            this.hookOwner = hookOwner;
            this.hookName = hookName;
            this.hookDesc = hookDesc;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            mv.visitVarInsn(Opcodes.LLOAD, 1); // window
            mv.visitVarInsn(Opcodes.ILOAD, 3); // action
            mv.visitVarInsn(Opcodes.ALOAD, 4); // event (ref)
            mv.visitMethodInsn(Opcodes.INVOKESTATIC, hookOwner, hookName, hookDesc, false);
            Label cont = new Label();
            mv.visitJumpInsn(Opcodes.IFEQ, cont);
            mv.visitInsn(Opcodes.RETURN);
            mv.visitLabel(cont);
            mv.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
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

    // =========================================================================

    private interface MethodRewriter {
        MethodVisitor wrap(MethodVisitor mv);
    }

    private static byte[] rewrite(byte[] input, String targetMethod, String targetDesc, MethodRewriter rewriter) {
        ClassReader cr = new ClassReader(input);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (name.equals(targetMethod) && descriptor.equals(targetDesc)) {
                    return rewriter.wrap(mv);
                }
                return mv;
            }
        };
        cr.accept(cv, 0); // 원본 프레임 유지 (SKIP/EXPAND 하지 않음)
        return cw.toByteArray();
    }
}
