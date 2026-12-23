package kr.tycoon.client.features.emote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import kr.tycoon.client.features.social.PresenceClient;
import org.junit.jupiter.api.Test;

class EmoteNetTest {

    @Test
    void sameServerSameRoomRegardlessOfCaseAndDefaultPort() {
        String k = EmoteNet.roomKey("dongleland.com");
        assertEquals(k, EmoteNet.roomKey("DongleLand.com"));
        assertEquals(k, EmoteNet.roomKey(" dongleland.com:25565 "));
        assertEquals(k, EmoteNet.roomKey("dongleland.com."));
        assertTrue(k.matches("[0-9a-f]{64}"), "워커가 받는 방 키 형식(소문자 hex 64)");
    }

    @Test
    void differentPortOrHostIsDifferentRoom() {
        assertNotEquals(EmoteNet.roomKey("dongleland.com"), EmoteNet.roomKey("dongleland.com:25566"));
        assertNotEquals(EmoteNet.roomKey("dongleland.com"), EmoteNet.roomKey("other.net"));
    }

    @Test
    void ourServerIsOffUnlessLauncherConfirmedAge() {
        assertFalse(PresenceClient.allowed(), "런처가 값을 안 넘기면 막는다");
        System.setProperty("tycoon.social", "false");
        assertFalse(PresenceClient.allowed());
        System.setProperty("tycoon.social", "true");
        assertTrue(PresenceClient.allowed());
        System.clearProperty("tycoon.social");
    }

    @Test
    void noAddressNoRoom() {
        assertNull(EmoteNet.roomKey(null));
        assertNull(EmoteNet.roomKey("  "));
    }

    @Test
    void roomTagMatchesWorker() {
        // 워커 test/presence.test.mjs 의 ROOM_TAG_VECTOR 와 같은 값 — 두 구현이 어긋나면 서로 못 알아본다.
        UUID u = UUID.fromString("0000beef-0000-0000-0000-00000000abcd");
        assertEquals("18f24fe6a8ddad45", EmoteNet.tag("a".repeat(64), u));
        assertNotEquals(EmoteNet.tag("a".repeat(64), u), EmoteNet.tag("b".repeat(64), u), "방이 다르면 가명도 다름");
    }
}
