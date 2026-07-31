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

/**
 * 실제 게임 클래스에 사운드 훅이 붙는지 검증한다.
 *
 * <p>배경: H13 은 {@code calculateVolume(SoundInstance)} 반환을 변조하는데, 26.1 의
 * {@code play(SoundInstance)} 는 그 오버로드를 <b>호출하지 않아</b>(다른 오버로드를 쓴다)
 * 일회성 소리에 전혀 적용되지 않았다. H15(play 인자 재작성)가 그 구멍을 막는다.
 * 마인크래프트 버전이 올라 시그니처가 바뀌면 이 테스트가 먼저 깨져야 한다.
 */
class SoundEngineInjectionTest {

    private static final String SOUND_ENGINE = "net/minecraft/client/sounds/SoundEngine";
    private static final String JAR = "minecraft/client-26.1.jar";

    private static byte[] readSoundEngine() throws Exception {
        File jar = new File(JAR);
        Assumptions.assumeTrue(jar.isFile(), "게임 jar 가 없으면 건너뛴다: " + JAR);
        try (ZipFile zf = new ZipFile(jar)) {
            ZipEntry e = zf.getEntry(SOUND_ENGINE + ".class");
            Assumptions.assumeTrue(e != null, "SoundEngine 클래스 없음");
            try (InputStream in = zf.getInputStream(e)) {
                return in.readAllBytes();
            }
        }
    }

    /** 주입 결과에 해당 훅 호출이 실제로 들어갔는지 확인. */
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
    @DisplayName("play(SoundInstance) 에 H15(prepareSound) 가 주입된다 — 일회성 소리 볼륨의 실제 적용 지점")
    void playGetsPrepareSoundHook() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, SOUND_ENGINE, null, null, readSoundEngine());
        assertTrue(out != null && callsHook(out, "play", "prepareSound"),
            "play() 에 prepareSound 호출이 없다 — 시그니처가 바뀌었는지 확인할 것");
    }

    @Test
    @DisplayName("calculateVolume(SoundInstance) 에 H13(modifyFishingVolume) 가 주입된다")
    void calculateVolumeGetsHook() throws Exception {
        byte[] out = new CoreTransformer().transform(
            null, SOUND_ENGINE, null, null, readSoundEngine());
        assertTrue(out != null && callsHook(out, "calculateVolume", "modifyFishingVolume"),
            "calculateVolume 에 훅이 없다");
    }
}
