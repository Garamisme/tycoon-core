package kr.dongleland.core;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * 현재 게임 언어를 감싸 우리 키 하나만 지정 문자열로 돌려주고, 나머지는 그대로 위임한다.
 * 리소스팩 재로드가 {@code Language.inject(...)} 로 원본을 갈아끼워도 KeyBindings.tick 이
 * 재주입해 자가복구한다(우리 키의 부재를 감지). 커스텀 키 카테고리 라벨을 언어파일 없이 노출하기 위함.
 */
final class InjectedLanguage extends Language {

    private final Language delegate;
    private final String key;
    private final String value;

    InjectedLanguage(Language delegate, String key, String value) {
        this.delegate = delegate;
        this.key = key;
        this.value = value;
    }

    @Override
    public String getOrDefault(String k, String fallback) {
        return key.equals(k) ? value : delegate.getOrDefault(k, fallback);
    }

    @Override
    public boolean has(String k) {
        return key.equals(k) || delegate.has(k);
    }

    @Override
    public boolean isDefaultRightToLeft() {
        return delegate.isDefaultRightToLeft();
    }

    @Override
    public FormattedCharSequence getVisualOrder(FormattedText text) {
        return delegate.getVisualOrder(text);
    }
}
