package kr.dongleland.core.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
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
 * <p>Phase 2에서는 H1(KeyboardHandler.keyPress)만 활성화한다. 나머지 훅은 각 Phase에서 추가.
 */
public final class CoreTransformer implements ClassFileTransformer {

    // H1
    private static final String KEYBOARD_HANDLER = "net/minecraft/client/KeyboardHandler";
    private static final String KEYPRESS_NAME = "keyPress";
    private static final String KEYPRESS_DESC = "(JILnet/minecraft/client/input/KeyEvent;)V";
    private static final String HOOKS = "kr/dongleland/core/Hooks";

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
        // 전 클래스 통과 비용 최소화: 화이트리스트 불일치 시 즉시 null.
        if (className == null || !className.equals(KEYBOARD_HANDLER)) {
            return null;
        }
        try {
            byte[] out = injectHeadIntercept(classfileBuffer, KEYPRESS_NAME, KEYPRESS_DESC, HOOKS, "onKeyPress");
            CoreLog.info("transformed " + KEYBOARD_HANDLER + "." + KEYPRESS_NAME + " [H1]");
            return out;
        } catch (Throwable t) {
            CoreLog.error("transform failed for " + className + ", returning original bytes", t);
            return null; // 원본 바이트 그대로
        }
    }

    /**
     * {@code (J, I, L<ref>;)V} 형태의 인스턴스 메서드 HEAD에 가로채기 훅을 삽입한다.
     *
     * <pre>
     *   INVOKESTATIC hookOwner.hookName (J I L&lt;ref&gt;;)Z   // (window, action, event)
     *   IFEQ cont                                              // false → 바닐라 계속
     *   RETURN                                                 // true  → 소비(원본 스킵)
     * cont:                                                    // 원본 메서드 시작
     * </pre>
     *
     * <p>새 분기 타겟 {@code cont} 는 메서드 진입 상태와 동일하므로 {@code F_SAME} 스택맵 프레임을
     * 수동으로 삽입한다. COMPUTE_MAXS만 사용(COMPUTE_FRAMES는 부트스트랩 중 클래스 로딩 유발로 금지).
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
        String refType = args[2].getInternalName();
        String hookDesc = "(JIL" + refType + ";)Z";

        ClassReader cr = new ClassReader(input);
        ClassWriter cw = new ClassWriter(cr, ClassWriter.COMPUTE_MAXS);
        ClassVisitor cv = new ClassVisitor(Opcodes.ASM9, cw) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                             String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, descriptor, signature, exceptions);
                if (name.equals(targetMethod) && descriptor.equals(targetDesc)) {
                    return new HeadInterceptor(mv, hookOwner, hookName, hookDesc);
                }
                return mv;
            }
        };
        cr.accept(cv, 0); // 원본 프레임 유지 (SKIP/EXPAND 하지 않음)
        return cw.toByteArray();
    }

    /** 인스턴스 메서드 슬롯: 0=this, 1..2=long, 3=int, 4=ref. */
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
}
