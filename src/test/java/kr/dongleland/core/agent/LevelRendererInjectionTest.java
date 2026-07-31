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
 * 아이템 광선(H23) 검증. 대상 {@code LevelRenderer.submitEntities} 는 <b>private</b> 이고
 * 월드 렌더 경로라, 시그니처가 바뀌면 게임에서 조용히 광선만 사라진다 — 여기서 먼저 깨져야 한다.
 *
 * <p>재사용하는 바닐라 빔 API({@code BeaconRenderer.submitBeaconBeam})가 그대로 있는지도
 * 같이 확인한다. 우리 지오메트리를 만들지 않는다는 것이 이 기능의 셰이더 호환 근거다.
 */
class LevelRendererInjectionTest {

    private static final String LEVEL_RENDERER = "net/minecraft/client/renderer/LevelRenderer";
    private static final String BEACON_RENDERER = "net/minecraft/client/renderer/blockentity/BeaconRenderer";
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

    /** 지정한 시그니처의 public static 메서드가 있는가. */
    private static boolean hasStaticMethod(byte[] cls, String name, String desc) {
        boolean[] found = {false};
        new ClassReader(cls).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String sig, String[] ex) {
                if (n.equals(name) && d.equals(desc)
                    && (access & Opcodes.ACC_STATIC) != 0 && (access & Opcodes.ACC_PUBLIC) != 0) {
                    found[0] = true;
                }
                return null;
            }
        }, 0);
        return found[0];
    }

    @Test
    @DisplayName("LevelRenderer.submitEntities 에 H23 이 주입된다 (엔티티 제출 직후)")
    void submitEntitiesGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, LEVEL_RENDERER, null, null, read(LEVEL_RENDERER));
        assertTrue(out != null && callsHook(out, "submitEntities", "onSubmitEntities"),
            "submitEntities 에 훅이 없다 — 시그니처가 바뀌었는지 확인할 것");
    }

    @Test
    @DisplayName("바닐라 신호기 빔 API 가 그대로 있다 — 우리 지오메트리를 만들지 않는 근거")
    void vanillaBeamApiIsStillThere() throws Exception {
        byte[] beacon = read(BEACON_RENDERER);
        assertTrue(hasStaticMethod(beacon, "submitBeaconBeam",
                "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                    + "Lnet/minecraft/resources/Identifier;FFIIIFF)V"),
            "BeaconRenderer.submitBeaconBeam 시그니처가 바뀌었다");
    }

    @Test
    @DisplayName("주입된 LevelRenderer 바이트코드가 검증기를 통과한다")
    void injectedLevelRendererVerifies() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, LEVEL_RENDERER, null, null, read(LEVEL_RENDERER));
        CheckClassAdapter.verify(new ClassReader(out), false,
            new java.io.PrintWriter(java.io.OutputStream.nullOutputStream()));
    }
}
