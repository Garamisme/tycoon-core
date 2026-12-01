package kr.tycoon.client.features.control;

import java.util.function.BooleanSupplier;

/**
 * 바닐라 키를 <b>원하는 상태로 맞춘다</b> — {@code setDown} 을 그냥 부르면 안 되는 키가 있어서 있는 클래스다.
 * (Minecraft 클래스를 참조하지 않는다 — {@code net.minecraft} 는 compileOnly 라 테스트가 못 올린다.)
 *
 * <p><b>왜 필요한가.</b> {@code Options.keySprint}·{@code keyShift} 는 실제로는
 * {@code ToggleKeyMapping} 이고, 바닐라 <b>'달리기 전환'/'웅크리기 전환'</b> 옵션이 켜져 있으면
 * 의미가 뒤바뀐다(26.1 바이트코드 확인):
 * <ul>
 *   <li>{@code setDown(true)} = "키를 눌렀다" → <b>상태를 반전</b></li>
 *   <li>{@code setDown(false)} = <b>무시</b></li>
 * </ul>
 * 그래서 매 틱 {@code setDown(true)} 를 부르면 그 사용자에게는 초당 20번 켜졌다 꺼졌다 하고,
 * 끌 때 {@code setDown(false)} 를 불러도 해제되지 않는다. 전환 옵션을 안 쓰는 사람에게는
 * 멀쩡히 동작해서 <b>"어떤 사람만 안 된다"</b>로 나타난다.
 *
 * <p><b>해법</b>: 이미 원하는 상태면 아무것도 하지 않고, 다를 때만 한 번 "누른" 뒤
 * 그래도 원하는 값이 아니면(=전환형이 아니었다) 값을 직접 지정한다. 네 조합
 * (전환형/일반형 × 켜기/끄기) 모두에서 맞는다 — {@code KeyHoldTest} 참고.
 */
final class KeyHold {

    /** {@code KeyMapping.setDown} 어댑터. */
    interface Setter {
        void set(boolean down);
    }

    private KeyHold() {
    }

    static void hold(BooleanSupplier isDown, Setter setDown, boolean want) {
        if (isDown.getAsBoolean() == want) {
            return; // 이미 원하는 상태 — 건드리면 전환형이 뒤집힌다
        }
        setDown.set(true);                     // 전환형: '누름' = 반전 → want
        if (isDown.getAsBoolean() != want) {
            setDown.set(want);                 // 일반형(또는 전환 옵션 꺼짐) — 그대로 지정
        }
    }
}
