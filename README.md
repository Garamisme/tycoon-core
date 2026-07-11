# DonglelandCore

모드로더 없이 **Minecraft: Java Edition 26.1.x**(비난독화) 위에서 동작하는 클라이언트 전용 모드.
`-javaagent` + ASM 바이트코드 주입 방식으로, 대상 메서드에 `Hooks.xxx()` 정적 호출 한 줄만 삽입하고
로직은 전부 일반 Java 코드에 둔다. 기능: **퀵메뉴 · 계산기 · 타이머 · 줌 · 포토 모드**.

## 요구 사항

- **JDK 25** (26.1 요구 버전). 없으면 Gradle이 foojay로 자동 provisioning.
- Gradle 9.5.1 (wrapper 포함, 별도 설치 불필요)

## 빌드

```bash
./gradlew build
```

산출물: `build/libs/dongleland-core.jar` (ASM은 `kr.dongleland.core.shadow.asm`로 relocate).

- `./gradlew downloadMinecraft` — Mojang 매니페스트에서 `client-26.1.jar` + 버전 json 다운로드(sha1 검증, 증분). 버전 변경: `-PmcVersion=26.1.2`.
- `./gradlew test` — CalcEngine, ASM 삽입 정합성(CheckClassAdapter), Config 라운드트립 등 단위 테스트.

> `minecraft/`, `build/`, `.gradle/`, `run/` 은 커밋하지 않는다. **client.jar 레포 커밋 금지.**

## 실행 (개발용)

```bash
./gradlew runDev
```

`downloadRuntime`(라이브러리·네이티브·에셋을 os/arch 규칙에 맞게 다운로드) 후, 바닐라 클라이언트를
`-javaagent:build/libs/dongleland-core.jar` 로 오프라인 기동한다. 로그는 `run/dongleland-core.log`(게임 로그와 분리).

실제 배포 시에는 런처가 게임 실행 커맨드에 `-javaagent:...dongleland-core.jar` 한 줄을 붙이면 된다.

## 조작 (기본 키)

| 키 | 기능 |
|---|---|
| `C` | 퀵메뉴 (계산기 / 타이머 / 카메라) |
| `Z` 홀드 | 줌 (스크롤로 배율) |
| `Left Alt` | 포토 모드 토글 |
| 마우스 (포토) | 카메라 각도 (플레이어 고정) / 스크롤 = 오빗 거리 |
| `WASD` (포토) | 카메라 기준 이동 |
| `G` (포토) | 3분할 구도선 |
| 휠 클릭 | 스크린샷 |

키는 `run/mod_config.json` 에서 변경 가능(SPEC §8).

## 훅 갱신 (버전 업 대응)

훅 시그니처의 유일한 기준은 [`docs/HOOKS.md`](docs/HOOKS.md). 26.2 등으로 올릴 때는:

1. `-PmcVersion=<새 버전>` 으로 `downloadMinecraft` 실행
2. `javap -p` 로 대상 메서드 시그니처 확인, HOOKS.md 갱신
3. 부팅 로그에서 `HOOK MISSING: ...` 가 뜨면 그 훅만 비활성된 것 — 시그니처를 맞춰 고친다
   (다른 기능·게임 기동은 영향 없음. R1)

## 구조

```
kr.dongleland.core
 ├─ agent/ (AgentMain premain, CoreTransformer ASM)
 ├─ Hooks           정적 진입점 전집합 (전 메서드 try-catch, 실패 시 바닐라)
 ├─ Config, CoreLog
 └─ features/       quickmenu · calc · timer · camera (서로 독립)
```

설계 원칙: ① Transformer는 삽입 1줄만, ② 기능들은 서로 모른다, ③ 미처리 시 바닐라 그대로.
