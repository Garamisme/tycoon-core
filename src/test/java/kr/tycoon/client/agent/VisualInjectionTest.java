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
 * 어둠 효과 제거(H25)·인챈트 색상(H26) 검증. 둘 다 시그니처가 바뀌면 기능만 조용히 사라진다.
 * H26 은 정적 메서드 + 인자 2개(Holder, int) 전달이라 스택·슬롯 실수가 검증기에서 먼저 드러난다.
 */
class VisualInjectionTest {

    private static final String MOB_EFFECT_FOG = "net/minecraft/client/renderer/fog/environment/MobEffectFogEnvironment";
    private static final String ENCHANTMENT = "net/minecraft/world/item/enchantment/Enchantment";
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
    @DisplayName("MobEffectFogEnvironment.isApplicable 에 H25 가 주입된다")
    void fogGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, MOB_EFFECT_FOG, null, null, read(MOB_EFFECT_FOG));
        assertTrue(out != null && callsHook(out, "isApplicable", "fogApplicable"), "isApplicable 에 훅이 없다");
        verifies(out);
    }

    @Test
    @DisplayName("Enchantment.getFullname 에 H26 이 주입된다")
    void enchantGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, ENCHANTMENT, null, null, read(ENCHANTMENT));
        assertTrue(out != null && callsHook(out, "getFullname", "enchantName"), "getFullname 에 훅이 없다");
        verifies(out);
    }
}
