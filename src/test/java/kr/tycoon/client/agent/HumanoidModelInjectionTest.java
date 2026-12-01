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
 * 이모트 포즈(H37) 검증. {@code HumanoidModel.setupAnim} 은 플레이어·갑옷 모델이 공통으로 타는
 * 지점이라, 시그니처가 바뀌면 이모트만 조용히 안 보인다 — 여기서 먼저 깨져야 한다.
 */
class HumanoidModelInjectionTest {

    private static final String HUMANOID_MODEL = "net/minecraft/client/model/HumanoidModel";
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
    @DisplayName("HumanoidModel.setupAnim 에 H37 이 주입되고 검증기를 통과한다")
    void setupAnimGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, HUMANOID_MODEL, null, null, read(HUMANOID_MODEL));
        assertTrue(out != null && callsHook(out, "setupAnim", "onHumanoidPose"),
            "setupAnim 에 훅이 없다 — 시그니처가 바뀌었는지 확인할 것");
        CheckClassAdapter.verify(new ClassReader(out), false,
            new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }
}
