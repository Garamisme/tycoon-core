package kr.tycoon.client.features.hud;

/** 정보 HUD 요소들. 각 요소가 독립 모듈이라 위치·투명도·크기를 따로 갖는다. */
public final class HudConfig {
    // 기본 배치는 핫바 주변에 한 줄로 모은다:
    //   키입력 · 갑옷 · [인벤토리 27칸] · 도구 · 이동속도  (빈 칸은 인벤토리 왼쪽 위)
    // 시계 종류는 화면 가운데 맨 위. FPS·핑·시스템만 왼쪽 위 스택(autoPlace).
    public Elem fps = new Elem(0.0, 0.00);
    public Elem ping = new Elem(0.0, 0.06);
    public Elem system = new Elem(0.0, 0.12);
    public Elem gameTime = new Elem(0.5, 0.00);
    public Elem clock = new Elem(0.5, 0.04);
    public Elem potion = new Elem(1.0, 0.06);   // 타이머(우상단) 아래
    public Elem armor = new Elem(0.31, 0.86);
    public Elem tool = new Elem(0.69, 0.88);    // 갑옷과 화면상 대칭
    public Speed speed = new Speed(0.85, 0.86);
    // 인벤토리 모듈(27칸 + 남은 슬롯)은 하위 요소마다 독립 위젯이라 배치도 따로 갖는다.
    public Elem inventory = new Elem(0.50, 0.84);
    // 27칸 격자 왼쪽 위. x 는 격자 왼쪽 모서리와 대략 일직선이 되도록 맞춘 값.
    public Elem slots = new Elem(0.42, 0.66);
    public Elem itemName = new Elem(0.5, 0.60); // 바라보는 떨어진 아이템 이름 (조준선 아래)
    /** 인벤토리 묶음을 홀드 키 누르는 동안만 표시. 키는 바닐라 조작 설정에서 지정. */
    public boolean invHoldOnly = false;
    public Held heldCount = new Held(0.5, 0.56);   // 조준선 아래
    public Keystrokes keystrokes = new Keystrokes(0.16, 0.86);

    /** 속도 HUD 전용 설정. */
    public static final class Speed extends Elem {
        public int unit;              // 0 = 블록/초, 1 = km/h
        public int decimals = 1;      // 0 ~ 2
        public boolean showUnit = true;

        public Speed() {
        }

        Speed(double x, double y) {
            super(x, y);
        }
    }

    /** 손에 든 아이템 개수 HUD 전용 설정. */
    public static final class Held extends Elem {
        public boolean showDelta = true;   // 수량 변동 시 +64 / -32 를 잠시 표시
        public int preset = 1;             // 0 = 자유 배치, 1 = 조준선 아래, 2 = 핫바 위

        public Held() {
        }

        Held(double x, double y) {
            super(x, y);
        }
    }

    /** 키입력 HUD 전용 설정. 색은 Opt.PALETTE 중 하나(ARGB). */
    public static final class Keystrokes extends Elem {
        public boolean wasd = true;
        public boolean mouse = true;
        public boolean cps = true;
        public boolean space = true;
        public boolean sneak = true;
        public boolean sprint = true;
        public int bgColor = 0xFF000000;
        public int pressColor = 0xFFFFFFFF;
        public int textColor = 0xFFFFFFFF;

        public Keystrokes() {
        }

        Keystrokes(double x, double y) {
            super(x, y);
        }
    }

    /** HUD 요소 하나의 표시 여부·배치. 모듈 고유 설정이 있는 위젯은 이걸 상속해 필드를 더한다. */
    public static class Elem {
        public boolean enabled = false;
        public double x = 0.0;           // 0=좌, 1=우
        public double y = 0.0;           // 0=상, 1=하
        public double opacity = 1.0;     // 글자·아이콘 투명도 0.1 ~ 1.0
        public boolean bgEnabled = true; // 뒤에 반투명 판을 깔지
        public double bgOpacity = 0.35;  // 배경 투명도 0.0 ~ 1.0 (글자와 별개)
        public double scale = 1.0;       // 0.5 ~ 3.0 (배치 화면 모서리 드래그로 조절)
        public boolean horizontal = false; // 아이콘 목록형(갑옷/도구) 전용: 가로 배치

        public Elem() {
        }

        Elem(double x, double y) {
            this.x = x;
            this.y = y;
        }

        /** 손상된 설정값(0 등)으로 HUD가 안 보이는 사고 방지. */
        void normalize() {
            x = Math.max(0.0, Math.min(1.0, x));
            y = Math.max(0.0, Math.min(1.0, y));
            if (!(opacity >= 0.1 && opacity <= 1.0)) {
                opacity = 1.0;
            }
            if (!(bgOpacity >= 0.0 && bgOpacity <= 1.0)) {
                bgOpacity = 0.35;
            }
            if (!(scale >= 0.5 && scale <= 3.0)) {
                scale = 1.0;
            }
        }
    }

    public void normalize() {
        // 빠진 항목은 갓 만든 기본값에서 가져온다 — 기본 위치를 여기 또 적어두면
        // 위쪽 필드 선언과 어긋나기 시작한다(실제로 어긋났었다).
        HudConfig d = new HudConfig();
        if (fps == null) {
            fps = d.fps;
        }
        if (clock == null) {
            clock = d.clock;
        }
        if (gameTime == null) {
            gameTime = d.gameTime;
        }
        if (ping == null) {
            ping = d.ping;
        }
        if (armor == null) {
            armor = d.armor;
        }
        if (tool == null) {
            tool = d.tool;
        }
        if (system == null) {
            system = d.system;
        }
        if (potion == null) {
            potion = d.potion;
        }
        if (speed == null) {
            speed = d.speed;
        }
        if (inventory == null) {
            inventory = d.inventory;
        }
        if (slots == null) {
            slots = d.slots;
        }
        if (itemName == null) {
            itemName = d.itemName;
        }
        itemName.normalize();
        if (heldCount == null) {
            heldCount = d.heldCount;
        }
        if (keystrokes == null) {
            keystrokes = d.keystrokes;
        }
        fps.normalize();
        clock.normalize();
        gameTime.normalize();
        ping.normalize();
        armor.normalize();
        tool.normalize();
        system.normalize();
        potion.normalize();
        inventory.normalize();
        slots.normalize();
        speed.normalize();
        speed.decimals = Math.max(0, Math.min(2, speed.decimals));
        speed.unit = Math.max(0, Math.min(1, speed.unit));
        heldCount.normalize();
        heldCount.preset = Math.max(0, Math.min(2, heldCount.preset));
        keystrokes.normalize();
    }
}
