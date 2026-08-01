package kr.dongleland.core.agent;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 정적 초기화(<clinit>)에서 <b>게임 레지스트리에 기대는 객체</b>를 만들지 못하게 막는다.
 *
 * <p>왜 이 테스트가 있나: {@code InfoElement} 가 {@code static final ItemStack ARROW_ICON =
 * new ItemStack(Items.ARROW)} 를 들고 있었다. 클래스가 언제 처음 로드되는지는 호출 순서에
 * 달려 있는데, 첫 클라이언트 틱에 초기화되자 아이템 컴포넌트가 아직 안 묶여
 * {@code NullPointerException: Components not bound yet} 이 났다. 한 번 실패한 클래스는
 * 영구히 죽으므로(NoClassDefFoundError) <b>HUD 와 허브가 통째로 열리지 않았다</b> —
 * 로그를 안 봤으면 원인을 찾기 어려운 종류의 사고다.
 *
 * <p>런타임에만 드러나는 문제라 인게임 확인 말고는 잡을 방법이 없었다. 바이트코드로 보면
 * 빌드에서 잡힌다. 이런 객체는 처음 쓸 때 만들어라(lazy).
 */
class StaticInitSafetyTest {

    private static final Path CLASSES = Path.of("build/classes/java/main");

    /** {@code <clinit>} 안에서 만들면 안 되는 타입. 전부 레지스트리 바인딩 이후라야 안전하다. */
    private static final List<String> FORBIDDEN_NEW = List.of(
        "net/minecraft/world/item/ItemStack");

    /** {@code <clinit>} 안에서 건드리면 안 되는 클래스(정적 접근 포함). */
    private static final List<String> FORBIDDEN_OWNER = List.of(
        "net/minecraft/core/registries/BuiltInRegistries");

    @Test
    @DisplayName("정적 초기화에서 ItemStack 생성·레지스트리 접근을 하지 않는다")
    void noRegistryWorkInStaticInitializers() throws IOException {
        Assumptions.assumeTrue(Files.isDirectory(CLASSES), "컴파일 결과가 없으면 건너뛴다");
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(CLASSES)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".class")).toList()) {
                scan(p, offenders);
            }
        }
        assertTrue(offenders.isEmpty(),
            "정적 초기화에서 게임 레지스트리에 기대는 객체를 만들고 있다 — 처음 쓸 때 만들 것(lazy): "
                + offenders);
    }

    private static void scan(Path classFile, List<String> offenders) throws IOException {
        byte[] bytes;
        try (InputStream in = Files.newInputStream(classFile)) {
            bytes = in.readAllBytes();
        }
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            private String owner = "";

            @Override
            public void visit(int version, int access, String name, String sig,
                              String superName, String[] interfaces) {
                owner = name;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc,
                                             String sig, String[] ex) {
                if (!"<clinit>".equals(name)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        if (opcode == Opcodes.NEW && FORBIDDEN_NEW.contains(type)) {
                            offenders.add(owner + " <clinit> new " + type);
                        }
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String fieldOwner, String n, String d) {
                        if (FORBIDDEN_OWNER.contains(fieldOwner)) {
                            offenders.add(owner + " <clinit> touches " + fieldOwner);
                        }
                    }

                    @Override
                    public void visitMethodInsn(int op, String mOwner, String n, String d, boolean itf) {
                        if (FORBIDDEN_OWNER.contains(mOwner)) {
                            offenders.add(owner + " <clinit> calls " + mOwner + "." + n);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
    }
}
