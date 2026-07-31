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
 * 채팅 훅(H11 관찰 · H17 크기 · H18 타임스탬프)이 실제 {@code ChatComponent} 에 붙는지 검증한다.
 * H17 대상 {@code getWidth/getHeight/getScale} 은 <b>private</b> 이라 버전이 오르면 조용히
 * 사라지거나 이름이 바뀔 수 있다 — 게임을 켜기 전에 여기서 먼저 깨져야 한다.
 */
class ChatInjectionTest {

    private static final String CHAT = "net/minecraft/client/gui/components/ChatComponent";
    private static final String JAR = "minecraft/client-26.1.jar";

    private static byte[] readChat() throws Exception {
        File jar = new File(JAR);
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + JAR);
        try (ZipFile zf = new ZipFile(jar)) {
            ZipEntry e = zf.getEntry(CHAT + ".class");
            Assumptions.assumeTrue(e != null, "ChatComponent 클래스 없음");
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
    @DisplayName("크기 계산 3종에 H17 이 주입된다 (채팅창 폭·높이·글자 크기)")
    void geometryGettersGetHooks() throws Exception {
        byte[] out = new CoreTransformer().transform(null, CHAT, null, null, readChat());
        assertTrue(out != null && callsHook(out, "getWidth", "chatWidth"), "getWidth 훅 없음");
        assertTrue(callsHook(out, "getHeight", "chatHeight"), "getHeight 훅 없음");
        assertTrue(callsHook(out, "getScale", "chatScale"), "getScale 훅 없음");
    }

    @Test
    @DisplayName("addMessage 에 H11(관찰)과 H18(타임스탬프)이 함께 주입된다")
    void addMessageGetsBothHooks() throws Exception {
        byte[] out = new CoreTransformer().transform(null, CHAT, null, null, readChat());
        assertTrue(out != null && callsHook(out, "addMessage", "onChatMessage"), "H11 훅 없음");
        assertTrue(callsHook(out, "addMessage", "decorateChatLine"), "H18 훅 없음");
    }

    @Test
    @DisplayName("주입된 ChatComponent 바이트코드가 검증기를 통과한다")
    void injectedChatIsVerifiable() throws Exception {
        byte[] out = new CoreTransformer().transform(null, CHAT, null, null, readChat());
        CheckClassAdapter.verify(new ClassReader(out), false,
            new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }
}
