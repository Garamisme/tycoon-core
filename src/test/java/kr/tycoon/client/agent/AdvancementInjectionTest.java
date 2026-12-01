package kr.tycoon.client.agent;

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
 * 발전과제 자세히 보기(H30~H35) 검증. 셋 중 하나만 빠져도 패널이 조용히 안 뜬다 —
 * H30(진행도 받기)이 빠지면 데이터가 없고, H31·H32 가 빠지면 띄울 자리가 없다.
 */
class AdvancementInjectionTest {

    private static final String WIDGET = "net/minecraft/client/gui/screens/advancements/AdvancementWidget";
    private static final String SCREEN = "net/minecraft/client/gui/screens/advancements/AdvancementsScreen";
    private static final String JAR = "minecraft/client-26.1.jar";

    private static byte[] read(String internalName) throws Exception {
        File jar = new File(JAR);
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + JAR);
        try (ZipFile zf = new ZipFile(jar)) {
            ZipEntry e = zf.getEntry(internalName + ".class");
            Assumptions.assumeTrue(e != null, internalName + " 없음");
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

    private static void verifies(byte[] out) {
        CheckClassAdapter.verify(new ClassReader(out), false,
            new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }

    @Test
    @DisplayName("AdvancementWidget 에 H30(setProgress)·H31(extractHover)·H33(생성자) 이 주입된다")
    void widgetGetsHooks() throws Exception {
        byte[] out = new CoreTransformer().transform(null, WIDGET, null, null, read(WIDGET));
        assertTrue(out != null && callsHook(out, "setProgress", "onAdvancementProgress"), "setProgress 훅 없음");
        assertTrue(callsHook(out, "extractHover", "onAdvancementHover"), "extractHover 훅 없음");
        assertTrue(callsHook(out, "<init>", "onAdvancementWidget"), "생성자 훅 없음");
        verifies(out);
    }

    @Test
    @DisplayName("AdvancementsScreen 에 H32(렌더)·H34(누름)·H35(뗌) 이 주입된다")
    void screenGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, SCREEN, null, null, read(SCREEN));
        assertTrue(out != null && callsHook(out, "extractRenderState", "onAdvancementsScreen"), "화면 훅 없음");
        assertTrue(callsHook(out, "mouseClicked", "onAdvancementsClick"), "mouseClicked 훅 없음");
        assertTrue(callsHook(out, "mouseReleased", "onAdvancementsRelease"), "mouseReleased 훅 없음");
        assertTrue(callsHook(out, "<init>", "onAdvancementsScreenCreate"), "생성자 훅 없음(돌아갈 화면을 잃는다)");
        verifies(out);
    }
}
