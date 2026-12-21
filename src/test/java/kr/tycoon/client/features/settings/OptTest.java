package kr.tycoon.client.features.settings;

import kr.tycoon.client.I18n;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** 스키마 항목의 값 변환(슬라이더 위치↔값·스텝 스냅·순환)만 검증한다. 렌더는 인게임 확인. */
class OptTest {

    @Test
    void sliderMapsFractionToRangeAndSnapsToStep() {
        AtomicReference<Double> v = new AtomicReference<>(0.0);
        Opt o = Opt.slider("크기", 0.5, 3.0, 0.1, v::get, v::set, null);

        o.setFraction(0.0);
        assertEquals(0.5, v.get(), 1e-9);
        o.setFraction(1.0);
        assertEquals(3.0, v.get(), 1e-9);
        // 중간값은 스텝 격자(0.1) 위로 스냅된다 — 부동소수 오차로 1.7/1.8 어느 쪽이든 격자 위여야 한다.
        o.setFraction(0.5);
        assertEquals(1.75, v.get(), 0.1);
        assertEquals(0.0, Math.abs(v.get() * 10 - Math.round(v.get() * 10)), 1e-6);

        // 범위 밖 드래그는 끝값으로 클램프된다(마우스가 트랙 밖으로 나가는 상황).
        o.setFraction(-3.0);
        assertEquals(0.5, v.get(), 1e-9);
        o.setFraction(9.0);
        assertEquals(3.0, v.get(), 1e-9);
    }

    @Test
    void sliderFractionIsInverseOfSetFraction() {
        AtomicReference<Double> v = new AtomicReference<>(0.0);
        Opt o = Opt.slider("밝기", -150, 1000, 10, v::get, v::set, null);
        o.setFraction(0.25);
        assertEquals(0.25, o.fraction(), 0.01);
    }

    @Test
    void toggleFlips() {
        AtomicBoolean b = new AtomicBoolean(false);
        Opt o = Opt.toggle("표시", b::get, b::set);
        assertEquals(0.0, o.value(), 1e-9);
        o.advance();
        assertTrue(b.get());
        o.advance();
        assertFalse(b.get());
    }

    @Test
    void cycleWrapsAndShowsChoiceLabel() {
        AtomicInteger i = new AtomicInteger(0);
        Opt o = Opt.cycle("방향", new String[] {"세로", "가로"}, i::get, i::set);
        assertEquals(I18n.tr("세로"), o.display());   // 표시는 게임 언어로(테스트는 영어)
        o.advance();
        assertEquals(1, i.get());
        assertEquals(I18n.tr("가로"), o.display());
        o.advance();
        assertEquals(0, i.get());
    }

    @Test
    void colorAdvancesThroughPaletteAndSurvivesNegativeArgb() {
        AtomicInteger c = new AtomicInteger(Opt.PALETTE[0]);
        Opt o = Opt.color("배경색", c::get, c::set);
        // 0xFFFFFFFF 는 int 로 음수 — double 왕복에서 부호가 깨지면 여기서 드러난다.
        assertEquals(Opt.PALETTE[0], (int) (long) o.value());
        o.advance();
        assertEquals(Opt.PALETTE[1], c.get());

        c.set(Opt.PALETTE[Opt.PALETTE.length - 1]);
        o.advance();
        assertEquals(Opt.PALETTE[0], c.get());

        // 팔레트에 없는 색이면 첫 색으로 되돌린다.
        c.set(0xFF123456);
        o.advance();
        assertEquals(Opt.PALETTE[0], c.get());
    }

    @Test
    void percentShowsRoundedPercentage() {
        AtomicReference<Double> v = new AtomicReference<>(0.42);
        Opt o = Opt.percent("볼륨", v::get, v::set);
        assertEquals("42%", o.display());
    }
}
