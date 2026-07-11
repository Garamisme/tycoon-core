package kr.dongleland.core.features;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 공용 화면 베이스. 마우스 클릭 후 버튼에 남는 포커스 하이라이트를 제거한다
 * (EditBox 포커스는 유지 — 키보드 입력 계속). 우리 화면은 모두 이 클래스를 상속한다.
 */
public abstract class CoreScreen extends Screen {

    protected CoreScreen(Component title) {
        super(title);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = super.mouseReleased(event);
        if (!(getFocused() instanceof EditBox)) {
            setFocused(null);
        }
        return handled;
    }
}
