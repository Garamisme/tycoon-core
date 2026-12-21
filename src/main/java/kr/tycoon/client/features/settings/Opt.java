package kr.tycoon.client.features.settings;

import java.util.function.BooleanSupplier;
import kr.tycoon.client.I18n;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * 모듈이 선언하는 설정 항목 하나. <b>모달 화면은 이 선언만 보고 위젯을 만든다</b> — 모듈 쪽에
 * 설정 UI 코드가 존재하지 않는다(HANDOFF P1-2). 값은 람다로 읽고 쓰므로 항상 config 실시간 값이다.
 *
 * <p>내부 값은 전부 double 하나로 통일한다(토글=0/1, 순환=인덱스, 색=ARGB). 종류마다 필드를
 * 따로 두면 스키마 클래스가 종류 수만큼 불어나는데, 그리는 쪽은 어차피 kind 로 분기한다.
 */
public final class Opt {

    enum Kind { TOGGLE, SLIDER, CYCLE, COLOR, ACTION }

    /**
     * 색 선택지. 허브 UI가 무채색 글래스라 HEX 입력창 대신 프리셋 순환으로 고른다
     * (클릭 = 다음 색). 임의 색이 필요해지면 그때 입력창을 붙인다.
     */
    static final int[] PALETTE = {
        0xFFFFFFFF, 0xFFBBBBBB, 0xFF000000, 0xFFFF5555, 0xFFFFAA00,
        0xFFFFFF55, 0xFF55FF55, 0xFF55FFFF, 0xFF5555FF, 0xFFFF55FF,
    };

    final Kind kind;
    final String label;
    final DoubleSupplier get;
    final DoubleConsumer set;
    final double min;
    final double max;
    /** 0 = 연속. */
    final double step;
    final String[] choices;
    /** 오른쪽 값 표기 override (null = 종류별 기본 표기). */
    final Supplier<String> valueText;
    final Runnable action;
    /** 조작 가능 조건(null = 항상). 꺼져 있으면 흐리게 그리고 클릭을 무시한다. */
    private BooleanSupplier usableWhen;

    private Opt(Kind kind, String label, DoubleSupplier get, DoubleConsumer set,
                double min, double max, double step, String[] choices,
                Supplier<String> valueText, Runnable action) {
        this.kind = kind;
        this.label = label;
        this.get = get;
        this.set = set;
        this.min = min;
        this.max = max;
        this.step = step;
        this.choices = choices;
        this.valueText = valueText;
        this.action = action;
    }

    /**
     * 이 항목을 언제 조작할 수 있는지. 예: 모듈 스위치를 켜기 전에는 세기 슬라이더를 못 만지게.
     * 끄는 대신 <b>보여는 주되 못 만지게</b> 한다 — 항목이 사라졌다 나타나면 목록이 튄다.
     */
    public Opt usableWhen(BooleanSupplier cond) {
        this.usableWhen = cond;
        return this;
    }

    boolean usable() {
        return usableWhen == null || usableWhen.getAsBoolean();
    }

    public static Opt toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
        return new Opt(Kind.TOGGLE, label, () -> get.getAsBoolean() ? 1 : 0,
            v -> set.accept(v >= 0.5), 0, 1, 1, null, null, null);
    }

    /** 연속 슬라이더. valueText 로 단위 표기를 정한다(null 이면 소수 둘째 자리). */
    public static Opt slider(String label, double min, double max, double step,
                      DoubleSupplier get, DoubleConsumer set, Supplier<String> valueText) {
        return new Opt(Kind.SLIDER, label, get, set, min, max, step, null, valueText, null);
    }

    /** 0~1 값을 % 로 보여주는 슬라이더(투명도·볼륨 등 가장 흔한 형태). */
    public static Opt percent(String label, DoubleSupplier get, DoubleConsumer set) {
        return slider(label, 0.0, 1.0, 0.0, get, set,
            () -> Math.round(get.getAsDouble() * 100.0) + "%");
    }

    public static Opt cycle(String label, String[] choices, IntSupplier get, IntConsumer set) {
        return new Opt(Kind.CYCLE, label, () -> get.getAsInt(), v -> set.accept((int) Math.round(v)),
            0, choices.length - 1, 1, choices, null, null);
    }

    public static Opt color(String label, IntSupplier get, IntConsumer set) {
        return new Opt(Kind.COLOR, label, () -> get.getAsInt() & 0xFFFFFFFFL,
            v -> set.accept((int) (long) v), 0, 0, 0, null, null, null);
    }

    public static Opt action(String label, Runnable action) {
        return new Opt(Kind.ACTION, label, null, null, 0, 0, 0, null, null, action);
    }

    /** 현재 값(슬라이더는 원값, 토글은 0/1, 순환은 인덱스). */
    double value() {
        return get == null ? 0 : get.getAsDouble();
    }

    /** 슬라이더 위치(0~1). */
    double fraction() {
        return max > min ? clamp01((value() - min) / (max - min)) : 0;
    }

    /** 슬라이더 위치(0~1)로 값을 쓴다. step 이 있으면 그 배수로 스냅. */
    void setFraction(double t) {
        double v = min + clamp01(t) * (max - min);
        if (step > 0) {
            v = min + Math.round((v - min) / step) * step;
        }
        set.accept(v);
    }

    /** 순환/토글/색: 다음 값으로. */
    void advance() {
        switch (kind) {
            case TOGGLE -> set.accept(value() >= 0.5 ? 0 : 1);
            case CYCLE -> set.accept((Math.round(value()) + 1) % choices.length);
            case COLOR -> set.accept(PALETTE[(indexOfColor((int) (long) value()) + 1) % PALETTE.length]);
            default -> { }
        }
    }

    /** 오른쪽에 표기할 값 문자열. */
    String display() {
        if (valueText != null) {
            return valueText.get();
        }
        return switch (kind) {
            case CYCLE -> I18n.tr(choices[Math.max(0, Math.min(choices.length - 1, (int) Math.round(value())))]);
            case SLIDER -> step >= 1 ? Long.toString(Math.round(value()))
                : String.format("%.2f", value());
            default -> "";
        };
    }

    /** 팔레트에서의 위치. 없는 색이면 -1(→ 다음 클릭에 팔레트 첫 색으로). */
    private static int indexOfColor(int argb) {
        for (int i = 0; i < PALETTE.length; i++) {
            if (PALETTE[i] == argb) {
                return i;
            }
        }
        return -1;
    }

    private static double clamp01(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }
}
