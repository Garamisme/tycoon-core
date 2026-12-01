package kr.tycoon.client.features.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 이모트 애니메이션 — Blockbench Bedrock 애니메이션 JSON 의 부분집합(content/cosmetics/emotes/*.json).
 *
 * <p>지원: 애니 1개, {@code loop}, {@code animation_length}, 뼈대 6개의 {@code rotation}(도)·{@code position}(픽셀)
 * 키프레임, 선형 보간. pre/post 키프레임·몰랑은 서버 검증기(validate.py)가 미리 막는다. 게임 클래스에 의존하지
 * 않는다(단위 테스트 가능) — 뼈대에 값을 꽂는 건 {@link EmoteController}.
 */
public final class EmoteAnim {

    public enum Bone {
        HEAD("head"), BODY("body"), RIGHT_ARM("right_arm"), LEFT_ARM("left_arm"),
        RIGHT_LEG("right_leg"), LEFT_LEG("left_leg");

        final String key;

        Bone(String key) {
            this.key = key;
        }
    }

    /** 키프레임 한 채널. times 오름차순, values[i] = {x, y, z}. */
    record Track(float[] times, float[][] values) {
        /** t 초의 값. 첫 키 이전은 첫 값, 마지막 키 이후는 마지막 값, 사이는 선형. */
        float[] sample(float t) {
            int n = times.length;
            if (t <= times[0]) {
                return values[0];
            }
            if (t >= times[n - 1]) {
                return values[n - 1];
            }
            int i = 1;
            while (times[i] < t) {
                i++;
            }
            float a = (t - times[i - 1]) / (times[i] - times[i - 1]);
            float[] p = values[i - 1];
            float[] q = values[i];
            return new float[] {p[0] + (q[0] - p[0]) * a, p[1] + (q[1] - p[1]) * a, p[2] + (q[2] - p[2]) * a};
        }
    }

    public final boolean loop;
    public final float length;
    private final Map<Bone, Track> rotation = new EnumMap<>(Bone.class);
    private final Map<Bone, Track> position = new EnumMap<>(Bone.class);

    private EmoteAnim(boolean loop, float length) {
        this.loop = loop;
        this.length = length;
    }

    /** 형식이 틀리면 IllegalArgumentException — 호출부는 그 이모트만 건너뛴다. */
    public static EmoteAnim parse(String json) {
        JsonObject anims = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("animations");
        if (anims == null || anims.size() != 1) {
            throw new IllegalArgumentException("animations 는 정확히 1개");
        }
        JsonObject a = anims.entrySet().iterator().next().getValue().getAsJsonObject();
        float length = a.get("animation_length").getAsFloat();
        if (!(length > 0)) {
            throw new IllegalArgumentException("animation_length 가 0 이하");
        }
        EmoteAnim out = new EmoteAnim(a.has("loop") && a.get("loop").getAsBoolean(), length);
        JsonObject bones = a.getAsJsonObject("bones");
        for (Bone b : Bone.values()) {
            JsonObject ch = bones == null ? null : bones.getAsJsonObject(b.key);
            if (ch == null) {
                continue;
            }
            if (ch.has("rotation")) {
                out.rotation.put(b, track(ch.getAsJsonObject("rotation")));
            }
            if (ch.has("position")) {
                out.position.put(b, track(ch.getAsJsonObject("position")));
            }
        }
        return out;
    }

    private static Track track(JsonObject frames) {
        List<Map.Entry<String, JsonElement>> list = new ArrayList<>(frames.entrySet());
        list.sort((x, y) -> Float.compare(Float.parseFloat(x.getKey()), Float.parseFloat(y.getKey())));
        float[] times = new float[list.size()];
        float[][] values = new float[list.size()][];
        for (int i = 0; i < list.size(); i++) {
            times[i] = Float.parseFloat(list.get(i).getKey());
            JsonArray v = list.get(i).getValue().getAsJsonArray();
            values[i] = new float[] {v.get(0).getAsFloat(), v.get(1).getAsFloat(), v.get(2).getAsFloat()};
        }
        if (times.length == 0) {
            throw new IllegalArgumentException("키프레임 없음");
        }
        return new Track(times, values);
    }

    /** 재생 시작 후 경과 초 → 애니 안의 시각(루프면 감아서). */
    public float localTime(float elapsed) {
        return loop ? elapsed % length : Math.min(elapsed, length);
    }

    public boolean finished(float elapsed) {
        return !loop && elapsed >= length;
    }

    /** 그 뼈대의 회전(도, Bedrock 축) — 애니가 이 뼈대를 안 건드리면 null. */
    public float[] rotation(Bone b, float t) {
        Track tr = rotation.get(b);
        return tr == null ? null : tr.sample(t);
    }

    /** 그 뼈대의 위치 오프셋(픽셀, Bedrock 축) — 없으면 null. */
    public float[] position(Bone b, float t) {
        Track tr = position.get(b);
        return tr == null ? null : tr.sample(t);
    }
}
