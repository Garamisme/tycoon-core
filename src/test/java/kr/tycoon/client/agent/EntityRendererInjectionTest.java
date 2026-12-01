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
 * 남은 체력 표시(H27) 검증. {@code EntityRenderer.extractRenderState} 는 모든 엔티티 렌더러가
 * super 로 부르는 공통 지점이라, 시그니처가 바뀌면 체력 줄만 조용히 사라진다 — 여기서 먼저 깨져야 한다.
 */
class EntityRendererInjectionTest {

    private static final String ENTITY_RENDERER = "net/minecraft/client/renderer/entity/EntityRenderer";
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

    @Test
    @DisplayName("EntityRenderer.extractRenderState 에 H27 이 주입되고 검증기를 통과한다")
    void extractRenderStateGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, ENTITY_RENDERER, null, null, read(ENTITY_RENDERER));
        assertTrue(out != null && callsHook(out, "extractRenderState", "onEntityExtract"),
            "extractRenderState 에 훅이 없다 — 시그니처가 바뀌었는지 확인할 것");
        CheckClassAdapter.verify(new ClassReader(out), false,
            new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }
}
