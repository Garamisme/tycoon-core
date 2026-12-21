package kr.tycoon.client.features.settings;

import kr.tycoon.client.I18n;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import kr.tycoon.client.Config;

/**
 * 허브에 카드로 표시되는 모듈 기술자. id·이름·분류·토글·즐겨찾기·<b>설정 스키마</b>를 들고 있는
 * 값 객체다(config 접근은 람다). 모달 화면은 {@link #opts()} 만 보고 설정 UI를 만든다 —
 * 모듈 쪽에는 UI 코드가 없다.
 */
public final class ClientModule {

    final String id;
    final String name;
    final String desc;
    final String category;                            // 사이드바/카테고리 분류
    private Function<Config, String> keyRead;
    private Predicate<Config> enabled;
    private BiConsumer<Config, Boolean> setEnabled;
    private Predicate<Config> inQuick;
    private BiConsumer<Config, Boolean> setInQuick;
    private Supplier<List<Opt>> schema;
    private Runnable onEnable;
    /** 모달 하단 실행 버튼(라벨, 동작). 없으면 헤더 ON/OFF 가 곧 사용. */
    private Supplier<String> actionLabel;
    private Runnable action;

    public ClientModule(String id, String name, String desc, String category) {
        this.id = id;
        this.name = name;
        this.desc = desc;
        this.category = category;
    }

    public ClientModule key(Function<Config, String> keyRead) {
        this.keyRead = keyRead;
        return this;
    }

    public ClientModule toggle(Predicate<Config> enabled, BiConsumer<Config, Boolean> setEnabled) {
        this.enabled = enabled;
        this.setEnabled = setEnabled;
        return this;
    }

    public ClientModule quick(Predicate<Config> inQuick, BiConsumer<Config, Boolean> setInQuick) {
        this.inQuick = inQuick;
        this.setInQuick = setInQuick;
        return this;
    }

    public ClientModule opts(Supplier<List<Opt>> schema) {
        this.schema = schema;
        return this;
    }

    /** 켜질 때 1회 실행(HUD 자동 배치 등). */
    public ClientModule onEnable(Runnable onEnable) {
        this.onEnable = onEnable;
        return this;
    }

    public ClientModule action(Supplier<String> label, Runnable action) {
        this.actionLabel = label;
        this.action = action;
        return this;
    }

    /** C 퀵메뉴에 넣을 수 있는가. */
    boolean quickable() {
        return inQuick != null;
    }

    /**
     * 켜둔 채로 쓰는 모듈인가(= 헤더 ON/OFF 스위치를 그린다).
     * 화면을 여는 일회성 도구는 스위치 없이 아래 실행 버튼만 갖는다 —
     * 둘 다 있으면 어느 쪽이 진짜인지 알 수 없다.
     */
    boolean hasToggle() {
        return enabled != null;
    }

    List<Opt> opts() {
        return schema == null ? List.of() : schema.get();
    }

    boolean hasAction() {
        return action != null;
    }

    String actionLabel() {
        return actionLabel == null ? I18n.tr("사용") : actionLabel.get();
    }

    void runAction() {
        if (action != null) {
            action.run();
        }
    }

    boolean isEnabled() {
        return enabled != null && enabled.test(Config.get());
    }

    void toggleEnabled() {
        if (enabled == null) {
            return;
        }
        Config c = Config.get();
        boolean turningOn = !enabled.test(c);
        setEnabled.accept(c, turningOn);
        if (turningOn && onEnable != null) {
            onEnable.run();
        }
        c.save();
    }

    boolean isInQuick() {
        return inQuick != null && inQuick.test(Config.get());
    }

    void toggleInQuick() {
        if (inQuick == null) {
            return;
        }
        Config c = Config.get();
        setInQuick.accept(c, !inQuick.test(c));
        c.save();
    }

    String keyDisplay() {
        return keyRead == null ? "" : Ng.keyLabel(keyRead.apply(Config.get()));
    }
}
