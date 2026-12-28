# Contributing to Mangchi

**한국어** | [English](CONTRIBUTING_EN.md)

버그 신고, 모드 지원 추가, 게임 버전 추가를 환영합니다. 번역은 [모루 앱](https://github.com/moru-gg/moru-app)으로 만들고 [moru.gg](https://moru.gg)에서 수정합니다.

질문은 [Issues](https://github.com/moru-gg/mangchi/issues)와 [Discord](https://discord.gg/UBkvjNgvYX)에서 한국어와 영어로 받습니다.

## 버그 신고

[이슈](https://github.com/moru-gg/mangchi/issues)에 다음 내용을 적습니다. 번역되지 않거나 잘못 표시된 화면은 스크린샷만 첨부해도 됩니다.

- 게임 버전, 로더, 모드 또는 모드팩 이름
- 문제가 표시된 화면의 스크린샷
- 게임이 종료된 경우 `crash-reports`의 최신 파일과 `logs/latest.log`

## 개발 환경

```bash
git clone https://github.com/moru-gg/mangchi.git
cd mangchi
./gradlew build     # Windows: .\gradlew build
```

게임과 모드 없이 빌드하고 테스트할 수 있습니다. 요구 사항과 네이티브 라이브러리 빌드 방법은 [README](README.md#빌드)에 있습니다. 네이티브 라이브러리가 없으면 `scan`의 관련 테스트를 건너뜁니다.

## 코드 구조

폴더별 역할은 [README](README.md#project-structure)에 있습니다.

- `core`, `scan`, `ui`는 대부분 Kotlin, `hook`과 `loader`는 Java입니다.
- 모든 게임 버전에서 같은 jar를 사용하므로 Java 8에서 실행되어야 합니다.
- `core`는 게임과 로더의 클래스를 참조하지 않습니다.
- 게임 버전마다 다른 화면 코드는 `ui/src/<버전>`에 있습니다.

| 폴더 | 대상 |
|---|---|
| `loader/fabric` | Fabric, Quilt |
| `loader/launchwrapper` | Forge (1.12.2) |
| `loader/modlauncher` | Forge (1.16.5 이상), NeoForge (1.21.1 이하) |
| `loader/neoforge` | NeoForge (26.1 이상) |

## 모드 지원 추가

`ClassRewriter`는 게임이 클래스를 로드하기 전에 클래스를 변환합니다. 텍스트를 읽는 위치를 찾아 바로 뒤에 번역 호출을 삽입합니다. 짧은 예시는 `hook/src/main/java/gg/moru/mangchi/modpack`의 `SplashRewriter`와 해당 테스트입니다.

1. 소스나 디컴파일러로 모드가 텍스트를 읽는 위치를 확인합니다.
2. `ClassRewriter`를 작성합니다. 특정 모드용은 `hook/src/main/java/gg/moru/mangchi/mods`에 둡니다.
   - `wants`: 이름으로 대상 클래스를 선택합니다.
   - `rewrite`: 클래스를 변환합니다. 구조가 예상과 다르면 원인을 적은 예외를 던집니다. 예외는 로그에 기록되고 클래스는 원래 상태로 유지됩니다.
3. `Start.all`에 등록합니다.
4. `StandIn`으로 테스트를 작성합니다. 모드의 클래스와 이름, 구조가 같은 클래스를 몇 줄로 직접 작성하면 컴파일, 변환, 실행까지 검사합니다.

구현 시 다음 조건을 지킵니다.

- 영어 원문이 번역할 때의 원문과 완전히 같은 경우에만 번역을 표시합니다.
- 오류가 발생해도 게임은 계속 실행되고 텍스트는 영어로 표시됩니다.
- `rewrite`는 클래스 수만 개에 대해 호출됩니다. 대상이 아닌 클래스는 최대한 일찍 반환합니다.

### 게임 클래스 이름

게임의 클래스 이름은 로더마다 다릅니다. `hook/places/<버전>.txt`에 Mojang 이름을 적으면 `./gradlew :hook:places`가 Forge, Fabric 이름을 포함한 표를 생성하고, 실제 게임 클래스로 변환을 검사합니다. 세 이름은 다음 명령으로 조회합니다. Python 3이 필요하며 첫 실행 시 게임을 다운로드합니다.

```bash
python3 ui/names.py 1.20.1 SplashManager
```

## 게임 버전 추가

언어 파일, 퀘스트와 안내서, 하드코딩된 텍스트, 망치의 버튼과 키와 화면이 모두 동작하면 지원 버전에 추가합니다.

1. 화면: `ui/src`에서 가장 가까운 버전의 폴더를 새 버전 이름으로 복사합니다. `GameScreen`은 전체 화면, `GameCorner`는 메인 화면의 버튼, `GameDoor`는 모드 목록에서 여는 화면입니다. 나머지는 호출하는 게임 클래스의 시그니처만 적은 파일이며, 컴파일에만 사용하고 jar에 포함하지 않습니다.
2. 화면의 게임 클래스 이름: 다음 명령은 이 버전에 없는 호출을 모두 출력합니다. 출력이 없을 때까지 수정하면 `ui/src/main/resources`의 이름 표도 완성됩니다.

   ```bash
   ./gradlew :ui:classes
   python3 ui/names.py 1.19.2
   ```

   26.1부터는 게임이 Mojang 이름을 그대로 사용하므로 표가 비어 있습니다. 1.14.4보다 이전 버전은 Mojang 이름이 없어 MCP 이름을 사용합니다(`names.py`의 `MCP_NAMES`).
3. 변환할 게임 클래스: `hook/places/<버전>.txt`를 작성하고 `./gradlew :hook:places -Pgames=1.19.2`로 검사합니다. 메서드의 동작이 이전 버전과 같은지도 확인합니다.
4. 버전 목록: `gradle.properties`의 `mod.games`, `data/text/games.txt`, `Able.kt`(글꼴, 번역 수정)에 추가합니다.
5. 게임 실행: 로더마다 모드 몇 개와 함께 실행하여 위의 네 가지를 확인하고, 스크린샷을 PR에 첨부합니다.

moru.gg의 버전별 번역 목록은 메인테이너가 준비합니다. 필요한 버전은 이슈로 요청합니다.

## Pull Request

- 규모가 큰 작업은 시작하기 전에 이슈를 엽니다.
- `main` 브랜치로 보냅니다. PR 하나에는 변경 하나만 포함합니다.
- 제출 전에 `./gradlew :hook:places`와 `./gradlew build`를 실행합니다. CI도 같은 검사를 실행합니다.
- 커밋 메시지는 종류와 변경 내용을 한 줄로 적습니다. 예: `fix: 1.12.2 글꼴 렌더링 수정`, `docs: 지원 버전 갱신`. 영어도 가능합니다.
- 설명과 동작의 일치, 확인한 모드팩, 변경 전에는 실패하는 테스트, 게임 실행 중의 성능 영향을 검토합니다.
- CI를 통과하고 메인테이너 한 명이 승인하면 병합합니다. 사소한 수정은 메인테이너가 직접 반영합니다.

다음은 받지 않습니다.

- GPL, LGPL, AGPL 코드. 문장 단위로 옮겨 쓴 코드도 포함합니다.
- 모드, 모드팩, 게임의 파일과 코드와 텍스트. 테스트에는 직접 만든 예시를 사용합니다.
- Mojang의 이름 목록. `names.py`는 `ui/build/names`에 저장하며 커밋하지 않습니다.
