package kr.tycoon.client.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * <b>버전 드리프트 감시.</b> {@code minecraft/} 에 있는 모든 실물 client jar 에 대해 훅 대상
 * 클래스를 전부 변환해 보고, 시그니처가 안 맞아 빠지는 훅이 하나도 없는지 본다.
 *
 * <p>개별 훅 테스트(ChatInjectionTest 등)는 각 훅의 세부를 보지만 26.1 한 버전만 본다.
 * 이건 반대로 <b>모든 훅 × 모든 지원 버전</b>을 얕게 훑는다 — 마인크래프트가 올라갔을 때
 * "무엇이 조용히 사라졌는가"를 게임을 켜기 전에 알려주는 게 목적이다.
 *
 * <p>jar 는 {@code ./gradlew downloadMinecraft} 가 build.gradle.kts 의 supportedVersions
 * 전부를 받아 둔다. 없는 버전은 건너뛴다.
 */
class VersionDriftTest {

    /** 화이트리스트 = CoreTransformer.transform 의 case 목록. HOOKS.md 표와 같이 움직인다. */
    private static final List<String> HOOK_CLASSES = List.of(
        "net/minecraft/client/KeyboardHandler",
        "net/minecraft/client/Minecraft",
        "net/minecraft/client/Camera",
        "net/minecraft/client/MouseHandler",
        "net/minecraft/client/player/KeyboardInput",
        "net/minecraft/client/renderer/LevelRenderer",
        "net/minecraft/client/renderer/GameRenderer",
        "net/minecraft/client/gui/components/ChatComponent",
        "net/minecraft/client/renderer/LightmapRenderStateExtractor",
        "net/minecraft/client/sounds/SoundEngine",
        "net/minecraft/client/gui/font/providers/TrueTypeGlyphProviderDefinition",
        "net/minecraft/client/renderer/fog/environment/MobEffectFogEnvironment",
        "net/minecraft/world/item/enchantment/Enchantment",
        "net/minecraft/client/renderer/entity/EntityRenderer",
        "net/minecraft/client/model/HumanoidModel",
        "net/minecraft/client/multiplayer/AccountProfileKeyPairManager",
        "net/minecraft/client/User",
        "net/minecraft/client/gui/screens/advancements/AdvancementWidget",
        "net/minecraft/client/gui/screens/advancements/AdvancementsScreen");

    /** HUD 를 그리는 클래스는 버전마다 다르다 — 26.1 은 Gui, 26.2 부터는 Hud. 둘 중 하나만 붙는다. */
    private static final List<String> HUD_CLASSES =
        List.of("net/minecraft/client/gui/Gui", "net/minecraft/client/gui/Hud");

    /** 시각 조회(H20) 도 갈린다 — 26.2 까지 매니저의 getTotalTicks, 26.3 부터 인스턴스의 totalTicks. */
    private static final List<String> CLOCK_CLASSES = List.of(
        "net/minecraft/client/ClientClockManager",
        "net/minecraft/client/ClientClockManager$ClientClockInstance");

    static List<File> gameJars() {
        File[] found = new File("minecraft").listFiles(
            (dir, name) -> name.startsWith("client-") && name.endsWith(".jar"));
        return found == null ? List.of() : List.of(found);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("gameJars")
    void everyHookStillLands(File jar) throws Exception {
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + jar);
        // MISSING 은 정적으로 누적된다(다른 테스트도 쌓는다) → 이 테스트가 새로 늘렸는지만 본다.
        Set<String> before = CoreTransformer.missingHooks();
        CoreTransformer transformer = new CoreTransformer();
        Set<String> injectedHud = new LinkedHashSet<>();
        Set<String> injectedClock = new LinkedHashSet<>();
        List<String> absent = new ArrayList<>();

        try (ZipFile zf = new ZipFile(jar)) {
            for (String cls : HOOK_CLASSES) {
                byte[] in = read(zf, cls);
                if (in == null) {
                    absent.add(cls);
                    continue;
                }
                transformer.transform(null, cls, null, null, in);
            }
            for (String cls : HUD_CLASSES) {
                byte[] in = read(zf, cls);
                if (in != null && transformer.transform(null, cls, null, null, in) != null) {
                    injectedHud.add(cls);
                }
            }
            for (String cls : CLOCK_CLASSES) {
                byte[] in = read(zf, cls);
                if (in != null && transformer.transform(null, cls, null, null, in) != null) {
                    injectedClock.add(cls);
                }
            }
        }

        assertTrue(absent.isEmpty(), jar.getName() + ": 훅 대상 클래스가 사라졌다 " + absent);
        assertEquals(1, injectedHud.size(),
            jar.getName() + ": HUD 훅이 붙은 클래스가 정확히 하나여야 한다 (붙은 곳: " + injectedHud + ")");
        assertEquals(1, injectedClock.size(),
            jar.getName() + ": 시각 훅이 붙은 클래스가 정확히 하나여야 한다 (붙은 곳: " + injectedClock + ")");
        assertEquals(before, CoreTransformer.missingHooks(),
            jar.getName() + ": 시그니처가 바뀐 훅이 있다 — docs/HOOKS.md 부터 갱신할 것");
    }

    /**
     * 우리 class 가 직접 참조하는 게임 멤버가 그 버전 jar 에 <b>시그니처까지</b> 있는가.
     *
     * <p>컴파일 검사({@code -PmcVersion=26.x compileJava})는 소스 호환만 본다. 26.3 의
     * {@code RenderPipelines.GUI_TEXTURED} 처럼 이름은 같고 타입만 옮겨 간 경우 컴파일은 되는데
     * 실행하면 {@code NoSuchFieldError} 가 난다 — 그걸 게임을 켜기 전에 잡는다.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("gameJars")
    void everyGameReferenceLinks(File jar) throws Exception {
        Path classes = Path.of("build/classes/java/main");
        Assumptions.assumeTrue(jar.isFile() && Files.isDirectory(classes), "빌드 산출물·게임 jar 필요");
        Set<String> broken = new TreeSet<>();
        try (ZipFile zf = new ZipFile(jar); var files = Files.walk(classes)) {
            Map<String, ClassInfo> cache = new HashMap<>();
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                for (String[] r : gameReferences(Files.readAllBytes(p))) {
                    if (!r[0].startsWith("[") && !resolves(zf, cache, r[0], r[1], r[2])) {
                        broken.add(r[0] + "." + r[1] + r[2] + " <- " + p.getFileName());
                    }
                }
            }
        }
        assertTrue(broken.isEmpty(), jar.getName() + ": 실행 때 링크가 깨진다 → McCompat 으로 옮길 것\n"
            + String.join("\n", broken));
    }

    private record ClassInfo(String parent, List<String> interfaces, Set<String> members) {
    }

    private static boolean isGame(String owner) {
        return owner.startsWith("net/minecraft/") || owner.startsWith("com/mojang/blaze3d/");
    }

    private static List<String[]> gameReferences(byte[] bytes) {
        List<String[]> out = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private void add(String owner, String name, String desc) {
                        if (isGame(owner)) {
                            out.add(new String[] {owner, name, desc});
                        }
                    }

                    @Override
                    public void visitFieldInsn(int op, String owner, String name, String desc) {
                        add(owner, name, desc);
                    }

                    @Override
                    public void visitMethodInsn(int op, String owner, String name, String desc, boolean itf) {
                        add(owner, name, desc);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... args) {
                        for (Object arg : args) {
                            if (arg instanceof Handle h) {   // Foo::bar 메서드 참조
                                add(h.getOwner(), h.getName(), h.getDesc());
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return out;
    }

    private static boolean resolves(ZipFile zf, Map<String, ClassInfo> cache, String owner, String name, String desc)
        throws Exception {
        if (!isGame(owner)) {
            return inLibraryClass(owner, name);
        }
        ClassInfo info = cache.get(owner);
        if (info == null) {
            byte[] in = read(zf, owner);
            if (in == null) {
                return false;   // 게임 클래스 자체가 사라졌다
            }
            info = classInfo(in);
            cache.put(owner, info);
        }
        if (info.members().contains(name + desc)) {
            return true;
        }
        if (info.parent() != null && resolves(zf, cache, info.parent(), name, desc)) {
            return true;
        }
        for (String itf : info.interfaces()) {
            if (resolves(zf, cache, itf, name, desc)) {
                return true;
            }
        }
        return false;
    }

    /** 게임 밖 부모(Enum·Record·Object 등). JDK 는 이름으로 확인하고, 못 올리는 라이브러리는 믿는다. */
    private static boolean inLibraryClass(String owner, String name) {
        try {
            for (var m : Class.forName(owner.replace('/', '.')).getMethods()) {
                if (m.getName().equals(name)) {
                    return true;
                }
            }
            return false;
        } catch (ClassNotFoundException | LinkageError e) {
            return true;
        }
    }

    private static ClassInfo classInfo(byte[] bytes) {
        Set<String> members = new java.util.HashSet<>();
        String[][] header = new String[2][];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int v, int a, String n, String s, String parent, String[] interfaces) {
                header[0] = new String[] {parent};
                header[1] = interfaces;
            }

            @Override
            public FieldVisitor visitField(int a, String n, String d, String s, Object v) {
                members.add(n + d);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int a, String n, String d, String s, String[] e) {
                members.add(n + d);
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return new ClassInfo(header[0][0], List.of(header[1]), members);
    }

    private static byte[] read(ZipFile zf, String internalName) throws Exception {
        ZipEntry e = zf.getEntry(internalName + ".class");
        if (e == null) {
            return null;
        }
        try (InputStream in = zf.getInputStream(e)) {
            return in.readAllBytes();
        }
    }
}
