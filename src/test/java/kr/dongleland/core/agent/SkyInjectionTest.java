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
 * 사용자 지정 시간(H19·H20) 검증. 이 기능의 절대 조건은 <b>광원 레벨 불변</b>이라,
 * 라이트맵 쪽 클래스에 우리 시간 훅이 <b>붙지 않았다는 것</b>까지 같이 확인한다.
 */
class SkyInjectionTest {

    private static final String SKY = "net/minecraft/client/renderer/SkyRenderer";
    private static final String CLOCK = "net/minecraft/client/ClientClockManager";
    private static final String LIGHTMAP = "net/minecraft/client/renderer/LightmapRenderStateExtractor";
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
    @DisplayName("SkyRenderer.extractRenderState 에 구간 표시 훅(H19)이 앞뒤로 주입된다")
    void skyRendererGetsBeginAndEnd() throws Exception {
        byte[] out = new CoreTransformer().transform(null, SKY, null, null, read(SKY));
        assertTrue(out != null && callsHook(out, "extractRenderState", "onSkyExtractBegin"), "HEAD 훅 없음");
        assertTrue(callsHook(out, "extractRenderState", "onSkyExtractEnd"), "TAIL 훅 없음");
    }

    @Test
    @DisplayName("ClientClockManager.getTotalTicks 에 H20 이 주입된다")
    void clockGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, CLOCK, null, null, read(CLOCK));
        assertTrue(out != null && callsHook(out, "getTotalTicks", "skyClockTime"), "시계 훅 없음");
    }

    @Test
    @DisplayName("라이트맵 추출기도 시간 구간에 들어간다 — 화면이 그 시간대처럼 보이는 근거")
    void lightmapJoinsTimeWindow() throws Exception {
        byte[] out = new CoreTransformer().transform(null, LIGHTMAP, null, null, read(LIGHTMAP));
        assertTrue(callsHook(out, "extract", "onLightmapExtractBegin"), "구간 시작 훅 없음");
        assertTrue(callsHook(out, "extract", "onLightmapExtract"), "구간 종료(H12) 훅 없음");
        // 시계 변조 자체는 ClientClockManager 에만 붙는다 — 라이트맵이 직접 시계를 읽지는 않는다.
        assertFalse(callsHook(out, null, "skyClockTime"), "라이트맵에 시계 훅이 직접 붙었다");
    }

    @Test
    @DisplayName("주입된 SkyRenderer·ClientClockManager 바이트코드가 검증기를 통과한다")
    void injectedClassesVerify() throws Exception {
        var w = new java.io.PrintWriter(java.io.OutputStream.nullOutputStream());
        CheckClassAdapter.verify(new ClassReader(
            new CoreTransformer().transform(null, SKY, null, null, read(SKY))), false, w);
        CheckClassAdapter.verify(new ClassReader(
            new CoreTransformer().transform(null, CLOCK, null, null, read(CLOCK))), false, w);
    }
}
