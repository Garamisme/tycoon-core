package kr.tycoon.client.features.fishing;

/**
 * 내 찌의 "입질 시작" 순간만 집어내는 상태기계 — <b>Minecraft 클래스를 참조하지 않는다.</b>
 * ({@code net.minecraft} 는 compileOnly 라 이걸 컨트롤러 안에 두면 테스트 JVM 에서
 * 클래스를 못 올린다. {@code BeamFilter} 를 따로 둔 것과 같은 이유.)
 *
 * <p>{@code biting} 은 매 틱 참으로 유지되는 <b>상태</b>라 그대로 쓰면 소리가 틱마다 난다.
 * false→true 로 바뀌는 <b>모서리</b>에서만 1회 참을 돌려준다. 찌를 감으면(=hook 없음)
 * 상태를 지워, 다음에 던져 물면 다시 울린다.
 */
final class BiteEdge {

    private boolean prev;

    boolean shouldPlay(boolean hasHook, boolean biting) {
        if (!hasHook) {
            prev = false;
            return false;
        }
        boolean edge = biting && !prev;
        prev = biting;
        return edge;
    }
}
