package kr.tycoon.client.features.hud;

import kr.tycoon.client.I18n;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.features.world.ItemBeamController;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** HUD에 표시할 정보 요소. 각각이 독립 모듈이며 자체 위치/투명도/크기를 갖는다. */
public enum InfoElement {
    FPS("FPS", "hud_fps"),
    CLOCK("실시간 시계", "hud_clock"),
    GAME_TIME("인게임 시각", "hud_gametime"),
    PING("핑", "hud_ping"),
    SYSTEM("시스템", "hud_system"),
    POTION("물약 효과", "hud_potion"),
    ARMOR("장비 내구도", "hud_armor"),
    TOOL("도구 내구도", "hud_tool"),
    SPEED("이동 속도", "hud_speed"),
    HELD_COUNT("아이템 개수", "hud_held"),
    SLOTS("남은 슬롯 · 화살", "inventory"),
    ITEM_NAME("아이템 이름", "beam");

    /** 증폭 레벨 표기(0=I 은 생략). 바닐라와 같은 로마숫자. */
    private static final String[] ROMAN = {"", " II", " III", " IV", " V"};

    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm");

    /**
     * 남은 화살 줄에 쓰는 아이콘. 표시 전용이라 하나를 계속 재사용한다.
     *
     * <p><b>클래스 초기화 때 만들지 않는다.</b> {@code new ItemStack(...)} 은 아이템 레지스트리의
     * 컴포넌트가 묶인 뒤라야 만들 수 있는데, 이 enum 이 언제 처음 로드될지는 호출 순서에 달려
     * 있다(실제로 첫 틱에 초기화되면서 "Components not bound yet" 으로 클래스가 통째로 죽었고,
     * 그 뒤 HUD·허브가 전부 열리지 않았다). 실제로 그릴 때 만들면 그 시점은 항상 안전하다.
     */
    private static ItemStack arrowIcon;

    private static ItemStack arrowIcon() {
        if (arrowIcon == null) {
            arrowIcon = new ItemStack(Items.ARROW);
        }
        return arrowIcon;
    }

    private final String label;
    private final String moduleId;

    InfoElement(String label, String moduleId) {
        this.label = label;
        this.moduleId = moduleId;
    }

    public String label() {
        return I18n.tr(label);
    }

    /** 허브 모듈 카드의 id. 이 요소의 모듈은 이 id 하나로 식별된다. */
    public String moduleId() {
        return moduleId;
    }

    /** 가로/세로 배치 선택이 의미 있는 요소(아이콘 목록형). */
    public boolean supportsLayout() {
        return this == ARMOR || this == TOOL;
    }

    /**
     * 지금 실제로 가로로 그릴 것인가. 남은 슬롯·화살은 두 줄이 아니라 <b>항상 나란히</b> 놓는다
     * (인벤토리 격자 위에 얹히는 한 줄짜리 정보라서).
     */
    public boolean horizontal() {
        return this == SLOTS || (supportsLayout() && cfg().horizontal);
    }

    /**
     * 아이콘 줄로 그리는 요소인가. 배치 화면에서 값이 없을 때(갑옷 미착용 등) 이름 한 줄로 대신하면
     * 실제와 크기가 달라 위치·크기를 제대로 못 잡는다 — 그래서 이런 요소는 <b>같은 크기의 자리표시
     * 아이콘</b>을 쓴다. 반대로 글자형(FPS·시계·타이머)은 숫자만 보면 구분이 안 되니 이름으로 쓴다.
     */
    public boolean iconBased() {
        return this == ARMOR || this == TOOL || this == SLOTS || this == HELD_COUNT
            || this == ITEM_NAME;
    }

    /**
     * 값이 없을 때 배치 화면이 쓰는 자리표시 — 실제 렌더와 같은 줄 수·같은 크기.
     *
     * <p>스택은 <b>처음 쓸 때</b> 만들어 캐시한다. 정적 초기화에서 만들면 클래스가 언제
     * 로드되느냐에 따라 레지스트리 바인딩 전일 수 있고, 그러면 그 클래스가 통째로 죽는다
     * (StaticInitSafetyTest 가 이 패턴을 막는다).
     */
    List<HudRow> placeholderRows() {
        return PLACEHOLDERS.computeIfAbsent(this, InfoElement::buildPlaceholder);
    }

    private static final java.util.Map<InfoElement, List<HudRow>> PLACEHOLDERS =
        new java.util.EnumMap<>(InfoElement.class);

    private static List<HudRow> buildPlaceholder(InfoElement e) {
        return switch (e) {
            case ARMOR -> List.of(
                new HudRow(new ItemStack(Items.IRON_HELMET), "165"),
                new HudRow(new ItemStack(Items.IRON_CHESTPLATE), "528"),
                new HudRow(new ItemStack(Items.IRON_LEGGINGS), "105"),
                new HudRow(new ItemStack(Items.IRON_BOOTS), "481"));
            case TOOL -> List.of(
                new HudRow(new ItemStack(Items.IRON_SWORD), "59"),
                new HudRow(new ItemStack(Items.IRON_PICKAXE), "131"));
            case HELD_COUNT -> List.of(new HudRow(new ItemStack(Items.COBBLESTONE), "64"));
            case ITEM_NAME -> List.of(new HudRow(new ItemStack(Items.DIAMOND), I18n.tr("다이아몬드 ×3")));
            default -> List.of(HudRow.of(e.label()));
        };
    }

    /** 켤 때 왼쪽 위 스택 규칙(이미 있는 HUD 아래 자동 배치)을 따르는가. 화면 특정 위치에 붙는 것은 제외. */
    public boolean autoStacks() {
        return this != ARMOR && this != TOOL && this != HELD_COUNT;
    }

    /** 이 요소의 설정(표시 여부·배치). */
    public HudConfig.Elem cfg() {
        return cfg(Config.get().hud);
    }

    /** 주어진 Hud 설정 뭉치에서 이 요소의 항목. {@code new HudConfig()} 를 넘기면 기본값. */
    public HudConfig.Elem cfg(HudConfig h) {
        return switch (this) {
            case FPS -> h.fps;
            case CLOCK -> h.clock;
            case GAME_TIME -> h.gameTime;
            case PING -> h.ping;
            case SYSTEM -> h.system;
            case POTION -> h.potion;
            case ARMOR -> h.armor;
            case TOOL -> h.tool;
            case SPEED -> h.speed;
            case HELD_COUNT -> h.heldCount;
            case SLOTS -> h.slots;
            case ITEM_NAME -> h.itemName;
        };
    }

    /** 인벤토리 모듈 묶음인가 — 27칸 격자와 함께 홀드 키 모드를 따른다. */
    public boolean inInventoryGroup() {
        return this == SLOTS;
    }

    /** 표시할 줄들. 비어 있으면 그리지 않는다. */
    public List<HudRow> rows(Minecraft mc) {
        return switch (this) {
            case FPS -> List.of(HudRow.of(mc.getFps() + " FPS"));
            case CLOCK -> List.of(HudRow.of(LocalTime.now().format(CLOCK_FMT)));
            case GAME_TIME -> gameTimeRows(mc);
            case PING -> pingRows(mc);
            case SYSTEM -> systemRows();
            case POTION -> potionRows(mc);
            case ARMOR -> armorRows(mc);
            case TOOL -> toolRows(mc);
            case SPEED -> speedRows();
            case HELD_COUNT -> heldRows(mc);
            case SLOTS -> slotRows(mc);
            case ITEM_NAME -> itemNameRows();
        };
    }

    /** 바라보는(웅크리면 가장 가까운) 떨어진 아이템의 이름. 없으면 줄이 없어 위젯이 숨는다. */
    private static List<HudRow> itemNameRows() {
        ItemEntity e = ItemBeamController.focused();
        if (e == null) {
            return List.of();
        }
        ItemStack stack = e.getItem();
        String name = stack.getHoverName().getString();
        if (stack.getCount() > 1) {
            name = name + " ×" + stack.getCount();
        }
        return List.of(new HudRow(stack, name));
    }

    /**
     * 남은 인벤토리 칸 + 소지 화살(가로 배치). 화살이 없으면 화살 줄은 만들지 않는다.
     *
     * <p>화살은 <b>화면 안쪽</b>으로 붙인다 — 위젯이 화면 왼쪽에 있으면 오른쪽에, 오른쪽에 있으면
     * 왼쪽에. 바깥쪽에 붙으면 화면 가장자리로 밀려 잘린다.
     */
    private static List<HudRow> slotRows(Minecraft mc) {
        if (mc.player == null) {
            return List.of();
        }
        Inventory inv = mc.player.getInventory();
        HudRow slots = HudRow.of(I18n.tr("빈 칸 ") + InventoryHud.emptySlots(inv));
        int arrows = InventoryHud.arrows(inv);
        if (arrows <= 0) {
            return List.of(slots);
        }
        // 글자 '화살' 대신 화살 아이템 아이콘 + 개수 (핫바와 같은 바닐라 아이템 렌더)
        HudRow arrowRow = new HudRow(arrowIcon(), Integer.toString(arrows));
        return SLOTS.cfg().x <= 0.5 ? List.of(slots, arrowRow) : List.of(arrowRow, slots);
    }

    /** 값은 H2에서 표본화한 것을 읽기만 한다(수평 성분·이동평균은 SpeedTracker 책임). */
    private static List<HudRow> speedRows() {
        HudConfig.Speed c = Config.get().hud.speed;
        double v = SpeedTracker.blocksPerSecond();
        if (c.unit == 1) {
            v *= 3.6;   // 1블록 = 1m → km/h
        }
        String txt = String.format("%." + Math.max(0, Math.min(2, c.decimals)) + "f", v);
        if (c.showUnit) {
            txt += c.unit == 1 ? " km/h" : " b/s";
        }
        return List.of(HudRow.of(txt));
    }

    /** 손에 든 아이템의 인벤토리 전체 합계(+ 최근 증감). 손이 비면 줄이 없어 위젯이 자동으로 숨는다. */
    private static List<HudRow> heldRows(Minecraft mc) {
        if (mc.player == null || !HeldCountTracker.hasItem()) {
            return List.of();
        }
        String txt = Integer.toString(HeldCountTracker.total());
        int d = HeldCountTracker.recentDelta();
        if (d != 0) {
            txt += d > 0 ? "  +" + d : "  " + d;
        }
        return List.of(new HudRow(mc.player.getInventory().getSelectedItem(), txt));
    }

    private static List<HudRow> pingRows(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) {
            return List.of();
        }
        PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
        if (info == null) {
            return List.of();   // 아직 플레이어 목록이 안 온 순간
        }
        return List.of(HudRow.of(info.getLatency() + " ms"));
    }

    /** 값은 H2에서 샘플링한 것을 읽기만 한다 (매 프레임 CPU 측정 금지). */
    private static List<HudRow> systemRows() {
        List<HudRow> out = new ArrayList<>();
        out.add(HudRow.of("RAM " + SystemStats.usedMb() + "/" + SystemStats.maxMb() + "MB"));
        int cpu = SystemStats.cpuPercent();
        if (cpu >= 0) {   // JDK 구현이 아니면 CPU 는 표시하지 않는다
            out.add(HudRow.of("CPU " + cpu + "%"));
        }
        return out;
    }

    private static List<HudRow> potionRows(Minecraft mc) {
        if (mc.player == null) {
            return List.of();
        }
        List<HudRow> out = new ArrayList<>();
        for (MobEffectInstance e : mc.player.getActiveEffects()) {
            String name = e.getEffect().value().getDisplayName().getString();
            int amp = e.getAmplifier();
            String lvl = (amp >= 0 && amp < ROMAN.length) ? ROMAN[amp] : " " + (amp + 1);
            String left = e.isInfiniteDuration() ? "∞" : formatTicks(e.getDuration());
            out.add(HudRow.of(name + lvl + " " + left));
        }
        return out;
    }

    /** 남은 틱 → m:ss (한 시간 넘으면 h:mm:ss). */
    private static String formatTicks(int ticks) {
        long total = Math.max(0, ticks) / 20L;
        long h = total / 3600L;
        long m = (total % 3600L) / 60L;
        long s = total % 60L;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    private static List<HudRow> gameTimeRows(Minecraft mc) {
        if (mc.level == null) {
            return List.of();
        }
        // 26.1: getDayTime() 없음 → getOverworldClockTime() (네더/엔드에서도 오버월드 시각)
        long t = Math.floorMod(mc.level.getOverworldClockTime(), 24000L);
        long hour = (t / 1000L + 6L) % 24L;      // dayTime 0 = 06:00
        long minute = (t % 1000L) * 60L / 1000L;
        boolean night = t >= 13000L && t < 23000L;
        return List.of(HudRow.of(String.format("%02d:%02d", hour, minute) + (night ? I18n.tr(" · 밤") : I18n.tr(" · 낮"))));
    }

    /** 인벤토리 화면의 갑옷 칸 순서(위에서부터). 컨테이너 슬롯 번호도 이 순서를 따른다. */
    private static final EquipmentSlot[] ARMOR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
    };

    /** 진단 로그 도배 방지(같은 상황이 매 프레임 이어지므로). */
    private static long armorDiagAt;

    /**
     * 투구·흉갑·각반·부츠 묶음.
     *
     * <p><b>갑옷 숨김 플러그인 대응</b>: 그런 서버는 장비 슬롯에 가짜 아이템(단추 등)을
     * 내려보내 갑옷을 안 보이게 한다. 그런데 인벤토리 화면을 채우는 <b>컨테이너 동기화</b>는
     * 별개 경로라 거기엔 진짜 갑옷이 남아 있는 경우가 있다. 장비 슬롯에서 아무것도 못 찾으면
     * 컨테이너 쪽을 본다(칸 번호와 부위의 대응은 버전마다 다를 수 있어 가정하지 않고,
     * 컨테이너에 놓인 순서 그대로 읽는다).
     *
     * <p>두 경로 모두 가짜면 클라이언트에 진짜 정보가 없다는 뜻이라 표시할 방법이 없다 —
     * 그때는 {@link #diagnoseArmor} 가 실제로 무엇이 왔는지 로그로 남긴다.
     */
    private static List<HudRow> armorRows(Minecraft mc) {
        if (mc.player == null) {
            return List.of();
        }
        List<HudRow> out = new ArrayList<>();
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            addDurable(out, mc.player.getItemBySlot(slot));
        }
        if (!out.isEmpty()) {
            return out;
        }
        for (int i = 0; i < InventoryMenu.ARMOR_SLOT_COUNT; i++) {
            addDurable(out, menuArmor(mc.player, i));
        }
        if (out.isEmpty()) {
            diagnoseArmor(mc.player);
        }
        return out;
    }

    /** 인벤토리 화면(컨테이너)의 갑옷 칸. 메뉴 구성이 다르면 조용히 비운다. */
    private static ItemStack menuArmor(Player player, int index) {
        try {
            int i = InventoryMenu.ARMOR_SLOT_START + index;
            if (player.inventoryMenu == null || i >= player.inventoryMenu.slots.size()) {
                return null;
            }
            return player.inventoryMenu.getSlot(i).getItem();
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 갑옷 HUD 를 켰는데 아무것도 못 잡았을 때, 두 경로에 실제로 무엇이 들어 있는지 남긴다.
     * 갑옷 숨김 서버에서 무엇을 내려보내는지 알아야 다음 수를 정할 수 있다(1분에 한 번만).
     */
    private static void diagnoseArmor(Player player) {
        long now = System.nanoTime();
        if (armorDiagAt != 0 && now - armorDiagAt < 60_000_000_000L) {
            return;
        }
        armorDiagAt = now;
        StringBuilder sb = new StringBuilder("armor hud: nothing damageable found — equip[");
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            sb.append(slot.getName()).append('=').append(describe(player.getItemBySlot(slot))).append(' ');
        }
        sb.append("] menu[");
        for (int i = 0; i < InventoryMenu.ARMOR_SLOT_COUNT; i++) {
            sb.append(i).append('=').append(describe(menuArmor(player, i))).append(' ');
        }
        CoreLog.info(sb.append(']').toString());
    }

    private static String describe(ItemStack s) {
        if (s == null || s.isEmpty()) {
            return "empty";
        }
        return s.getItem() + (s.isDamageableItem()
            ? "(dmg " + s.getDamageValue() + "/" + s.getMaxDamage() + ")" : "(no-durability)");
    }

    /** 오른손(주손) + 왼손(보조손). */
    private static List<HudRow> toolRows(Minecraft mc) {
        if (mc.player == null) {
            return List.of();
        }
        List<HudRow> out = new ArrayList<>();
        addDurable(out, mc.player.getItemBySlot(EquipmentSlot.MAINHAND));
        addDurable(out, mc.player.getItemBySlot(EquipmentSlot.OFFHAND));
        return out;
    }

    /**
     * 내구도가 있는 아이템만 "아이콘 + 남은 내구도". 없거나 안 닳으면 줄을 만들지 않는다.
     * 남은 비율이 낮아지면 색으로 경고한다(바닐라 내구도 바와 같은 감각: 노랑 → 빨강).
     */
    private static void addDurable(List<HudRow> out, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.isDamageableItem()) {
            return;
        }
        int max = stack.getMaxDamage();
        if (max <= 0) {
            return;
        }
        int left = Math.max(0, max - stack.getDamageValue());
        out.add(new HudRow(stack, Integer.toString(left), durabilityRgb(left / (double) max)));
    }

    /** 25% 이하 노랑, 10% 이하 빨강. */
    private static int durabilityRgb(double ratio) {
        if (ratio <= 0.10) {
            return 0xFF5555;
        }
        return ratio <= 0.25 ? 0xFFFF55 : 0xFFFFFF;
    }
}
