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
 * 장시간 실행 토큰 갱신(H28·H29) 검증. 둘 다 실패해도 게임은 멀쩡히 돌고 기능만 조용히 사라지는
 * 종류라(채팅이 막히는 건 하루 이틀 뒤) 여기서 먼저 깨져야 한다.
 */
class AccountInjectionTest {

    private static final String KEY_MANAGER = "net/minecraft/client/multiplayer/AccountProfileKeyPairManager";
    private static final String USER = "net/minecraft/client/User";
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
    @DisplayName("AccountProfileKeyPairManager.fetchProfileKeyPair 에 H28 이 주입된다")
    void keyManagerGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, KEY_MANAGER, null, null, read(KEY_MANAGER));
        assertTrue(out != null && callsHook(out, "fetchProfileKeyPair", "profileKeyApi"),
            "fetchProfileKeyPair 에 훅이 없다 — 시그니처가 바뀌었는지 확인할 것");
        verifies(out);
    }

    @Test
    @DisplayName("User.getAccessToken 에 H29 가 주입된다")
    void userGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, USER, null, null, read(USER));
        assertTrue(out != null && callsHook(out, "getAccessToken", "accessToken"),
            "getAccessToken 에 훅이 없다");
        verifies(out);
    }
}
