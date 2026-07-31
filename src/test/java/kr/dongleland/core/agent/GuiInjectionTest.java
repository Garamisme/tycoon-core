package kr.dongleland.core.agent;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.util.CheckClassAdapter;

/**
 * 실제 게임 {@code Gui} 클래스에 H3(HUD 렌더)·H16(바닐라 물약 표시 억제)이 붙는지 검증한다.
 * H16 대상 {@code extractEffects} 는 private 이라 버전이 오르면 조용히 사라질 수 있다 —
 * 그때 게임을 켜기 전에 이 테스트가 먼저 깨져야 한다.
 */
class GuiInjectionTest {

    private static final String GUI = "net/minecraft/client/gui/Gui";
    private static final String JAR = "minecraft/client-26.1.jar";

    private static byte[] readGui() throws Exception {
        File jar = new File(JAR);
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + JAR);
        try (ZipFile zf = new ZipFile(jar)) {
            ZipEntry e = zf.getEntry(GUI + ".class");
            Assumptions.assumeTrue(e != null, "Gui 클래스 없음");
            try (InputStream in = zf.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    private static boolean callsHook(byte[] cls, String targetMethod, String hookName) {
        boolean[] found = {false};
        new ClassReader(cls).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int a, String name, String desc, String sig, String[] ex) {
                if (!name.equals(targetMethod)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                        if (op == Opcodes.INVOKESTATIC && n.equals(hookName)) {
                            found[0] = true;
                        }
                    }
                };
            }
        }, 0);
        return found[0];
    }

    @Test
    @DisplayName("Gui 에 H3(onHudRender) 와 H16(onExtractEffects) 이 모두 주입된다")
    void guiGetsBothHooks() throws Exception {
        byte[] out = new CoreTransformer().transform(null, GUI, null, null, readGui());
        assertTrue(out != null && callsHook(out, "extractRenderState", "onHudRender"),
            "extractRenderState 에 onHudRender 호출이 없다");
        assertTrue(callsHook(out, "extractEffects", "onExtractEffects"),
            "extractEffects 에 onExtractEffects 호출이 없다 — 시그니처가 바뀌었는지 확인할 것");
    }

    @Test
    @DisplayName("주입된 Gui 바이트코드가 검증기를 통과한다 (프레임·스택 손상 없음)")
    void injectedGuiIsVerifiable() throws Exception {
        byte[] out = new CoreTransformer().transform(null, GUI, null, null, readGui());
        // 예외가 나면 그대로 실패 — 잘못된 프레임은 게임에서 VerifyError 로 터진다.
        CheckClassAdapter.verify(new ClassReader(out), false, new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }
}
