# SPEC — 귓속말 채팅화 v0.1 (DonglelandCore 신규 기능)

> 서버 플러그인의 `/w 닉네임 내용` 귓속말을 인게임에서 메신저(채팅방)처럼 쓰게 하는 클라이언트 기능.
> 에셋은 바닐라 책 GUI(`textures/gui/book.png`)를 우선 사용한다.
> 작성일: 2026-07-12 (3차 갱신 — 동일 인물이 한글/영어 두 이름으로 등장함이 확인되어 NameRegistry 복원, 역할은 발신용→대화방 통합용) / 상태: 설계 (구현 전) / 기반: SPEC_CLIENT_MOD_v0.2, HOOKS.md
> 시그니처는 전부 `client-26.1.jar`에서 javap으로 실측 확인함 (2026-07-12).

---

## 0. 전제 사실 (26.1 + 실서버 실측)

- 귓속말은 **서버 플러그인**이 처리하며 **서버단은 일절 수정 불가** — 전부 클라이언트에서 해결한다. 클라이언트는 ① 채팅에 찍히는 시스템 메시지를 감지하고 ② `/w` 명령을 대신 전송할 뿐이다. 패킷 추가/변조 없음 → 기존 "서버 영향 없음" 원칙 유지.
- 플러그인 표시 포맷 (로그 실측):
  ```
  [CHAT] 가람 → 나 | 귓속말 테스트     ← 수신
  [CHAT] 나 → 가람 | 귓속말 테스트     ← 발신 에코 (서버가 되돌려줌)
  [CHAT] Can't find player with this name! (Garamisme)   ← 오프라인 상대에게 전송 시
  [CHAT] 가람의 진짜 이름 Garamisme                        ← /이름 가람 응답
  ```
- 자기 자신은 항상 리터럴 `나` 로 표시된다 (확정).
- **닉네임 구조 (확정):** 계정 닉은 영어. 일부 유저만 한글 표시명을 쓴다. 단, **한글 닉 유저도 귓속말 라인에
  영어 계정닉으로 찍히는 경우가 잦다** → 동일 인물이 세션 중 두 이름으로 등장한다. 매핑 없이는 한 사람의
  대화가 두 방으로 쪼개지므로 **NameRegistry(§4-1)가 필수**. 영어 닉은 `/이름 한글닉` 으로 조회 가능.
- **`/w` 는 한글 표시명·영어 계정닉 모두 직접 받는다 (실서버 확정).** → 발신에는 매핑이 불필요하고,
  NameRegistry의 역할은 **수신 라인의 두 이름을 같은 대화방으로 합치는 것**이다.
- 바닐라 채팅창 표시는 건드리지 않는다 (확정) — 채팅창은 그대로 흐르게 두고, 본 기능은 지나간 귓속말을 모아 보는 열람·발신 편의 기능이다. H11은 영구히 관찰형.
- 26.1에서 화면에 찍히는 **모든** 채팅 라인(플레이어/서버 시스템/클라 시스템)은
  `ChatComponent`의 private `addMessage(Component, MessageSignature, GuiMessageSource, GuiMessageTag)`
  **단일 깔때기**를 통과한다 (public `addServerSystemMessage`/`addPlayerMessage`/`addClientSystemMessage`가 전부 여기로 위임). → 훅 1개로 충분.
- 명령 전송은 ASM 불필요: `ClientPacketListener.sendCommand(String)` 실존 확인
  (`mc.player.connection.sendCommand("w 가람 안녕")`, 앞의 `/` 제외).
- 책 에셋: `assets/minecraft/textures/gui/book.png` 실존. `BookViewScreen.BOOK_LOCATION`
  (public static `Identifier`) 재사용 가능. 26.1은 `ResourceLocation`이 아니라 **`net.minecraft.resources.Identifier`**.
- 그리기: `GuiGraphicsExtractor.blit(Identifier, int x, int y, int w, int h, float u0, float v0, float u1, float v1)` 등 blit 계열 실존.

## 1. 기능 개요

| 항목 | 내용 |
|---|---|
| 진입점 | 퀵메뉴(C) 4번째 버튼 **[귓속말]** (단축키 4) |
| 화면 A | 대화 목록 — 상대별 최근 메시지·안읽음 뱃지, `+ 새 귓속말` |
| 화면 B | 대화 — 말풍선식 로그(받은 글 좌/검정, 보낸 글 우/파랑), 하단 EditBox + 전송 |
| 발신 | Enter 또는 [전송] → `sendCommand("w <상대이름> <내용>")` → EditBox 클리어 |
| 수신 반영 | **서버 에코 기준** — 자체 낙관적 추가 안 함. `나 → 닉 \| 내용` 에코가 오면 그때 화면에 추가 (전송 실패 시 유령 메시지 방지) |
| 저장 | 대화는 세션 메모리만 (서버에 히스토리 API 없음, 재접속 시 초기화). **닉 매핑만 `whisper_names.json` 영속** (§4-1) |
| 바닐라 채팅 | 원본 라인은 **그대로 두고 관찰만** 한다 (확정, 숨김 없음) |

도안: 화면 A/B 목업은 대화 스레드 참조 (2026-07-12 whisper_book_gui_mockup).

## 2. 신규 훅 — H11 (관찰형)

| # | 클래스 (internal name) | 메서드 | 디스크립터 | 삽입 | 규약 |
|---|---|---|---|---|---|
| H11 | `net/minecraft/client/gui/components/ChatComponent` | `addMessage` (**private**) | `(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V` | HEAD | 관찰 (분기 없음) |

- 삽입 바이트코드: `ALOAD 1` (Component) → `INVOKESTATIC Hooks.onChatMessage(Lnet/minecraft/network/chat/Component;)V`. 분기·프레임 조작 없음 → 기존 TAIL 관찰형보다 단순 (private 메서드라 RETURN 지점 대신 HEAD 1곳이면 충분).
- `CoreTransformer` 화이트리스트에 7번째 클래스 `gui/components/ChatComponent` 추가.
- R1 규약 동일: (메서드, 디스크립터) 불일치 시 원본 바이트 반환 + `HOOK MISSING:` 로그 → 귓속말 기능만 비활성.
- `Hooks.onChatMessage`는 전체 try-catch, 실패 시 no-op (바닐라가 이기게).
- 호출 스레드: 패킷 처리는 메인(렌더) 스레드로 마샬링되므로 렌더 스레드 가정. 방어적으로 `WhisperStore`는 `synchronized` 처리.

## 3. 파싱 규칙

`component.getString()` (포맷 코드 제거된 평문) 에 대해, 아래 3종을 순서대로 시도:

**① 귓속말 라인**

```
^(.+?) → (.+?) \| (.*)$        (구분자: " → ", " | " — 로그 실측 그대로, 앞뒤 공백 포함)
```

| 매칭 결과 | 해석 | 동작 |
|---|---|---|
| group2 == `나` | group1 이 보낸 **수신** | `WhisperStore.add(resolve(group1), INCOMING, group3)` + 안읽음 +1 |
| group1 == `나` | group2 에게 보낸 **발신 에코** | `WhisperStore.add(resolve(group2), OUTGOING, group3)` + pendingSend 매핑 학습(§4-1) |
| 그 외 매칭 | 제3자 형식 (정상 플레이라면 안 옴) | 무시 |
| 비매칭 | — | ②로 |

`resolve()` = NameRegistry로 정규 키 변환 (§4-1). 미지의 한글 이름이면 자동 `/이름` 조회를 트리거.

**② `/이름` 응답** (NameRegistry 학습)

```
^(.+?)의 진짜 이름 (\S+)$
```

→ `NameRegistry.register(한글=group1, 영어=group2)` + 두 이름으로 쪼개져 있던 대화방 병합.

**③ 전송 실패 (오프라인 상대)**

```
^Can't find player with this name! \((.+)\)$
```

괄호 안 이름은 우리가 보낸 이름 그대로가 아닐 수 있으므로 이름 대조가 아니라 **최근 pendingSend(5초 내)
존재 여부로 대조**해 해당 대화방에 시스템 라인 `전송 실패 — 상대가 접속 중이 아님` 을 표시한다.
pendingSend 없으면(수동 /w 등) 무시.

셋 다 비매칭 = 일반 채팅 → 무시. (비용 방어: `→`/`진짜 이름`/`Can't find` 부분문자열 선별 후 정규식.)

**남은 가정 (§8 확인 필요):** ① 닉네임(한글·영어 모두)에 공백·`|`·`→` 가 없다. ② 구분자 포맷은 위 로그와 정확히 일치한다.

## 4. 데이터 모델 (`features/whisper/`)

```
whisper/
 ├─ WhisperStore        상대별 대화 저장소 (정적 싱글턴, synchronized)
 │    Map<String, Conversation>  // key = 정규 키 (§4-1: 영어 계정닉 우선)
 │    Conversation { String displayName (한글 표시명 알면 한글, 아니면 키 그대로),
 │                   List<WhisperMessage> messages (상한 200, 초과 시 앞에서 제거),
 │                   int unread }
 │    WhisperMessage { Direction dir (INCOMING/OUTGOING/SYSTEM), String text, long receivedAtMillis }
 ├─ NameRegistry        한글 표시명 ↔ 영어 계정닉 매핑 (§4-1)
 ├─ WhisperParser       §3 정규식 파싱 전담 (순수 함수 → 단위 테스트 대상)
 ├─ WhisperListScreen   화면 A
 └─ WhisperChatScreen   화면 B
```

- 시각은 **클라이언트 수신 시각** (서버가 시각을 안 줌). HH:mm 표시.
- 안읽음: 화면 B에서 해당 상대를 보고 있는 동안 수신되면 안읽음 증가 없음, 화면 진입 시 0으로 리셋.
- `SYSTEM` 방향 = 전송 실패 등 안내 라인 (중앙 정렬·흐린 색, 발송 대상 아님).

### 4-1. NameRegistry — 동일 인물 대화방 통합

같은 사람이 귓속말 라인에 한글 표시명으로도, 영어 계정닉으로도 등장하므로(§0) 두 이름을 한 대화방으로 합친다.

**정규 키 규칙:** 영어 계정닉을 알면 그것이 대화방 키. 모르는 동안은 등장한 이름 그대로 임시 키.
매핑이 학습되는 순간 임시 키 대화방을 정규 키로 병합(메시지 시각순 머지, unread 합산)하고
`displayName`을 한글 표시명으로 갱신.

**학습 경로:**

| 경로 | 방법 |
|---|---|
| 자동 `/이름` 조회 | **미지의 한글 이름**이 수신/에코에 처음 등장하면 세션당 1회 `sendCommand("이름 <한글닉>")` 자동 발행 → §3-② 응답 파싱으로 등록. (부작용: 응답 라인이 바닐라 채팅창에 1줄 남음 — §8-3) |
| 에코 학습 | 이름 X로 전송(pendingSend) 후 5초 내 도착한 에코의 상대 이름 Y ≠ X 이면 X↔Y 동일 인물로 등록 |
| 영속 파일 | `whisper_names.json` (Config와 동일 패턴 — 로드 실패 시 빈 매핑 폴백, 변경 시 디바운스 저장). 매핑은 세션 간 불변에 가까우므로 저장 가치가 높음 |

- 영어 이름만 등장한 상대는 조회 수단이 없으므로(역방향 `/이름` 불가 추정, §8-2) 영어 키로 두고, 이후 한글 이름이 학습되면 그때 병합.
- 한글 이름인지 판별: 첫 글자가 한글 음절 범위(`가-힣`)면 한글 표시명으로 간주.

## 5. GUI 명세

공통: `CoreScreen` 상속. 배경은 `BookViewScreen.BOOK_LOCATION` 을
`blit(Identifier, x, y, 192, 192, 0f, 0f, 192/256f, 192/256f)` 로 화면 중앙 1:1 렌더.
페이지 내용 영역은 바닐라 기준 약 `x+36 ~ x+150` (폭 114px) — **정확 좌표는 런타임에서 1회 보정** (§7 Phase 2 검증 항목).

### 5-1. WhisperListScreen (화면 A)

| 요소 | 내용 |
|---|---|
| 제목 | 페이지 상단 중앙 "귓속말" |
| 목록 | 최근 메시지 시각 내림차순, 페이지당 최대 7명. 행 = `displayName` + 마지막 메시지 미리보기(폭 초과 시 `…`) + 안읽음 뱃지(주황 배경 숫자) 또는 시각 |
| 행 클릭 | `WhisperChatScreen(정규 키)` 로 전환 |
| + 새 귓속말 | 페이지 하단 바닐라 `Button`. 클릭 시 닉네임 입력 `EditBox` 표시 (한글 표시명·영어 닉 모두 허용, NameRegistry로 기존 방 있으면 그 방으로) → Enter 로 대화방 진입 |
| 키 | ESC = 닫기(퀵메뉴로 복귀 아님, 게임으로), 1~7 = 해당 행 열기 |
| 8명 이상 | v0.1은 최근 7명만 노출 (페이지 넘김은 Phase 3) |

### 5-2. WhisperChatScreen (화면 B)

| 요소 | 내용 |
|---|---|
| 헤더 | `[←]` 버튼(화면 A로) + `displayName` |
| 로그 | 최신이 아래. 수신 = 좌측 정렬·`0xFF3F3222`, 발신 = 우측 정렬·`0xFF185FA5`. 각 메시지 `Font.split(text, 114)` 로 줄바꿈. 시각은 흐린 색 소형 |
| 스크롤 | 마우스 휠 (Screen 자체 `mouseScrolled` — H7 훅과 무관, Screen 열림 상태는 바닐라 이벤트 경로) |
| 입력 | 하단 바닐라 `EditBox` (최대 100자) + [전송] `Button` |
| 전송 | Enter/버튼 → 공백 제거 후 비어있지 않으면 `sendCommand("w " + 발신이름 + " " + 내용)` → EditBox 클리어 + `pendingSend{대화키, 발신이름, 시각}` 기록(5초 유효 — 실패 대조·에코 학습용). 발신이름 = 한글 표시명 우선(플러그인 UX 일관), 없으면 정규 키. 화면 반영은 서버 에코 도착 시 |
| 전송 실패 | `Can't find player…` 수신 + pendingSend 존재 → 해당 대화에 SYSTEM 라인 `전송 실패 — 상대가 접속 중이 아님` |
| 갱신 | 열려 있는 동안 H11 수신분은 즉시 리스트에 반영 (같은 렌더 스레드이므로 tick 폴링 불필요, 렌더 시 Store 직접 조회). §4-1 병합으로 보던 방이 합쳐지면 정규 키 방으로 자동 전환 |
| 키 | ESC = 닫기, Enter = 전송 |

### 5-3. 퀵메뉴 통합

- `QuickMenuScreen` 버튼 4개로: `[계산기] [타이머] [셀프 카메라] [귓속말]`, 단축키 4 추가.
- 총 안읽음 > 0 이면 버튼 라벨 `귓속말 (N)`.

## 6. 실패/폴백 규약 (기존 원칙 승계)

| 상황 | 동작 |
|---|---|
| H11 시그니처 불일치 (마크 업데이트) | 훅 미삽입 + `HOOK MISSING` 로그. 화면은 열리되 수신 감지만 안 됨 → 목록 비어있음 |
| 파싱 예외 | try-catch no-op, 일반 채팅으로 간주 |
| `mc.player == null` 상태에서 전송 | 전송 무시 + CoreLog 경고 |
| `/이름` 자동 조회 무응답 | 3초 내 미학습 시 그냥 임시 키로 계속 동작 (병합만 지연, 기능 정상) |
| whisper_names.json 손상 | 빈 매핑으로 폴백 (Config 패턴) |
| book.png 로드 실패 | blit 실패해도 텍스트/위젯은 정상 렌더 (배경만 없음) |

## 7. 구현 순서 (검증 게이트)

```
Phase 1  H11 + WhisperParser + WhisperStore + NameRegistry
         → verify: CoreTransformerTest에 H11 케이스 추가 (합성 클래스 변환 검증)
         → verify: WhisperParserTest — 수신/발신/이름응답/실패메시지/비매칭 케이스
         → verify: NameRegistry 병합 단위테스트 — 임시키 2방 → 정규키 1방 (시각순 머지, unread 합산)
         → verify: 실서버 — 한글/영어 두 이름으로 수신해 한 방으로 합쳐지는지 CoreLog 확인
Phase 2  WhisperChatScreen (책 배경 + 로그 + 입력/전송 + pendingSend)
         → verify: 실서버 수동 — 전송 후 에코 반영, 오프라인 상대 실패 라인,
                   보던 방 병합 시 화면 전환, 좌표/줄바꿈
Phase 3  WhisperListScreen + 퀵메뉴 통합 + 안읽음 + whisper_names.json 영속
         → verify: 2개 이상 대화 상대, 안읽음 뱃지 리셋, 재시작 후 매핑 유지
```

문서 갱신: 구현 확정 시 HOOKS.md 훅 표에 H11 행 추가 (H10과 함께 — 현재 표는 H9까지만 기재됨).

## 7-1. 보안 강화 (2026-07-13 취약성 검토 반영)

신뢰 불가 입력은 서버/타 플레이어의 채팅 텍스트다. 4가지 방어를 넣었다.

| # | 위협 | 방어 | 위치 |
|---|---|---|---|
| S1 | **귓속말 위조** — 플레이어가 공개 채팅에 `가람 → 나 \| …` 를 쳐서 가짜 귓속말을 내 UI에 주입(피싱). `X의 진짜 이름 Y` 로 NameRegistry 오염 | H11이 `GuiMessageSource` 도 받아 **`SYSTEM_SERVER` 라인만 파싱**. 플러그인 귓속말은 `[System]`(SYSTEM_SERVER)로 오므로 정상, 플레이어 공개채팅(PLAYER)은 무시 | Hooks.onChatMessage |
| S2 | **오배송** — 대상 이름에 공백이 있으면 `/w <이름> <내용>` 이 첫 토큰까지만 대상으로 잘라 다른 사람에게 전송 | 전송·새 대화 생성 시 이름에 공백·`\|`·`→`·제어문자 있으면 거부(`sendable()`) | WhisperService.send, WhisperScreen.openNick |
| S3 | **자가 명령 스팸** — 다수 이름 귓속말로 `/이름` 자동전송 폭주 → 서버 스팸 킥 | 60초당 10건 레이트 리밋 + 이름별 1회 + 안전이름만 | WhisperService.dispatchNameLookup |
| S4 | **무제한 메모리/성능** — 방 개수 무한 증가 | 방 상한 `MAX_ROOMS=100`, 초과 시 가장 오래된 방 축출 | WhisperStore.getOrCreate |

주의: S1은 플러그인 귓속말이 실제로 `SYSTEM_SERVER` 로 도착한다는 전제. 변경 후 진짜 귓속말이 여전히 잡히는지 1회 확인 필요(안 잡히면 소스 판정을 넓힌다).

## 8. 열린 질문

1. **닉네임 문자 제약** — 한글·영어 닉에 공백/`|`/`→` 포함 가능 여부, 색코드(§) 유무. (파서는 `.+?` 최소 매칭이라 웬만하면 견디지만, 공백 포함 닉은 `/w` 인자 구분이 모호해짐)
2. **`/이름` 역방향·에러 포맷** — 영어 닉을 넣으면 어떻게 되는지, 존재하지 않는 이름의 에러 메시지 포맷 (자동 조회 실패 감지에 쓸 수 있으면 §6 3초 타임아웃을 즉시 실패로 개선 가능).
3. **자동 `/이름` 조회 허용 여부** — 미지의 한글 이름 등장 시 클라가 명령을 대신 발행하면 응답 1줄이 바닐라 채팅창에 남는다. 허용? (거부 시: 매핑은 에코 학습·수동 입력만으로 축적 — 병합이 늦어질 뿐 동작은 함)
4. **언제 한글 vs 영어로 찍히는지의 규칙** — 패턴을 알면 자동 조회 없이도 예측 가능할 수 있음 (기록용).
5. **알림** — 화면 밖에서 수신 시 HUD 토스트/사운드 여부 (H3 HUD 경로 재사용 가능, v0.1 범위 외).

해결된 질문 (2026-07-12 실측): 서버단 수정 불가 / 바닐라 채팅창 유지(관찰 전용) / 자기 자신 `나` 리터럴 /
오프라인 에러 포맷 / `/w` 한글·영어 모두 수신 / `/이름` 응답 포맷 `가람의 진짜 이름 Garamisme` /
한글 닉은 일부 유저 + **동일 인물이 두 이름으로 등장 → NameRegistry 필수 (역할: 대화방 통합)**.
