package kr.dongleland.core.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import kr.dongleland.core.testsupport.TestHook;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.CheckClassAdapter;

class CoreTransformerTest {

    private static final String SYN_NAME = "kr.dongleland.core.testsupport.SyntheticTarget";
    private static final String SYN_INTERNAL = "kr/dongleland/core/testsupport/SyntheticTarget";
    private static final String HOOK_INTERNAL = "kr/dongleland/core/testsupport/TestHook";

    // ---- 합성 대상: 프레임 정합성(CheckClassAdapter) + 실제 로드/호출로 소비/통과 검증 ----

    @Test
    void injectedBytecodePassesVerifier() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectHeadIntercept(
            original, "syn", "(JILjava/lang/Object;)V", HOOK_INTERNAL, "hook");

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);
    }

    @Test
    void hookFalseRunsOriginalBody() throws Exception {
        Class<?> c = defineTransformedSynthetic();
        Object instance = c.getDeclaredConstructor().newInstance();
        Method syn = c.getMethod("syn", long.class, int.class, Object.class);
        Field trace = c.getField("trace");

        TestHook.consume = false;
        TestHook.lastAction = -999;
        syn.invoke(instance, 0L, 3, "y");

        assertEquals(3, TestHook.lastAction, "hook must receive the real action arg");
        assertEquals("012x", trace.get(instance), "original body must run when hook returns false");
    }

    @Test
    void hookTrueConsumesAndSkipsBody() throws Exception {
        Class<?> c = defineTransformedSynthetic();
        Object instance = c.getDeclaredConstructor().newInstance();
        Method syn = c.getMethod("syn", long.class, int.class, Object.class);
        Field trace = c.getField("trace");

        TestHook.consume = true;
        TestHook.lastAction = -999;
        syn.invoke(instance, 0L, 3, "y");

        assertEquals(3, TestHook.lastAction, "hook must still be called");
        assertEquals("", trace.get(instance), "original body must be skipped when hook returns true");
    }

    private Class<?> defineTransformedSynthetic() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectHeadIntercept(
            original, "syn", "(JILjava/lang/Object;)V", HOOK_INTERNAL, "hook");
        SingleClassLoader loader =
            new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        return loader.loadClass(SYN_NAME);
    }

    // ---- TAIL 삽입(H2/H3 형태): 프레임 문제 없고, 원본 실행 후 훅이 호출됨 ----

    @Test
    void tailInjectionVerifiesAndRunsAfterBody() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectTailCall(
            original, "syn", "(JILjava/lang/Object;)V", HOOK_INTERNAL, "tailHook", "()V", java.util.List.of());

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);

        SingleClassLoader loader = new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        Class<?> c = loader.loadClass(SYN_NAME);
        Object instance = c.getDeclaredConstructor().newInstance();
        Method syn = c.getMethod("syn", long.class, int.class, Object.class);
        Field trace = c.getField("trace");

        TestHook.tailCount = 0;
        syn.invoke(instance, 0L, 2, "y");

        assertEquals("01x", trace.get(instance), "original body must run");
        assertEquals(1, TestHook.tailCount, "tail hook must fire once on return");
    }

    @Test
    void realMinecraftTickGetsTailHook() throws Exception {
        assertRealTransform("net/minecraft/client/Minecraft", "onClientTick");
    }

    @Test
    void realGuiExtractRenderStateGetsTailHook() throws Exception {
        assertRealTransform("net/minecraft/client/gui/Gui", "onHudRender");
    }

    // ---- H4 반환값 변조: 프레임 무결 + 실제 반환값이 훅으로 교체됨 ----

    @Test
    void returnTransformVerifiesAndReplacesValue() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectReturnTransform(
            original, "f", "(F)F", HOOK_INTERNAL, "transformFloat");

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);

        SingleClassLoader loader = new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        Class<?> c = loader.loadClass(SYN_NAME);
        Object instance = c.getDeclaredConstructor().newInstance();
        Method f = c.getMethod("f", float.class);
        float result = (float) f.invoke(instance, 5.0f);
        // 원본 f(5)=7, transformFloat 로 *2 -> 14
        assertEquals(14.0f, result, 0.0001f);
    }

    @Test
    void realCameraCalculateFovGetsReturnTransform() throws Exception {
        assertRealTransform("net/minecraft/client/Camera", "modifyFov");
    }

    @Test
    void realMouseHandlerOnScrollGetsHeadIntercept() throws Exception {
        assertRealTransform("net/minecraft/client/MouseHandler", "onScroll");
    }

    @Test
    void realMouseHandlerOnButtonGetsHeadIntercept() throws Exception {
        assertRealTransform("net/minecraft/client/MouseHandler", "onMouseButton");
    }

    // ---- H5 인자 재작성 + H6 head-intercept-with-self ----

    @Test
    void argRewriteVerifiesAndReplacesArg() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectArgRewrite(original, "f", "(F)F",
            java.util.List.of(new CoreTransformer.ArgRewrite(
                1, org.objectweb.asm.Type.FLOAT_TYPE, HOOK_INTERNAL, "transformFloat")));

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);

        SingleClassLoader loader = new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        Class<?> c = loader.loadClass(SYN_NAME);
        Object instance = c.getDeclaredConstructor().newInstance();
        Method f = c.getMethod("f", float.class);
        // arg 5 -> transformFloat *2 -> 10; f(x)=x+2 -> 12
        assertEquals(12.0f, (float) f.invoke(instance, 5.0f), 0.0001f);
    }

    @Test
    void headInterceptWithSelfVerifiesAndPassesSelf() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        // self 타입을 java/lang/Object로 넘겨 자식 로더 재정의로 인한 로더 제약을 피한다.
        byte[] transformed = CoreTransformer.injectHeadInterceptWithSelf(
            original, "syn", "(JILjava/lang/Object;)V", HOOK_INTERNAL, "selfHook", "java/lang/Object");

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);

        SingleClassLoader loader = new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        Class<?> c = loader.loadClass(SYN_NAME);
        Object instance = c.getDeclaredConstructor().newInstance();
        Method syn = c.getMethod("syn", long.class, int.class, Object.class);
        Field trace = c.getField("trace");

        TestHook.selfSeen = false;
        TestHook.consume = true;
        syn.invoke(instance, 0L, 3, "y");

        assertTrue(TestHook.selfSeen, "self (instance) must be passed to the hook");
        assertEquals("", trace.get(instance), "consume -> body skipped");
    }

    @Test
    void realCameraGetsPhotoArgRewrite() throws Exception {
        assertRealTransform("net/minecraft/client/Camera", "photoYaw");
    }

    @Test
    void realMouseHandlerTurnPlayerGetsIntercept() throws Exception {
        assertRealTransform("net/minecraft/client/MouseHandler", "onTurnPlayer");
    }

    // ---- H8 tail-with-self ----

    @Test
    void tailWithSelfVerifiesAndRunsAfterBody() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] transformed = CoreTransformer.injectTailCallWithSelf(
            original, "syn", "(JILjava/lang/Object;)V", HOOK_INTERNAL, "tailSelfHook", "java/lang/Object");

        StringWriter sw = new StringWriter();
        CheckClassAdapter.verify(new ClassReader(transformed), false, new PrintWriter(sw));
        assertEquals("", sw.toString().trim(), "bytecode verification errors:\n" + sw);

        SingleClassLoader loader = new SingleClassLoader(getClass().getClassLoader(), SYN_NAME, transformed);
        Class<?> c = loader.loadClass(SYN_NAME);
        Object instance = c.getDeclaredConstructor().newInstance();
        Method syn = c.getMethod("syn", long.class, int.class, Object.class);
        Field trace = c.getField("trace");

        TestHook.tailSelfSeen = false;
        syn.invoke(instance, 0L, 2, "y");

        assertTrue(TestHook.tailSelfSeen, "self passed to tail hook");
        assertEquals("01x", trace.get(instance), "original body runs, tail after");
    }

    @Test
    void realKeyboardInputTickGetsTailWithSelf() throws Exception {
        assertRealTransform("net/minecraft/client/player/KeyboardInput", "onMovementInput");
    }

    @Test
    void realGameRendererRenderGetsFrameEndHook() throws Exception {
        assertRealTransform("net/minecraft/client/renderer/GameRenderer", "onFrameEnd");
    }

    @Test
    void realChatComponentAddMessageGetsTailHook() throws Exception {
        assertRealTransform("net/minecraft/client/gui/components/ChatComponent", "onChatMessage");
    }

    // ---- R1: 시그니처 불일치 시 원본 바이트 그대로(기능만 비활성) ----

    @Test
    void missingTargetMethodLeavesBytecodeUnchanged() throws Exception {
        byte[] original = readResource("/" + SYN_INTERNAL + ".class");
        byte[] out = CoreTransformer.injectHeadIntercept(
            original, "nonexistentMethod", "()V", HOOK_INTERNAL, "hook");
        assertSame(original, out, "unmatched target must return the original bytes unchanged");
    }

    private void assertRealTransform(String internalName, String expectedHook) throws Exception {
        Path jar = Path.of("minecraft/client-26.1.jar");
        assumeTrue(Files.exists(jar), "client jar not downloaded; run downloadMinecraft");
        byte[] original = readJarEntry(jar, internalName + ".class");
        byte[] transformed = new CoreTransformer().transform(null, internalName, null, null, original);
        assertNotNull(transformed, "transform must not return null for " + internalName);
        new ClassReader(transformed); // 재파싱 가능
        String asText = new String(transformed, StandardCharsets.ISO_8859_1);
        assertTrue(asText.contains("kr/dongleland/core/Hooks"), "Hooks owner must be present");
        assertTrue(asText.contains(expectedHook), expectedHook + " must be in the constant pool");
    }

    // ---- 실물 KeyboardHandler: 변환이 던지지 않고, 재파싱 가능하며, 훅 호출이 삽입됨 ----

    @Test
    void realKeyboardHandlerGetsHookInjected() throws Exception {
        Path jar = Path.of("minecraft/client-26.1.jar");
        assumeTrue(Files.exists(jar), "client jar not downloaded; run downloadMinecraft");

        byte[] original = readJarEntry(jar, "net/minecraft/client/KeyboardHandler.class");
        byte[] transformed = new CoreTransformer().transform(
            null, "net/minecraft/client/KeyboardHandler", null, null, original);

        assertNotNull(transformed, "transform must not return null for the target class");
        new ClassReader(transformed); // 재파싱 가능(구조 정상) — 던지면 실패
        String asText = new String(transformed, StandardCharsets.ISO_8859_1);
        assertTrue(asText.contains("kr/dongleland/core/Hooks"), "Hooks owner must be in the constant pool");
        assertTrue(asText.contains("onKeyPress"), "onKeyPress must be in the constant pool");
    }

    // ---- helpers ----

    private byte[] readResource(String path) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            assertNotNull(in, "test resource missing: " + path);
            return in.readAllBytes();
        }
    }

    private static byte[] readJarEntry(Path jar, String entry) throws Exception {
        try (JarFile jf = new JarFile(jar.toFile())) {
            JarEntry e = jf.getJarEntry(entry);
            assertNotNull(e, "jar entry missing: " + entry);
            try (InputStream in = jf.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    /** 변환된 바이트를 원본과 같은 이름으로 정의하는 로더. 그 외 이름은 부모에 위임. */
    private static final class SingleClassLoader extends ClassLoader {
        private final String name;
        private final byte[] bytes;

        SingleClassLoader(ClassLoader parent, String name, byte[] bytes) {
            super(parent);
            this.name = name;
            this.bytes = bytes;
        }

        @Override
        protected Class<?> loadClass(String n, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(n)) {
                if (n.equals(name)) {
                    Class<?> c = findLoadedClass(n);
                    if (c == null) {
                        c = defineClass(n, bytes, 0, bytes.length);
                    }
                    if (resolve) {
                        resolveClass(c);
                    }
                    return c;
                }
                return super.loadClass(n, resolve);
            }
        }
    }
}
