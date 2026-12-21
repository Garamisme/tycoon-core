package kr.tycoon.client;

import java.util.Map;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * 현재 게임 언어를 감싸 우리 키(조작 설정의 키 카테고리·키 이름)만 {@link I18n} 번역으로 돌려주고,
 * 나머지는 그대로 위임한다. 리소스팩 재로드가 {@code Language.inject(...)} 로 원본을 갈아끼워도
 * KeyBindings.tick 이 재주입해 자가복구한다(우리 키의 부재를 감지). 언어파일 없이 라벨을 노출하기 위함.
 */
final class InjectedLanguage extends Language {

    private final Language delegate;
    /** 번역 키 → 한국어 원문(= I18n 키). */
    private final Map<String, String> keys;

    InjectedLanguage(Language delegate, Map<String, String> keys) {
        this.delegate = delegate;
        this.keys = keys;
    }

    @Override
    public String getOrDefault(String k, String fallback) {
        String ko = keys.get(k);
        return ko != null ? I18n.tr(ko) : delegate.getOrDefault(k, fallback);
    }

    @Override
    public boolean has(String k) {
        return keys.containsKey(k) || delegate.has(k);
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
