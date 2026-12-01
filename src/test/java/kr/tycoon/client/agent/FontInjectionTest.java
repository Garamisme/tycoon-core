package kr.tycoon.client.agent;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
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
 * H24 — 글꼴 크기(ttf {@code size})를 생성자 인자에서 갈아끼운다.
 *
 * <p>생성자에 인자 재작성을 거는 건 이 훅이 처음이다. 레코드 생성자는 검증기가 까다로우므로
 * <b>실제 게임 클래스</b>로 주입한 뒤 {@code CheckClassAdapter} 로 프레임까지 검사한다.
 * 마인크래프트 버전이 올라 생성자 시그니처가 바뀌면 이 테스트가 먼저 깨져야 한다.
 */
class FontInjectionTest {

    private static final String TTF_DEF =
        "net/minecraft/client/gui/font/providers/TrueTypeGlyphProviderDefinition";
    private static final String JAR = "minecraft/client-26.1.jar";

    private static byte[] readTarget() throws Exception {
        File jar = new File(JAR);
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + JAR);
        try (ZipFile zf = new ZipFile(jar)) {
            ZipEntry e = zf.getEntry(TTF_DEF + ".class");
            Assumptions.assumeTrue(e != null, "TrueTypeGlyphProviderDefinition 클래스 없음");
            try (InputStream in = zf.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    private static boolean ctorCallsHook(byte[] cls, String hookName) {
        boolean[] found = {false};
        new ClassReader(cls).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int a, String name, String desc, String sig, String[] ex) {
                if (!name.equals("<init>")) {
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
    @DisplayName("ttf 정의 생성자에 H24(fontSize) 가 주입된다")
    void constructorGetsFontSizeHook() throws Exception {
        byte[] out = new CoreTransformer().transform(null, TTF_DEF, null, null, readTarget());
        assertTrue(out != null && ctorCallsHook(out, "fontSize"),
            "생성자에 fontSize 호출이 없다 — 시그니처가 바뀌었는지 확인할 것");
    }

    /**
     * 문맥 인자를 같이 넘기는 인자 재작성은 H24 가 처음 쓰는 바이트코드 경로다.
     * 실제 게임 클래스는 테스트 JVM 에 없어(compileOnly) 데이터플로 검증을 못 돌리므로,
     * 이 경로 자체는 <b>합성 대상</b>으로 검증 + 실행까지 확인한다.
     */
    @Test
    @DisplayName("문맥 인자 동반 재작성: 검증 통과 + 실제로 다른 인자를 보고 값을 바꾼다")
    void argRewriteWithExtraArg() throws Exception {
        byte[] original;
        try (InputStream in = getClass().getResourceAsStream(
                "/kr/tycoon/client/testsupport/SyntheticTarget.class")) {
            original = in.readAllBytes();
        }
        // syn(long, int, Object): 슬롯 1~2=long, 3=int, 4=Object.
        // int(슬롯3)를 재작성하면서 Object(슬롯4)를 문맥으로 넘긴다.
        byte[] out = CoreTransformer.injectArgRewrite(original, "syn", "(JILjava/lang/Object;)V",
            java.util.List.of(new CoreTransformer.ArgRewrite(
                3, org.objectweb.asm.Type.INT_TYPE,
                "kr/tycoon/client/testsupport/TestHook", "transformIntWith",
                java.util.List.of(new CoreTransformer.ArgLoad(Opcodes.ALOAD, 4)),
                "Ljava/lang/Object;")));

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(out), false, new PrintWriter(sw));
        assertTrue(sw.toString().trim().isEmpty(), "검증 실패:\n" + sw);

        Class<?> c = new java.lang.ClassLoader(getClass().getClassLoader()) {
            Class<?> define(byte[] b) {
                return defineClass("kr.tycoon.client.testsupport.SyntheticTarget", b, 0, b.length);
            }
        }.define(out);
        Object instance = c.getDeclaredConstructor().newInstance();
        // action=2, event=null → 2회 반복(재작성 없음)
        c.getMethod("syn", long.class, int.class, Object.class).invoke(instance, 0L, 2, null);
        assertTrue("01".equals(c.getField("trace").get(instance)), "문맥 null 이면 원래 값이어야 한다");
        // action=2, event!=null → 문맥이 있으니 4회 반복
        Object second = c.getDeclaredConstructor().newInstance();
        c.getMethod("syn", long.class, int.class, Object.class).invoke(second, 0L, 2, "ctx");
        assertTrue("0123x".equals(c.getField("trace").get(second)),
            "문맥을 보고 값을 바꾸지 못했다: " + c.getField("trace").get(second));
    }
}
