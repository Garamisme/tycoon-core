package kr.tycoon.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Field;
import kr.tycoon.client.features.camera.GridlinesHud;
import kr.tycoon.client.features.camera.PhotoModeController;
import kr.tycoon.client.features.camera.ZoomController;
import kr.tycoon.client.features.account.TokenRefresher;
import kr.tycoon.client.features.calc.CalcScreen;
import kr.tycoon.client.features.chat.ChatController;
import kr.tycoon.client.features.quickmenu.QuickMenuScreen;
import kr.tycoon.client.features.control.ElytraSwap;
import kr.tycoon.client.features.emote.EmoteController;
import kr.tycoon.client.features.emote.EmoteNet;
import kr.tycoon.client.features.emote.EmoteWheelScreen;
import kr.tycoon.client.features.control.ToggleSprintController;
import kr.tycoon.client.features.fishing.FishingController;
import kr.tycoon.client.features.hud.CpsCounter;
import kr.tycoon.client.features.macro.MacroController;
import kr.tycoon.client.features.hud.InfoElement;
import kr.tycoon.client.features.hud.Widgets;
import kr.tycoon.client.features.settings.ModuleSettingsScreen;
import kr.tycoon.client.features.visual.BrightnessController;
import kr.tycoon.client.features.visual.FontScaleController;
import kr.tycoon.client.features.visual.AdvancementDetails;
import kr.tycoon.client.features.visual.HealthTagController;
import kr.tycoon.client.features.visual.CustomTimeController;
import kr.tycoon.client.features.timer.TimerScreen;
import kr.tycoon.client.features.timer.TimerManager;
import kr.tycoon.client.features.whisper.WhisperScreen;
import kr.tycoon.client.features.whisper.WhisperService;
import kr.tycoon.client.features.world.ItemBeamController;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;

/**
 * ASM이 삽입하는 정적 호출의 진입점 전집합. <b>모든 메서드는 body 전체를 try-catch로 감싸고
 * 실패 시 "바닐라가 이기는" 값(가로채기형은 false)을 반환한다.</b> 모드 오류로 게임이 죽지 않게 한다.
 *
 * <p>가로채기형 훅 규약: {@code true = 이벤트 소비(바닐라 스킵)}, {@code false = 바닐라 계속}.
 */
public final class Hooks {

    private static final int GLFW_RELEASE = 0;
    private static final int GLFW_PRESS = 1;
    private static final int GLFW_KEY_ESCAPE = 256;
    private static final int GLFW_KEY_F3 = 292;
    private static boolean f3Down;

    private static volatile int quickmenuKeyCache = Integer.MIN_VALUE;
    private static volatile int zoomKeyCache = Integer.MIN_VALUE;
    private static volatile int photoKeyCache = Integer.MIN_VALUE;
    private static volatile int gridlinesKeyCache = Integer.MIN_VALUE;
    private static volatile boolean loggedClassloaders = false;

    /** H19 구간 측정용(클라 렌더 스레드 전용이라 단순 필드로 충분). */
    private static long extractStart;

    /** 라이트맵 진단 로그 주기(5초). */
    private static long lightmapDiagAt;

    /** 라이트맵 구간 진입 시점의 시계 조회 횟수(구간 내 조회 수를 빼서 구한다). */
    private static int lightmapClockBase;
    private static int lightmapClockReads;
    private static int lightmapSampled;
    private static int lightmapSkipped;

    /**
     * 사용자 지정 시간이 켜져 있을 때, 라이트맵이 <b>우리 시각으로 계산됐는지</b>를 남긴다.
     * overrides 가 0 이면 라이트맵 샘플링이 우리 시계를 아예 안 거쳤다는 뜻이고(창이 안 열렸거나
     * 다른 경로), 0보다 큰데도 화면이 그대로면 값은 갔는데 안 쓰인다는 뜻이다 — 두 경우의
     * 원인이 완전히 다르므로 추측 대신 이 줄로 가른다.
     */
    private static void logLightmapDiag(LightmapRenderState state) {
        if (!CustomTimeController.enabled()) {
            return;
        }
        // 이 구간에서 실제로 시계를 몇 번 읽었나. 0 이면 라이트맵은 시계를 아예 안 본다는 뜻이라
        // (= 속성이 다른 데서 온다) 시간 창을 넓히는 방향은 애초에 답이 아니다.
        lightmapClockReads += CustomTimeController.overrideCount() - lightmapClockBase;
        // 바닐라는 needsUpdate 가 false 면 샘플링 전에 빠져나간다 — 그 프레임의 값은 옛것이다.
        if (state != null && state.needsUpdate) {
            lightmapSampled++;
        } else {
            lightmapSkipped++;
        }
        long now = System.nanoTime();
        if (lightmapDiagAt != 0 && now - lightmapDiagAt < 5_000_000_000L) {
            return;
        }
        lightmapDiagAt = now;
        CoreLog.info("lightmap: clockReadsInside=" + lightmapClockReads
            + " sampled=" + lightmapSampled + " skipped=" + lightmapSkipped
            + " target=" + CustomTimeController.display()
            + (state == null ? " state=null"
               : " skyFactor=" + state.skyFactor + " brightness=" + state.brightness));
        lightmapClockReads = 0;
        lightmapSampled = 0;
        lightmapSkipped = 0;
        CustomTimeController.resetOverrideCount();
    }

    private static Field accumulatedDX;
    private static Field accumulatedDY;
    private static boolean reflectionInitialized = false;
    private static Field moveVectorField;
    private static boolean moveReflectionInitialized = false;

    private Hooks() {
    }

    /**
     * H1 — {@code KeyboardHandler.keyPress} HEAD.
     * 퀵메뉴 키 && 인게임 && screen==null 이면 퀵메뉴를 열고 이벤트를 소비한다.
     */
    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        try {
            if (event == null) {
                return false;
            }
            int key = event.key();
            Minecraft mc = Minecraft.getInstance();

            // ESC: 포토 모드 중이면 종료(소비 → 일시정지 메뉴가 뜨지 않게).
            if (action == GLFW_PRESS && key == GLFW_KEY_ESCAPE && PhotoModeController.isActive()) {
                PhotoModeController.toggle();
                return true;
            }

            // 줌(홀드): 아무 화면도 안 열린 인게임에서만 활성. 뗌은 항상 해제(채팅 중 눌러도 남지 않게).
            if (key == zoomGlfwKey()) {
                if (action == GLFW_PRESS) {
                    if (idleInGame(mc)) {
                        ZoomController.setZoomActive(true);
                    }
                } else if (action == GLFW_RELEASE) {
                    ZoomController.setZoomActive(false);
                }
                return false;
            }

            // 프리뷰 카메라 토글(누름): 아무 화면도 안 열린 인게임에서만. (alt-tab/채팅 중 오발동 방지)
            // 단, 이미 포토 모드면 어떤 상황에서도 끌 수 있게 허용.
            if (action == GLFW_PRESS && KeyBindings.matchesPhotoToggle(event)) {
                if (PhotoModeController.isActive() || idleInGame(mc)) {
                    PhotoModeController.toggle();
                }
                return false;
            }

            // 구도선 토글(포토 모드 중 G), 소비하지 않음.
            if (action == GLFW_PRESS && key == gridlinesGlfwKey() && PhotoModeController.isActive()) {
                PhotoModeController.toggleGridlines();
                return false;
            }

            // 클라이언트 허브(RShift): 누름 && 인게임 && screen==null → 열고 소비.
            if (action == GLFW_PRESS && KeyBindings.matchesSettings(event)) {
                if (!idleInGame(mc)) {
                    return false;
                }
                McCompat.setScreen(mc, new ModuleSettingsScreen());
                return true;
            }

            // 퀵메뉴: 누름 && 인게임 && screen==null → 열고 소비. (바닐라 조작 설정에서 리바인딩 가능)
            if (action == GLFW_PRESS && KeyBindings.matchesQuickmenu(event)) {
                if (!idleInGame(mc)) {
                    return false; // 인게임 아님/다른 화면 열림 → 미반응
                }
                logClassloadersOnce(mc);
                McCompat.setScreen(mc, new QuickMenuScreen());
                return true; // 소비
            }

            // 개별 기능 열기(기본 미지정). 열기만 — 닫기는 각 화면의 닫기 버튼/ESC (입력창 타이핑 안전).
            if (action == GLFW_PRESS && KeyBindings.matchesCalc(event) && idleInGame(mc)) {
                McCompat.setScreen(mc, new CalcScreen(null));
                return true;
            }
            if (action == GLFW_PRESS && KeyBindings.matchesTimer(event) && idleInGame(mc)) {
                McCompat.setScreen(mc, new TimerScreen(null));
                return true;
            }
            if (action == GLFW_PRESS && KeyBindings.matchesWhisper(event) && idleInGame(mc)) {
                McCompat.setScreen(mc, new WhisperScreen(null));
                return true;
            }
            if (action == GLFW_PRESS && KeyBindings.matchesMacro(event) && idleInGame(mc)) {
                McCompat.setScreen(mc, new ModuleSettingsScreen(ModuleSettingsScreen.MACRO));
                return true;
            }
            // 최근 타이머 시작: 창을 열지 않고 마지막에 쓴 설정으로 바로 하나 더 건다.
            if (action == GLFW_PRESS && KeyBindings.matchesTimerRecent(event) && idleInGame(mc)) {
                TimerManager.startRecent();
                return true;
            }

            // 단축어 지정 키: 저장해 둔 한 줄을 그대로 전송. 모듈 키들 뒤에 둬서 그쪽을 가리지 않는다.
            if (action == GLFW_PRESS && idleInGame(mc) && MacroController.tryRun(event)) {
                return true;
            }

            // 자동 달리기 토글(누름): 인게임에서만. 스프린트 키와 별개 — 상태만 뒤집는다.
            if (action == GLFW_PRESS && KeyBindings.matchesAutoSprint(event) && idleInGame(mc)) {
                ToggleSprintController.toggle();
                return false;
            }

            if (action == GLFW_PRESS && KeyBindings.matchesElytraSwap(event) && idleInGame(mc)) {
                ElytraSwap.swap();
                return true;
            }

            // F3 는 B 와 겹친다(바닐라 F3+B = 히트박스) → F3 를 누른 채면 이모트로 안 받는다.
            if (key == GLFW_KEY_F3) {
                f3Down = action != GLFW_RELEASE;
            }
            if (action == GLFW_PRESS && !f3Down && KeyBindings.matchesEmote(event) && idleInGame(mc)) {
                McCompat.setScreen(mc, new EmoteWheelScreen());
                return true;
            }

            // 밝기 조절 토글(누름): 인게임에서만. 켜면 저장된 세기값을 라이트맵에 적용.
            if (action == GLFW_PRESS && KeyBindings.matchesBrightness(event) && idleInGame(mc)) {
                BrightnessController.toggle();
                return false;
            }

            // 시간 프리셋 순환(일출→정오→일몰→자정). 포토 모드 중에도 눌러야 하므로 screen 조건만.
            if (action == GLFW_PRESS && KeyBindings.matchesTimePreset(event)
                && mc != null && mc.level != null && McCompat.screen(mc) == null) {
                CustomTimeController.cyclePreset();
                return false;
            }
            return false;
        } catch (Throwable t) {
            CoreLog.error("onKeyPress failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /**
     * 눌렀을 때 한 번 실행되는 바인드들 — 마우스 버튼에 지정된 기능을 실행한다.
     *
     * @return 이벤트를 소비해야 하면 true
     */
    private static boolean runPressBinds(Minecraft mc, java.util.function.Predicate<String> hit) {
        if (!idleInGame(mc)) {
            return false;
        }
        if (hit.test("settings")) {
            McCompat.setScreen(mc, new ModuleSettingsScreen());
            return true;
        }
        if (hit.test("quickmenu")) {
            McCompat.setScreen(mc, new QuickMenuScreen());
            return true;
        }
        if (hit.test("calc")) {
            McCompat.setScreen(mc, new CalcScreen(null));
            return true;
        }
        if (hit.test("timer")) {
            McCompat.setScreen(mc, new TimerScreen(null));
            return true;
        }
        if (hit.test("whisper")) {
            McCompat.setScreen(mc, new WhisperScreen(null));
            return true;
        }
        if (hit.test("timer_recent")) {
            TimerManager.startRecent();
            return true;
        }
        if (hit.test("camera")) {
            PhotoModeController.toggle();
            return true;
        }
        if (hit.test("autosprint")) {
            ToggleSprintController.toggle();
            return true;
        }
        if (hit.test("elytraswap")) {
            ElytraSwap.swap();
            return true;
        }
        if (hit.test("emote")) {
            McCompat.setScreen(mc, new EmoteWheelScreen());
            return true;
        }
        if (hit.test("brightness")) {
            BrightnessController.toggle();
            return true;
        }
        if (hit.test("time")) {
            CustomTimeController.cyclePreset();
            return true;
        }
        return false;
    }

    /** 아무 화면도 안 열린 인게임 상태(플레이어·월드 존재, 채팅/GUI 없음)인지. */
    private static boolean idleInGame(Minecraft mc) {
        return mc != null && mc.player != null && mc.level != null && McCompat.screen(mc) == null;
    }

    /** H4 — {@code Camera.calculateFov} 반환값 변조 (줌 FOV 보간). */
    public static float modifyFov(float vanillaFov) {
        try {
            return ZoomController.modifyFov(vanillaFov);
        } catch (Throwable t) {
            CoreLog.error("modifyFov failed", t);
            return vanillaFov; // 바닐라가 이기게
        }
    }

    /** H13 — {@code SoundEngine.calculateVolume(SoundInstance)} 반환값 변조. 낚시 소리 볼륨 조절. */
    public static float modifyFishingVolume(float vanillaVolume, SoundInstance instance) {
        long t0 = HookProfiler.start();
        try {
            return FishingController.modifyVolume(vanillaVolume, instance);
        } catch (Throwable t) {
            CoreLog.error("modifyFishingVolume failed", t);
            return vanillaVolume; // 바닐라가 이기게
        } finally {
            HookProfiler.end("H13.sound", t0);
        }
    }

    /**
     * H15 — {@code SoundEngine.play(SoundInstance)} 의 인자 재작성.
     * play() 는 H13(calculateVolume(SoundInstance))을 거치지 않으므로, 재생 직전 여기서
     * 낚시 소리의 볼륨을 실제로 낮춘다. 항상 같은 인스턴스를 그대로 돌려준다.
     */
    public static SoundInstance prepareSound(SoundInstance instance) {
        long t0 = HookProfiler.start();
        try {
            return FishingController.prepareVolume(instance);
        } catch (Throwable t) {
            CoreLog.error("prepareSound failed", t);
            return instance; // 바닐라가 이기게
        } finally {
            HookProfiler.end("H15.soundPlay", t0);
        }
    }

    /** H7 — {@code MouseHandler.onScroll} HEAD. 포토 모드 중이면 오빗 거리, 아니면 줌 배율. 소비 시 핫바 차단. */
    public static boolean onScroll(long window, double xScroll, double yScroll) {
        try {
            if (PhotoModeController.isActive()) {
                return PhotoModeController.onScroll(yScroll);
            }
            return ZoomController.onScroll(yScroll);
        } catch (Throwable t) {
            CoreLog.error("onScroll failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H6 — {@code MouseHandler.turnPlayer} HEAD. 포토 모드 중 마우스 delta를 카메라에 반영하고 소비. */
    public static boolean onTurnPlayer(MouseHandler self, double partialTick) {
        try {
            if (!PhotoModeController.isActive()) {
                return false;
            }
            initTurnReflection();
            if (accumulatedDX != null && accumulatedDY != null && self != null) {
                double dx = accumulatedDX.getDouble(self);
                double dy = accumulatedDY.getDouble(self);
                accumulatedDX.setDouble(self, 0.0); // 소비했으므로 누적값 리셋
                accumulatedDY.setDouble(self, 0.0);
                PhotoModeController.applyMouseDelta(dx, dy);
            }
            return true; // 소비: 플레이어 회전/회전 패킷 미발생
        } catch (Throwable t) {
            CoreLog.error("onTurnPlayer failed", t);
            return false; // 바닐라가 이기게
        }
    }

    // H5 — 포토 모드 중 Camera.setRotation/getMaxZoom 인자를 절대각도/오빗 거리로 대체(passthrough).

    public static float photoYaw(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.camYaw() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    public static float photoPitch(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.camPitch() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    public static float photoOrbitDistance(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.orbitDistance() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    private static void initTurnReflection() {
        if (reflectionInitialized) {
            return;
        }
        reflectionInitialized = true;
        try {
            accumulatedDX = MouseHandler.class.getDeclaredField("accumulatedDX");
            accumulatedDX.setAccessible(true);
            accumulatedDY = MouseHandler.class.getDeclaredField("accumulatedDY");
            accumulatedDY.setAccessible(true);
        } catch (Throwable t) {
            CoreLog.error("turnPlayer field reflection failed", t);
        }
    }

    private static void initMoveReflection() {
        if (moveReflectionInitialized) {
            return;
        }
        moveReflectionInitialized = true;
        try {
            moveVectorField = ClientInput.class.getDeclaredField("moveVector");
            moveVectorField.setAccessible(true);
        } catch (Throwable t) {
            CoreLog.error("moveVector field reflection failed", t);
        }
    }

    /** 구도선 토글 키의 GLFW 코드 (설정값 "key.keyboard.g" 등을 1회 해석·캐시). */
    public static int gridlinesGlfwKey() {
        int c = gridlinesKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.gridlines).getValue();
            } catch (Throwable t) {
                CoreLog.error("gridlines key resolve failed, defaulting to G(71)", t);
                c = 71; // GLFW_KEY_G
            }
            gridlinesKeyCache = c;
        }
        return c;
    }

    /** H9 — {@code MouseHandler.onButton} HEAD. 마우스에 지정된 기능 실행(소비) + CPS 계수. */
    public static boolean onMouseButton(long window, MouseButtonInfo info, int action) {
        try {
            Minecraft mc = Minecraft.getInstance();
            // 마우스 버튼에 지정된 기능(사이드 버튼·우클릭 등)을 키보드와 같은 경로로 실행한다.
            // ⚠ 실행했으면 반드시 소비한다 — 안 그러면 우클릭이 아이템 사용까지 같이 해버린다.
            if (info != null && action == GLFW_PRESS
                && runPressBinds(mc, id -> KeyBindings.matchesMouse(id, info))) {
                return true;
            }
            // CPS: 누름만 센다(홀드 = 1회). 화면이 열린 상태의 UI 클릭은 세지 않는다.
            if (info != null && action == GLFW_PRESS && idleInGame(mc)) {
                CpsCounter.onClick(info.button());
            }
            return false;
        } catch (Throwable t) {
            CoreLog.error("onMouseButton failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H2 — {@code Minecraft.tick} TAIL. 타이머 갱신 + 프리뷰 카메라 관전자 자동 해제 + 키바인딩 등록/감시. */
    public static void onClientTick() {
        long t0 = HookProfiler.start();
        try {
            ClassPreloader.ensurePreloaded(); // 지연 로딩 레이스(jar 교체 시 ZipException) 방지 — 1회
            TimerManager.update();
            long a = HookProfiler.start();
            Widgets.tick();   // 위젯 표본(시스템·속도·아이템 개수) — 렌더에서 측정하지 않으려고
            HookProfiler.end("H2.widgetTick", a);
            PhotoModeController.tick();
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                a = HookProfiler.start();
                KeyBindings.tick(mc);
                HookProfiler.end("H2.keyBinds", a);
                ToggleSprintController.tick(mc);
                a = HookProfiler.start();
                FishingController.tick(mc);   // 모듈이 꺼져 있으면 첫 줄에서 빠져나간다
                HookProfiler.end("tick.fishing", a);
                TokenRefresher.tick(mc);      // 1분에 한 번만 본다
                a = HookProfiler.start();
                EmoteController.tick(mc);     // 재생 중인 이모트가 없으면 첫 줄에서 빠져나간다
                EmoteNet.tick(mc);            // 공유가 꺼져 있거나 같은 방이면 비교 몇 번으로 끝난다
                HookProfiler.end("tick.emote", a);
            }
        } catch (Throwable t) {
            CoreLog.error("onClientTick failed", t);
        } finally {
            HookProfiler.end("H2.tick", t0);
        }
    }

    /**
     * H21 — {@code LightmapRenderStateExtractor.extract} HEAD. 라이트맵 구간의 시간 창을 연다.
     * 소비하지 않는다(항상 false).
     */
    public static boolean onLightmapExtractBegin(LightmapRenderStateExtractor self,
                                                 LightmapRenderState state, float partialTick) {
        try {
            // 라이트맵이 '자기 구간 안에서' 시계를 몇 번 읽는지 재려고 기준점을 잡는다.
            lightmapClockBase = CustomTimeController.overrideCount();
            CustomTimeController.beginTimedRender();
            if (CustomTimeController.enabled()) {
                forceLightmapResample(self);
            }
        } catch (Throwable t) {
            CoreLog.error("onLightmapExtractBegin failed", t);
        }
        return false;
    }

    private static Field lightmapNeedsUpdate;
    private static boolean lightmapReflectionInit;
    /** 밝기를 끈 직후 한 프레임만 라이트맵 갱신을 강제하려고 직전 상태를 기억한다. */
    private static boolean brightnessWasOn;

    /**
     * 라이트맵을 이번 프레임에 다시 샘플링하게 만든다.
     *
     * <p>바닐라는 자기 {@code needsUpdate} 가 서 있을 때만 속성을 다시 읽고, 아니면 값을 그대로
     * 재사용한다. 그래서 사용자 지정 시간을 <b>도중에 켜면</b> 아무도 그 플래그를 세우지 않아
     * 옛 밝기가 계속 남는다(첫 입장에는 어차피 전부 dirty 라 우연히 먹었다). 모듈이 켜져 있는
     * 동안에는 매 프레임 세워 우리 시각으로 다시 계산하게 한다.
     */
    private static void forceLightmapResample(LightmapRenderStateExtractor extractor) {
        if (!lightmapReflectionInit) {
            lightmapReflectionInit = true;
            try {
                lightmapNeedsUpdate =
                    LightmapRenderStateExtractor.class.getDeclaredField("needsUpdate");
                lightmapNeedsUpdate.setAccessible(true);
            } catch (Throwable t) {
                CoreLog.error("lightmap needsUpdate reflection failed", t);
            }
        }
        if (lightmapNeedsUpdate == null || extractor == null) {
            return;
        }
        try {
            lightmapNeedsUpdate.setBoolean(extractor, true);
        } catch (Throwable ignored) {
            // 못 세워도 게임은 정상 — 밝기만 갱신이 늦을 뿐이다
        }
    }

    /** H12 — {@code LightmapRenderStateExtractor.extract} TAIL. 밝기 조절 적용 + 시간 창 닫기. */
    public static void onLightmapExtract(LightmapRenderState state) {
        long t0 = HookProfiler.start();
        try {
            CustomTimeController.endTimedRender();
            logLightmapDiag(state);
            if (state != null) {
                boolean on = BrightnessController.isActive();
                if (on) {
                    state.brightness = BrightnessController.targetBrightness();
                    state.needsUpdate = true;
                } else if (brightnessWasOn) {
                    // ⚠ 끄는 순간 한 프레임은 갱신을 강제해야 한다. 안 그러면 바닐라가 라이트맵을
                    // 다시 구울 이유가 없어 **마지막으로 적용한 밝기가 화면에 그대로 남는다**
                    // (스위치를 꺼도 안 꺼진 것처럼 보이던 원인).
                    state.needsUpdate = true;
                }
                brightnessWasOn = on;
                if (Config.get().visual.noDarkness) {
                    state.darknessEffectScale = 0.0F; // 어둠 효과의 화면 맥동 (안개는 H25)
                }
            }
        } catch (Throwable t) {
            CoreLog.error("onLightmapExtract failed", t);
        } finally {
            HookProfiler.end("H12.lightmap", t0);
        }
    }

    /** H3 — {@code Gui.extractRenderState} TAIL. 화면 위젯 전부 + 포토 모드 구도선. */
    public static void onHudRender(GuiGraphicsExtractor graphics) {
        long t0 = HookProfiler.start();
        try {
            // 위젯은 반드시 이 진입점 하나로만 그린다(개별 예외 격리는 Widgets 안에서).
            Widgets.renderAll(graphics);
            long a = HookProfiler.start();
            GridlinesHud.render(graphics);
            HookProfiler.end("H3.gridlines", a);
        } catch (Throwable t) {
            CoreLog.error("onHudRender failed", t);
        } finally {
            HookProfiler.end("H3.hudRender", t0);
        }
    }

    /**
     * H16 — {@code Gui.extractEffects} HEAD. 우리 물약 효과 HUD가 켜져 있으면 바닐라 물약 아이콘
     * 표시를 소비한다(같은 정보가 화면 두 곳에 나오지 않게). 꺼져 있으면 바닐라 그대로.
     */
    public static boolean onExtractEffects(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        try {
            return InfoElement.POTION.cfg().enabled;
        } catch (Throwable t) {
            CoreLog.error("onExtractEffects failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /**
     * H19 — {@code GameRenderer.extract} HEAD. <b>화면 상태를 뽑는 구간 전체</b>의 시작을 표시한다.
     * 하늘·라이트맵·안개·구름 render state 가 전부 이 안에서 만들어지므로, 여기서만 시계를
     * 갈아끼우면(H20) 화면 환경이 한 시각으로 일관되게 나온다. <b>소비하지 않는다</b>(항상 false).
     */
    public static boolean onExtractBegin(DeltaTracker delta, boolean renderLevel) {
        try {
            // 구간 전체를 잰다. 사용자 지정 시간이 켜지면 이 안의 시계 조회 결과가 달라져
            // 바닐라의 속성 샘플러 캐시가 빗나갈 수 있다 — 그 비용이 여기 잡힌다.
            extractStart = HookProfiler.start();
            CustomTimeController.beginTimedRender();
        } catch (Throwable t) {
            CoreLog.error("onExtractBegin failed", t);
        }
        return false;
    }

    /** H19 — {@code GameRenderer.extract} TAIL. 구간 종료 → 이후 모든 시계 조회는 서버 시간. */
    public static void onExtractEnd() {
        try {
            CustomTimeController.endTimedRender();
        } catch (Throwable t) {
            CoreLog.error("onExtractEnd failed", t);
        } finally {
            // 모듈 상태별로 라벨을 갈라 둔다 — 한 세션에서 껐다 켜기만 하면 두 수치가 같이 남아
            // "우리가 느리게 만든 건가"를 A/B 로 바로 가를 수 있다. 라벨은 상수라 할당이 없다.
            HookProfiler.end(CustomTimeController.enabled()
                ? "H19.extract.timeON" : "H19.extract.timeOFF", extractStart);
        }
    }

    /**
     * H20 — {@code ClientClockManager.getTotalTicks} 반환값 변조. 하늘을 그리는 동안에만
     * 우리 시각을 돌려준다(그 밖에서는 서버 시간 그대로 — 광원·스폰·농사 전부 영향 없음).
     */
    public static long skyClockTime(long vanillaTicks) {
        try {
            return CustomTimeController.clockTime(vanillaTicks);
        } catch (Throwable t) {
            return vanillaTicks; // 바닐라가 이기게
        }
    }

    /**
     * H23 — {@code LevelRenderer.submitEntities} TAIL. 엔티티 제출 직후(= 월드 렌더 말미, GUI 이전).
     * 떨어진 아이템 위에 <b>바닐라 신호기 빔</b>을 같은 방식으로 제출한다.
     */
    public static void onSubmitEntities(PoseStack pose, SubmitNodeCollector collector) {
        long t0 = HookProfiler.start();
        try {
            ItemBeamController.submitBeams(pose, collector);
        } catch (Throwable t) {
            CoreLog.error("onSubmitEntities failed", t);
        } finally {
            HookProfiler.end("H23.itemBeams", t0);
        }
    }

    /**
     * H25 — {@code MobEffectFogEnvironment.isApplicable} RETURN. 어둠 안개를 "해당 없음"으로 돌린다.
     * 안개 설정·안개색·밝기 보정이 전부 이 판정 뒤에 있어 한 곳으로 셋 다 꺼진다.
     * Darkness 쪽은 이 메서드를 오버라이드하지 않아 부모를 후킹한다.
     */
    public static boolean fogApplicable(boolean applicable,
            net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment self) {
        return applicable && !(Config.get().visual.noDarkness
            && self instanceof net.minecraft.client.renderer.fog.environment.DarknessFogEnvironment);
    }

    /**
     * H26 — {@code Enchantment.getFullname} RETURN. 만렙(이상)이면 노랑, 아니면 초록. 저주는 빨강 그대로.
     * 루트 스타일만 바꾼다 — 뒤에 붙는 레벨 숫자는 자식이라 색을 물려받는다.
     */
    public static net.minecraft.network.chat.Component enchantName(net.minecraft.network.chat.Component name,
            net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> holder, int level) {
        try {
            if (Config.get().visual.enchantColors
                    && name instanceof net.minecraft.network.chat.MutableComponent m
                    && !holder.is(net.minecraft.tags.EnchantmentTags.CURSE)) {
                m.withStyle(level >= holder.value().getMaxLevel()
                    ? net.minecraft.ChatFormatting.YELLOW : net.minecraft.ChatFormatting.GREEN);
            }
        } catch (Throwable t) {
            CoreLog.error("enchantName failed", t);
        }
        return name;
    }

    /** H28 — {@code AccountProfileKeyPairManager.fetchProfileKeyPair} 인자. IO 스레드에서 불린다. */
    public static com.mojang.authlib.minecraft.UserApiService profileKeyApi(
            com.mojang.authlib.minecraft.UserApiService original) {
        try {
            return TokenRefresher.profileKeyApi(original);
        } catch (Throwable t) {
            CoreLog.error("profileKeyApi failed", t);
            return original;
        }
    }

    /** H29 — {@code User.getAccessToken} RETURN. 서버 접속 인증이 쓴다. */
    public static String accessToken(String original) {
        try {
            return TokenRefresher.accessToken(original);
        } catch (Throwable t) {
            CoreLog.error("accessToken failed", t);
            return original;
        }
    }

    /** H30 — {@code AdvancementWidget.setProgress} HEAD. 진행도를 받아 두기만 한다(소비 안 함). */
    public static boolean onAdvancementProgress(
            net.minecraft.client.gui.screens.advancements.AdvancementWidget widget,
            net.minecraft.advancements.AdvancementProgress progress) {
        try {
            AdvancementDetails.onProgress(widget, progress);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementProgress failed", t);
        }
        return false;
    }

    /** H31 — {@code AdvancementWidget.extractHover} TAIL. */
    public static void onAdvancementHover(net.minecraft.client.gui.screens.advancements.AdvancementWidget widget,
                                          GuiGraphicsExtractor g, int x, int y, float fade, int left, int top) {
        AdvancementDetails.onHover(widget);
    }

    /** H33 — {@code AdvancementWidget.<init>} TAIL. 제목·설명(private)을 받아 둔다. */
    public static void onAdvancementWidget(net.minecraft.client.gui.screens.advancements.AdvancementWidget widget,
                                           net.minecraft.advancements.DisplayInfo display) {
        try {
            AdvancementDetails.onCreate(widget, display);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementWidget failed", t);
        }
    }

    /** H36 — {@code AdvancementsScreen.<init>(ClientAdvancements, Screen)} TAIL. 연 화면을 기억한다. */
    public static void onAdvancementsScreenCreate(
            net.minecraft.client.gui.screens.advancements.AdvancementsScreen screen,
            net.minecraft.client.gui.screens.Screen openedFrom) {
        try {
            AdvancementDetails.onScreenCreate(screen, openedFrom);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementsScreenCreate failed", t);
        }
    }

    /** H34 — {@code AdvancementsScreen.mouseClicked} RETURN. 결과는 그대로 돌려준다. */
    public static boolean onAdvancementsClick(boolean handled, net.minecraft.client.input.MouseButtonEvent e) {
        try {
            return AdvancementDetails.onMouseClicked(handled, e);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementsClick failed", t);
            return handled;
        }
    }

    /** H35 — {@code AdvancementsScreen.mouseReleased} RETURN. 제자리 클릭이면 자세히 보기. */
    public static boolean onAdvancementsRelease(boolean handled, net.minecraft.client.input.MouseButtonEvent e) {
        try {
            return AdvancementDetails.onMouseReleased(handled, e);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementsRelease failed", t);
            return handled;
        }
    }

    /** H32 — {@code AdvancementsScreen.extractRenderState} TAIL. 화면 좌표계라 여기서 툴팁을 띄운다. */
    public static void onAdvancementsScreen(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        try {
            AdvancementDetails.onScreenRender(g, mouseX, mouseY);
        } catch (Throwable t) {
            CoreLog.error("onAdvancementsScreen failed", t);
        }
    }

    /** H37 — {@code HumanoidModel.setupAnim} TAIL. 이모트 중인 플레이어(와 그 갑옷)의 뼈대를 덮어쓴다. */
    public static void onHumanoidPose(net.minecraft.client.model.HumanoidModel<?> self,
                                      net.minecraft.client.renderer.entity.state.HumanoidRenderState state) {
        long t0 = HookProfiler.start();
        try {
            EmoteController.apply(self, state);
        } catch (Throwable t) {
            CoreLog.error("onHumanoidPose failed", t);
        } finally {
            HookProfiler.end("H37.pose", t0);
        }
    }

    /** H27 — {@code EntityRenderer.extractRenderState} TAIL. 머리 위 남은 체력. */
    public static void onEntityExtract(net.minecraft.world.entity.Entity entity,
                                       net.minecraft.client.renderer.entity.state.EntityRenderState state,
                                       float partialTick) {
        try {
            HealthTagController.apply(entity, state, partialTick);
        } catch (Throwable t) {
            CoreLog.error("onEntityExtract failed", t);
        }
    }

    /**
     * H24 — {@code TrueTypeGlyphProviderDefinition} 생성자의 size 인자 재작성.
     * 리소스팩이 정한 글꼴 크기에 사용자 배율을 곱한다(리소스를 읽을 때만 호출된다).
     */
    public static float fontSize(float size, net.minecraft.resources.Identifier location) {
        try {
            return FontScaleController.apply(size, location);
        } catch (Throwable t) {
            CoreLog.error("fontSize failed", t);
            return size; // 바닐라가 이기게
        }
    }

    /** H10 — {@code GameRenderer.render} TAIL. 프레임 끝 정리. */
    public static void onFrameEnd() {
        long t0 = HookProfiler.start();
        try {
            // 하늘 렌더가 예외로 끊겼어도 깃발이 프레임을 넘어가지 않게(게임 전체가 가짜 시간을 보는 사고 방지).
            CustomTimeController.clearFlag();
        } catch (Throwable t) {
            CoreLog.error("onFrameEnd failed", t);
        } finally {
            HookProfiler.end("H10.frameEnd", t0);
        }
    }

    /**
     * H11 — {@code ChatComponent.addMessage} TAIL 관찰. 귓속말 라인을 파싱해 대화방에 반영(바닐라 채팅은 그대로).
     * <b>서버 시스템 메시지(SYSTEM_SERVER)만</b> 처리한다 — 플레이어 공개채팅으로 귓속말/이름 라인을
     * 위조하는 것을 차단(보안). 플러그인 귓속말은 [System] 태그(SYSTEM_SERVER)로 도착한다.
     */
    public static void onChatMessage(Component message, GuiMessageSource source) {
        try {
            if (message == null || source != GuiMessageSource.SYSTEM_SERVER) {
                return;
            }
            // 타임스탬프를 붙였다면 떼고 원문으로 판다(파서가 앞머리에 걸리지 않게).
            WhisperService.onChatLine(ChatController.undecorate(message.getString()));
        } catch (Throwable t) {
            CoreLog.error("onChatMessage failed", t);
        }
    }

    // H17 — ChatComponent 의 private 크기 계산 3종(getWidth/getHeight/getScale) 반환값 변조.
    // 모듈이 꺼져 있으면 바닐라 값을 그대로 돌려주므로 픽셀 단위로 동일하다.

    public static int chatWidth(int vanilla) {
        try {
            return ChatController.width(vanilla);
        } catch (Throwable t) {
            return vanilla; // 바닐라가 이기게
        }
    }

    public static int chatHeight(int vanilla) {
        try {
            return ChatController.height(vanilla);
        } catch (Throwable t) {
            return vanilla;
        }
    }

    public static double chatScale(double vanilla) {
        try {
            return ChatController.scale(vanilla);
        } catch (Throwable t) {
            return vanilla;
        }
    }

    /**
     * H18 — {@code ChatComponent.addMessage} 의 Component 인자 재작성(타임스탬프).
     * <b>표시 계층 전용</b> — 이미 도착한 줄의 앞머리만 바꾼다. 전송·서명 경로와 무관하다.
     */
    public static Component decorateChatLine(Component line) {
        try {
            return ChatController.decorate(line);
        } catch (Throwable t) {
            CoreLog.error("decorateChatLine failed", t);
            return line; // 바닐라가 이기게
        }
    }

    /** H8 — {@code KeyboardInput.tick} TAIL. 포토 모드 중 WASD 이동을 카메라 기준으로 회전. */
    public static void onMovementInput(KeyboardInput self) {
        try {
            if (!PhotoModeController.isActive() || self == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) {
                return;
            }
            LocalPlayer player = mc.player;
            // R6: 수영/엘리트라/탈것 상태에서는 바이패스(바닐라 이동)
            if (player.isSwimming() || player.isFallFlying() || player.isPassenger()) {
                return;
            }
            initMoveReflection();
            if (moveVectorField == null) {
                return;
            }
            Vec2 v = (Vec2) moveVectorField.get(self);
            if (v == null || (v.x == 0f && v.y == 0f)) {
                return;
            }
            double delta = Math.toRadians(PhotoModeController.camYaw() - player.getYRot());
            double cos = Math.cos(delta);
            double sin = Math.sin(delta);
            float nx = (float) (v.x * cos - v.y * sin);
            float ny = (float) (v.x * sin + v.y * cos);
            moveVectorField.set(self, new Vec2(nx, ny));
        } catch (Throwable t) {
            CoreLog.error("onMovementInput failed", t);
        }
    }

    /** 퀵메뉴 키의 GLFW 코드 (설정값 "key.keyboard.c" 등을 InputConstants로 1회 해석·캐시). */
    public static int quickmenuGlfwKey() {
        int c = quickmenuKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.quickmenu).getValue();
            } catch (Throwable t) {
                CoreLog.error("quickmenu key resolve failed, defaulting to C(67)", t);
                c = 67; // GLFW_KEY_C
            }
            quickmenuKeyCache = c;
        }
        return c;
    }

    /**
     * 설정에서 키를 다시 바인딩했을 때 해석 캐시를 버린다.
     * (KeyBindings 가 config 에 쓴 직후 호출 — 없으면 재시작 전까지 옛 키가 먹는다.)
     */
    public static void invalidateKeyCaches() {
        quickmenuKeyCache = Integer.MIN_VALUE;
        zoomKeyCache = Integer.MIN_VALUE;
        photoKeyCache = Integer.MIN_VALUE;
        gridlinesKeyCache = Integer.MIN_VALUE;
    }

    /** 줌 키의 GLFW 코드 (설정값 "key.keyboard.z" 등을 1회 해석·캐시). */
    public static int zoomGlfwKey() {
        int c = zoomKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.zoom).getValue();
            } catch (Throwable t) {
                CoreLog.error("zoom key resolve failed, defaulting to Z(90)", t);
                c = 90; // GLFW_KEY_Z
            }
            zoomKeyCache = c;
        }
        return c;
    }

    /** 포토 모드 토글 키의 GLFW 코드 (설정값 "key.keyboard.left.alt" 등을 1회 해석·캐시). */
    public static int photoToggleGlfwKey() {
        int c = photoKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.photoToggle).getValue();
            } catch (Throwable t) {
                CoreLog.error("photo toggle key resolve failed, defaulting to LEFT_ALT(342)", t);
                c = 342; // GLFW_KEY_LEFT_ALT
            }
            photoKeyCache = c;
        }
        return c;
    }

    private static void logClassloadersOnce(Minecraft mc) {
        if (loggedClassloaders) {
            return;
        }
        loggedClassloaders = true;
        CoreLog.info("classloaders - Minecraft=" + mc.getClass().getClassLoader()
            + " Hooks=" + Hooks.class.getClassLoader());
    }
}
