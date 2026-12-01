package kr.tycoon.client;

/**
 * 수식키(Ctrl·Shift·Alt·Win) 비트 계산만 담당한다 — <b>Minecraft 클래스를 참조하지 않는다.</b>
 * ({@code net.minecraft} 는 compileOnly 라 테스트 JVM 에서 못 올린다.)
 *
 * <p>바닐라 {@code KeyMapping} 에는 수식키 개념이 아예 없다(포지 계열에만 있다). 그래서 조합키는
 * 우리가 따로 들고 비교한다 — 바닐라 매핑에는 <b>기본 키</b>만 넣어 두므로 조작 설정에도 그대로
 * 보이고, 조합 여부만 우리 쪽에서 한 겹 더 본다.
 *
 * <p>⚠ GLFW 가 주는 원시 비트에는 <b>CapsLock·NumLock</b> 도 섞여 있다. 그걸 안 걸러내면
 * "CapsLock 켜면 단축키가 안 먹는" 버그가 된다 — 그래서 비교 전에 반드시 {@link #normalize} 한다.
 */
public final class KeyMods {

    static final int SHIFT = 0x0001;
    static final int CTRL = 0x0002;
    static final int ALT = 0x0004;
    static final int SUPER = 0x0008;
    /** 우리가 조합키로 인정하는 비트만. CapsLock(0x10)·NumLock(0x20)은 제외. */
    static final int MASK = SHIFT | CTRL | ALT | SUPER;

    private KeyMods() {
    }

    public static int normalize(int raw) {
        return raw & MASK;
    }

    public static boolean matches(int want, int got) {
        return normalize(want) == normalize(got);
    }

    /** GLFW 키코드가 수식키 자체인가(340~347). */
    public static boolean isModifierKey(int glfwKey) {
        return glfwKey >= 340 && glfwKey <= 347;
    }

    /** 수식키 키코드 → 그 비트(수식키가 아니면 0). 좌·우는 같은 비트로 본다. */
    public static int ofKey(int glfwKey) {
        return switch (glfwKey) {
            case 340, 344 -> SHIFT;
            case 341, 345 -> CTRL;
            case 342, 346 -> ALT;
            case 343, 347 -> SUPER;
            default -> 0;
        };
    }

    /** "Ctrl + Shift + " 처럼 접두 표기. 없으면 빈 문자열. */
    public static String prefix(int mods) {
        int m = normalize(mods);
        if (m == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if ((m & CTRL) != 0) {
            sb.append("Ctrl + ");
        }
        if ((m & SHIFT) != 0) {
            sb.append("Shift + ");
        }
        if ((m & ALT) != 0) {
            sb.append("Alt + ");
        }
        if ((m & SUPER) != 0) {
            sb.append("Win + ");
        }
        return sb.toString();
    }
}
