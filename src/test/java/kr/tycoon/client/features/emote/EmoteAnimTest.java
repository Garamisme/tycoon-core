package kr.tycoon.client.features.emote;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.tycoon.client.features.emote.EmoteAnim.Bone;
import org.junit.jupiter.api.Test;

class EmoteAnimTest {

    // 키를 일부러 순서 없이 둔다 — JSON 객체 순서에 기대지 않는지 본다.
    private static final String NOD = """
        {"format_version":"1.8.0","animations":{"animation.tycoon.nod":{
          "loop":false,"animation_length":1.0,
          "bones":{"head":{"rotation":{"1.0":[0,0,0],"0.0":[0,0,0],"0.5":[20,10,-4]}}}}}}""";

    private static final String SPIN = """
        {"animations":{"animation.tycoon.spin":{"loop":true,"animation_length":2.0,
          "bones":{"right_arm":{"rotation":{"0.0":[0,0,0],"2.0":[0,0,100]},
                                "position":{"0.0":[0,0,0],"2.0":[2,4,0]}}}}}}""";

    @Test
    void interpolatesBetweenKeyframes() {
        EmoteAnim a = EmoteAnim.parse(NOD);
        assertArrayEquals(new float[] {20, 10, -4}, a.rotation(Bone.HEAD, 0.5f), 1e-4f);
        assertArrayEquals(new float[] {10, 5, -2}, a.rotation(Bone.HEAD, 0.25f), 1e-4f);
        assertArrayEquals(new float[] {0, 0, 0}, a.rotation(Bone.HEAD, 1.0f), 1e-4f);
    }

    @Test
    void clampsOutsideKeyframes() {
        EmoteAnim a = EmoteAnim.parse(NOD);
        assertArrayEquals(new float[] {0, 0, 0}, a.rotation(Bone.HEAD, -1f), 1e-4f);
        assertArrayEquals(new float[] {0, 0, 0}, a.rotation(Bone.HEAD, 5f), 1e-4f);
    }

    @Test
    void untouchedBonesStayVanilla() {
        EmoteAnim a = EmoteAnim.parse(NOD);
        assertNull(a.rotation(Bone.RIGHT_ARM, 0.5f));
        assertNull(a.position(Bone.HEAD, 0.5f));
    }

    @Test
    void oneShotEndsLoopWraps() {
        EmoteAnim nod = EmoteAnim.parse(NOD);
        assertFalse(nod.finished(0.99f));
        assertTrue(nod.finished(1.0f));
        assertEquals(1.0f, nod.localTime(3f), 1e-4f);

        EmoteAnim spin = EmoteAnim.parse(SPIN);
        assertFalse(spin.finished(100f));
        assertEquals(0.5f, spin.localTime(2.5f), 1e-4f);
        assertArrayEquals(new float[] {0, 0, 25}, spin.rotation(Bone.RIGHT_ARM, spin.localTime(2.5f)), 1e-4f);
        assertArrayEquals(new float[] {0.5f, 1, 0}, spin.position(Bone.RIGHT_ARM, 0.5f), 1e-4f);
    }

    @Test
    void rejectsBrokenFiles() {
        assertThrows(IllegalArgumentException.class, () -> EmoteAnim.parse("{\"animations\":{}}"));
        assertThrows(RuntimeException.class, () -> EmoteAnim.parse(
            "{\"animations\":{\"a\":{\"animation_length\":0,\"bones\":{}}}}"));
    }
}
