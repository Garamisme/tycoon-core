package kr.tycoon.client.features.calc;

import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import net.minecraft.client.Minecraft;

public final class CalcFeature implements Feature {

    @Override
    public String id() {
        return "calc";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("calc", "계산기", "사칙연산·괄호·K/M/B 단위 계산", "도구")
            .key(c -> c.keys.calc)
            .quick(c -> c.modules.quickCalc, (c, v) -> c.modules.quickCalc = v)
            .opts(() -> List.of(
                Opt.toggle("천 단위 쉼표", () -> Config.get().calc.thousandsSeparator,
                    v -> Config.get().calc.thousandsSeparator = v),
                Opt.toggle("K/M/B 단위 표기", () -> Config.get().calc.kmbNotation,
                    v -> Config.get().calc.kmbNotation = v)))
            .action(() -> "계산기 열기", () -> {
                Minecraft mc = Minecraft.getInstance();
                McCompat.setScreen(mc, new CalcScreen(McCompat.screen(mc)));
            }));
    }
}
