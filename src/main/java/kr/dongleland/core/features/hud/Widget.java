package kr.dongleland.core.features.hud;

import kr.dongleland.core.Config;

/**
 * 위젯 공통 배선 — 표시 여부·위치·크기·투명도는 전부 {@link Config.Hud.Elem} 하나에서 온다.
 * 하위 클래스는 {@link #cfg(Config.Hud)} 와 그리기(label/size/draw)만 구현하면 되고,
 * 배치 화면·저장·기본값 복원은 저절로 따라온다.
 */
public abstract class Widget implements HudTarget {

    /** 주어진 설정 뭉치에서 이 위젯의 항목. {@code new Config.Hud()} 를 넘기면 기본값이 나온다. */
    protected abstract Config.Hud.Elem cfg(Config.Hud hud);

    protected Config.Hud.Elem cfg() {
        return cfg(Config.get().hud);
    }

    @Override
    public boolean enabled() {
        return cfg().enabled;
    }

    @Override
    public void setEnabled(boolean on) {
        cfg().enabled = on;
    }

    @Override
    public double x() {
        return cfg().x;
    }

    @Override
    public double y() {
        return cfg().y;
    }

    @Override
    public void setPos(double x, double y) {
        Config.Hud.Elem c = cfg();
        c.x = x;
        c.y = y;
    }

    @Override
    public double scale() {
        return cfg().scale;
    }

    @Override
    public void setScale(double scale) {
        cfg().scale = HudUtil.clampScale(scale);
    }

    @Override
    public void resetLayout() {
        Config.Hud.Elem def = cfg(new Config.Hud());
        Config.Hud.Elem c = cfg();
        c.x = def.x;
        c.y = def.y;
        c.scale = def.scale;
        c.opacity = def.opacity;
    }

    /** 그리기 배율 = 사용자 배율 × HUD 기본 축소. */
    protected float drawScale() {
        return (float) HudUtil.clampScale(cfg().scale) * HudUtil.BASE_SCALE;
    }

    /** 내용(글자·아이콘) 알파 0~255. */
    protected int alpha() {
        return (int) Math.round(HudUtil.clampOpacity(cfg().opacity) * 255.0);
    }

    /** 배경 알파 0~255. 배경을 끄면 0 — 판뿐 아니라 칸 테두리 같은 장식도 같이 사라져야 한다. */
    protected int bgAlpha() {
        Config.Hud.Elem c = cfg();
        if (!c.bgEnabled) {
            return 0;
        }
        return (int) Math.round(Math.max(0.0, Math.min(1.0, c.bgOpacity)) * 255.0);
    }
}
