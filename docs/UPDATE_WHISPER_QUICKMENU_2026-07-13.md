# 업데이트 정리 — 귓속말 · 퀵메뉴 GUI · 키바인딩 (2026-07-12 ~ 07-13)

DonglelandCore에 **인게임 귓속말 채팅화**와 **마인크래프트 스타일 퀵메뉴 GUI**를 추가하고,
키바인딩·타이머·보안·안정성을 개선한 작업 묶음. 상세 설계는 [SPEC_WHISPER_v0.1.md](SPEC_WHISPER_v0.1.md),
훅 대장은 [HOOKS.md](HOOKS.md) 참조.

- 검증: `./gradlew clean build` — **77 테스트 통과** (skip 0), H11 실물 26.1 jar 변환 포함
- 배포: 최종 산출물 `build/libs/dongleland-core.jar` → 런처 번들 `dongleland_launcher_v3/proj/dongleland-core.jar`
  (런처가 다음 실행 시 인스턴스로 크기 차이 감지 복사)

---

## 1. 귓속말 채팅화 (신규 기능)

서버 플러그인의 `/w 닉 내용` 귓속말을 인게임에서 메신저처럼 열람·발신. 바닐라 채팅창은 그대로 흐르고,
지나간 귓속말을 모아 보는 편의 기능. **서버 무관**(패킷 추가/변조 없음).

### 훅
- **H11** — `ChatComponent.addMessage`(private) TAIL 관찰. `Component` + `GuiMessageSource` 전달.
  화면에 찍히는 모든 채팅 라인이 지나는 단일 깔때기. 기존 `injectTailCall` 재사용(신규 트랜스포머 코드 0).

### 구성 (`features/whisper/`)
| 클래스 | 역할 |
|---|---|
| `WhisperParser` | 채팅 라인 → 도메인 이벤트(귓속말/`/이름` 응답/전송 실패). 순수 함수, 단위 테스트 |
| `WhisperStore` | 상대별 대화방(메시지 상한 200, 방 상한 100 초과 시 오래된 방 축출) |
| `NameRegistry` | 한글↔영어 닉 매핑 + `whisper_names.json` 영속 |
| `WhisperService` | 글루 — 파싱 반영, 전송, 자동 `/이름` 조회, 방 통합 |
| `WhisperScreen` | 책 2권(왼쪽 목록 / 오른쪽 대화) 단일 화면 |
| `WhisperBook` | 바닐라 책 GUI 배경 blit + 포맷 헬퍼 |

### 발신/수신 규약
- 발신: `mc.player.connection.sendCommand("w <상대> <내용>")` (ASM 불필요)
- 화면 반영은 **서버 에코 기준**(낙관적 추가 안 함) → 전송 실패 시 유령 메시지 없음
- 오프라인 상대(`Can't find player…`)는 최근 전송(5초 내 pendingSend)과 대조해 "전송 실패" 시스템 라인

---

## 2. 귓속말 UI 변천

- 초기: 목록 화면 ↔ 대화 화면 2개 → **책 2권 단일 화면**으로 통합(왼쪽 목록, 오른쪽 대화)
- 입력창 배치: **새 귓속말(닉 입력)은 왼쪽 책 아래**, **메시지 입력+전송은 오른쪽 책 아래**
- 콘텐츠 여백 조정으로 책 스파인/페이지컬 글자 겹침 해소
- 글자 **그림자 제거**(`dropShadow=false`)로 양피지 위 가독성 향상
- 뒤로가기 → `닫기` 로 통일, ESC = 닫기

---

## 3. 귓속말 닉 정체성 — 1명당 1대화방 (버그 수정)

**문제**: 같은 사람이 대소문자 다른 영어닉(`Maximus358`/`maximus358`)이나 한글/영어로 등장하면
각각 별도 방이 생김.

**해결**: 마인크래프트 계정닉이 대소문자 무시 유일값인 점을 이용해 **영어 계정닉의 소문자형을 정체 키**로 삼음.
- `NameRegistry.identityKey(이름)`: 영어 알면 영어 소문자, 모르면 (한글 임시 / 영어 소문자)
- `NameRegistry.displayFor(키)`: 한글 알면 한글, 아니면 서버 케이스 영어
- 결과: `Maximus358`·`maximus358`·`MAXIMUS358` → 정체 키 `maximus358` 한 방(표시는 서버 케이스 유지)
- 한글 검색 시 아는 매핑이면 기존 영어 방으로 접히고 표시명 한글로 갱신. 모르면 한/영 모두 `/이름` 자동 조회로
  학습 후 임시 방을 정체 키로 병합
- 세션 메모리라 기존 중복 방은 재접속 시 정리됨

---

## 4. 보안 강화 (취약성 검토 반영)

신뢰 불가 입력 = 서버/타 플레이어의 채팅 텍스트. SPEC_WHISPER §7-1.

| # | 위협 | 방어 |
|---|---|---|
| S1 | 공개 채팅으로 귓속말/이름 라인 **위조**(피싱) | H11이 `GuiMessageSource.SYSTEM_SERVER` 라인만 파싱 |
| S2 | 대상 이름 공백으로 **오배송** | 전송·새 대화 생성 시 공백·`\|`·`→`·제어문자 거부 |
| S3 | 자동 `/이름` **자가 스팸** → 서버 킥 | 60초당 10건 레이트 리밋 + 이름별 1회 |
| S4 | 방 무제한 증가(클라 DoS) | 방 상한 100, 초과 시 오래된 방 축출 |

---

## 5. 키바인딩 · 타이머

- **개별 기능 키**: 조작 설정에 `동글랜드 퀵메뉴` 커스텀 카테고리로 5개 키 등록 —
  `퀵메뉴 열기`(기본 C) + `계산기/타이머/귓속말 열기`·`셀프 카메라`(**기본 미지정**)
  - 개별 기능 키는 **열기 전용**(입력창 타이핑 안전), 닫기는 각 화면의 `닫기` 버튼/ESC
- **셀프 카메라**: 기본 미지정 + 지정 키로 on/off 토글 + **ESC로 종료**
- 커스텀 카테고리 라벨은 `InjectedLanguage`로 현재 언어를 감싸 주입(리소스팩 리로드에도 매 틱 자가복구)
- **타이머**: 프리셋 `+10초/+10분/+1시간` → `+17분/+1시간/+6시간`, 스톱워치 모드 시 제목 `타이머`→`스톱워치`,
  HUD **크기 슬라이더**(50~300%, `pose()` 스케일) 추가

---

## 6. 퀵메뉴 GUI (마인크래프트 스타일 창)

- 바닐라 Button 4개 → **2×2 픽셀 타일 GUI 창**
- 커스텀 PNG 아틀라스(`assets/dongleland/textures/gui/quickmenu.png`)를 **런타임 텍스처로 로드**:
  `NativeImage.read` → `DynamicTexture` → `TextureManager.register` → blit.
  **리소스팩·모드 등록 없이 순수 클라 렌더링 → 패브릭 모드 검사와 무관**
- 타일 클릭 / 1~4 단축키로 기능 열기, **호버 시 강조 + 이름 라벨**(평소 숨김), 귓속말 안읽음 뱃지
- 타일 배치(asset.png 실측): TL 계산기 · TR 타이머 · BL 귓속말 · BR 셀프 카메라, 상단 `동글랜드 퀵메뉴` 타이틀
- 아틀라스 로드 실패 시 절차적(fill) 폴백으로 기능은 항상 동작
- `QuickMenuTexture` 상수(창/타일 좌표)만 맞추면 PNG 교체로 아트 갱신 가능

---

## 7. 안정성 — 지연 로딩 레이스 방지

**증상**: 실행 중 jar가 교체되면 아직 로드 안 된 화면 클래스가 `ZipException: invalid LOC header`로
로드 실패(예: 타이머 설정을 뒤늦게 열 때). 재접속하면 정상 → 간헐적.

**원인**: Fabric(Knot)이 클래스를 지연 로딩하는데 그 사이 jar가 덮어써지면 열어둔 zip과 어긋남.

**해결**: `ClassPreloader`가 첫 클라 틱에 우리 jar의 모든 클래스를 미리 로드(`initialize=false`) →
지연 읽기 제거 → 이후 jar가 바뀌어도 안전.

---

## 파일 변경 요약

**신규**
- `features/whisper/` — `Direction`, `WhisperMessage`, `WhisperParser`, `WhisperStore`, `NameRegistry`,
  `WhisperService`, `WhisperScreen`, `WhisperBook`
- `features/quickmenu/QuickMenuTexture`
- `InjectedLanguage`, `ClassPreloader`
- `resources/assets/dongleland/textures/gui/quickmenu.png`
- 테스트: `WhisperParserTest`, `WhisperStoreTest`, `NameRegistryTest`

**수정**
- `agent/CoreTransformer`(H11), `Hooks`(onChatMessage·개별 키·ESC 포토종료·idleInGame), `KeyBindings`(5 바인딩·카테고리),
  `Config`(키·hudScale), `QuickMenuScreen`(타일 GUI), `TimerScreen`/`TimerSettingsScreen`/`TimerHud`,
  `CalcScreen`/`CameraScreen`(닫기 버튼), `CoreTransformerTest`/`ConfigTest`

**문서**
- `SPEC_WHISPER_v0.1.md`(§7-1 보안 포함), `HOOKS.md`(H10·H11 행 추가), 본 문서
