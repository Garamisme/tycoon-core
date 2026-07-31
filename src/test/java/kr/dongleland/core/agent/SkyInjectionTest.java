package kr.dongleland.core.agent;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 사용자 지정 시간(H19 구간 · H20 시계) 검증.
 *
 * <p>구간을 {@code GameRenderer.extract} 로 잡은 이유: 하늘·라이트맵·안개 render state 가 전부
 * 거기서 만들어진다. 하늘 렌더러만 감쌌을 때는 <b>안개(=눈에 보이는 하늘 색)가 빠져</b>
 * 땅만 밝아지고 하늘은 밤 그대로였다.
 */
class SkyInjectionTest {

    private static final String GAME_RENDERER = "net/minecraft/client/renderer/GameRenderer";
    private static final String CLOCK = "net/minecraft/client/ClientClockManager";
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
                if (targetMethod != null && !name.equals(targetMethod)) {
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
    @DisplayName("GameRenderer.extract 가 시간 구간으로 감싸진다 (하늘·라이트맵·안개 전부 포함)")
    void extractPhaseIsWrapped() throws Exception {
        byte[] out = new CoreTransformer().transform(null, GAME_RENDERER, null, null, read(GAME_RENDERER));
        assertTrue(out != null && callsHook(out, "extract", "onExtractBegin"), "구간 시작 훅 없음");
        assertTrue(callsHook(out, "extract", "onExtractEnd"), "구간 종료 훅 없음");
        // 프레임 끝 훅은 그대로 render 에 (스크린샷 + 깃발 안전 해제).
        assertTrue(callsHook(out, "render", "onFrameEnd"), "H10 훅 없음");
    }

    @Test
    @DisplayName("ClientClockManager.getTotalTicks 에 H20 이 주입된다")
    void clockGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, CLOCK, null, null, read(CLOCK));
        assertTrue(out != null && callsHook(out, "getTotalTicks", "skyClockTime"), "시계 훅 없음");
    }

    @Test
    @DisplayName("시계 변조는 ClientClockManager 에만 붙는다 — 서버 시간·게임 로직 불변의 근거")
    void clockHookIsNotAppliedElsewhere() throws Exception {
        byte[] out = new CoreTransformer().transform(null, GAME_RENDERER, null, null, read(GAME_RENDERER));
        assertFalse(callsHook(out, null, "skyClockTime"), "렌더러에 시계 훅이 직접 붙었다");
    }

    @Test
    @DisplayName("주입된 GameRenderer·ClientClockManager 바이트코드가 검증기를 통과한다")
    void injectedClassesVerify() throws Exception {
        var w = new java.io.PrintWriter(java.io.OutputStream.nullOutputStream());
        CheckClassAdapter.verify(new ClassReader(
            new CoreTransformer().transform(null, GAME_RENDERER, null, null, read(GAME_RENDERER))), false, w);
        CheckClassAdapter.verify(new ClassReader(
            new CoreTransformer().transform(null, CLOCK, null, null, read(CLOCK))), false, w);
    }
}
