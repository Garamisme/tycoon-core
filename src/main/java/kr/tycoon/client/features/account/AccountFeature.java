package kr.tycoon.client.features.account;

import kr.tycoon.client.features.Feature;
import net.minecraft.client.Minecraft;

/** 장시간 실행 시 MC 토큰 갱신. */
public final class AccountFeature implements Feature {

    @Override
    public String id() {
        return "account";
    }

    @Override
    public void tick(Minecraft mc) {
        TokenRefresher.tick(mc);      // 1분에 한 번만 본다
    }
}
