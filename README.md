<p align="center">
  <img src="docs/logo.png" alt="망치 로고" width="128" />
</p>

<h1 align="center">망치 (Mangchi)</h1>

<p align="center">
  <strong>모든 모드를 한국어로</strong><br/>
  <em>Minecraft mods in your language</em>
</p>

<p align="center">
  <a href="https://github.com/moru-gg/mangchi/actions/workflows/build.yml"><img src="https://github.com/moru-gg/mangchi/actions/workflows/build.yml/badge.svg" alt="Build" /></a>
  <a href="https://github.com/moru-gg/mangchi/releases/latest"><img src="https://img.shields.io/github/v/release/moru-gg/mangchi" alt="Release" /></a>
  <img src="https://img.shields.io/badge/Minecraft-1.12.2%20~%2026.3-62B47A" alt="Minecraft 1.12.2 ~ 26.3" />
  <img src="https://img.shields.io/badge/Loader-Forge%20%7C%20NeoForge%20%7C%20Fabric%20%7C%20Quilt-orange" alt="Forge, NeoForge, Fabric, Quilt" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow.svg" alt="License: MIT" /></a>
  <a href="https://discord.gg/UBkvjNgvYX"><img src="https://img.shields.io/badge/Discord-5865F2?logo=discord&logoColor=white" alt="Discord" /></a>
</p>

<p align="center">
  <strong>한국어</strong> | <a href="README_EN.md">English</a>
</p>

---

망치는 모드와 모드팩을 한국어로 표시하는 마인크래프트 클라이언트 모드입니다. 게임을 실행하면 설치된 모드를 확인하고 [moru.gg](https://moru.gg)에 등록된 번역을 받아 적용합니다. 리소스팩과 서버 설치가 필요하지 않습니다.

> **[다운로드](https://github.com/moru-gg/mangchi/releases/latest)** | **[자주 묻는 질문](docs/faq.md)** | **[모루 앱](https://github.com/moru-gg/moru-app)** | **[Discord](https://discord.gg/UBkvjNgvYX)**

<p align="center">
  <img src="docs/banner.png" alt="Craft to Exile 2의 첫 퀘스트. 왼쪽은 적용 전, 오른쪽은 적용 후" width="800" />
</p>

## Features

### Translation (번역)
- 모드, 모드팩의 언어 파일
- 퀘스트: FTB Quests, Better Questing (1.12.2)
- 메뉴, 안내서: FancyMenu, Patchouli, GuideME
- KubeJS로 추가한 텍스트
- 모드 코드에 하드코딩된 텍스트 (모드 900여 개 번역 등록)
- 퀘스트 배경, 메뉴 버튼 등 이미지 속 글자

### Search (검색)
- 영어 이름, 초성 검색: `diamond`, `ㄷㅇㅇㅁㄷ` → 다이아몬드
- JEI, EMI, REI, 크리에이티브 검색, 제작법 책 지원
- 1.21.1의 Sophisticated Backpacks, Nature's Compass에서 테스트가 완료되었습니다.
- 영어 이름 함께 표시: `다이아몬드 (Diamond)`

### Korean Input (한글 입력)
- 채팅, 표지판, 책, 검색창에서 글자가 누락되지 않는 한글 입력
- 한/영 키로 전환 (한/영 키가 없는 키보드는 오른쪽 `Alt`)

### Font (글꼴)
- 컴퓨터에 설치된 글꼴로 게임 전체 글꼴 변경
- 크기, 위치, 두께 조절. 재시작 없이 적용

### In-game Editing (번역 수정)
- 게임 화면에서 `F8`을 누르고 텍스트를 선택하여 직접 수정
- 전체 번역 목록에서 검색, 수정
- 수정 내용 저장, 불러오기, 파일 내보내기

## 지원 버전

| Minecraft | Loader | 테스트한 모드팩 |
|---|---|---|
| 26.3 | NeoForge, Fabric | Vanilla Perfected |
| 26.2 | NeoForge, Fabric | Vanilla Perfected |
| 26.1.2 | NeoForge, Fabric | All the Mods 11, FTB Evolution 2 |
| 1.21.1 | Forge, NeoForge, Fabric, Quilt | All the Mods 10, COBBLEVERSE |
| 1.20.1 | Forge, NeoForge, Fabric, Quilt | Craft to Exile 2, Prominence II |
| 1.19.2 | Forge, Fabric | Cisco's Fantasy Medieval RPG |
| 1.18.2 | Forge, Fabric | Vault Hunters 3, DawnCraft, Create: Astral |
| 1.16.5 | Forge | Roguelike Adventures and Dungeons 2 |
| 1.12.2 | Forge | RLCraft, SkyFactory 4 |

모든 버전에서 같은 jar를 사용합니다. 테스트는 Linux와 Windows에서 진행했습니다. macOS에서는 아직 게임을 실행하지 않았습니다.

## 설치

1. [Releases](https://github.com/moru-gg/mangchi/releases/latest)에서 `mangchi-0.1.1.jar`를 받습니다.
2. 게임 폴더의 `mods`에 이전 버전의 jar가 있으면 삭제합니다.
3. 받은 파일을 `mods`에 넣습니다.
4. 게임을 실행합니다. 번역은 자동으로 적용됩니다.

두 버전의 jar가 함께 있으면 이전 버전이 실행되거나 게임이 시작되지 않습니다.

등록된 번역이 없는 모드는 [모루 앱](https://github.com/moru-gg/moru-app)으로 번역할 수 있습니다. 모루 앱 3.0부터 번역 결과가 게임에 바로 적용됩니다.

## 사용법

| 키 | 동작 |
|---|---|
| `F6` | 망치 화면 열기. 누르고 있으면 원문 표시 |
| `F8` | 번역 수정 모드. 설정에서 "번역가 기능"을 켜야 합니다. |

다른 모드가 사용하는 키는 피해서 지정됩니다(`F6` ~ `F10`). 메인 화면과 일시정지 메뉴의 "번역 설정" 버튼으로도 열 수 있습니다.

설정에서 "모루 번역"을 끄면 모드에 포함된 한국어만 표시합니다.

## 모드팩 제작자

`mangchi/settings.json`을 모드팩에 포함하면 기본 설정으로 사용됩니다. 전체 항목은 [모드팩 설정](docs/modpack.md)을 참고하세요.

```json
{
  "format": 1,
  "key": "F7",
  "off": ["button"]
}
```

## 네트워크

| 대상 | 시점 | 내용 |
|---|---|---|
| `files.moru.gg` | 게임 실행 시, 실행 중(최대 12시간에 한 번), "번역 고르기"를 열 때 | 설치된 모드의 번역 파일, 이미지 번역용 글꼴 다운로드 |
| `moru.gg` | "보내기"를 눌렀을 때 (오프라인이면 연결된 후) | 번역 상태 신고. 전송 내용은 화면에 표시됩니다. |

- 다운로드 서버(Cloudflare)는 IP 주소, 망치 버전, 요청한 파일을 확인할 수 있으며, 요청 기록의 일부를 최대 31일간 보관합니다.
- 번역 파일은 모드마다 하나씩 받으므로, 번역이 등록된 모드의 설치 여부는 요청 기록으로 알 수 있습니다.
- 모드 목록, 모드 파일, 이미지, 글꼴, 직접 수정한 번역은 전송하지 않습니다.

## 성능

Craft to Exile 2 (1.20.1)에서 측정한 프레임당 처리 시간입니다.

| 화면 | 망치 끔 | 망치 켬 |
|---|---|---|
| 월드 | 18.11 ms | 18.14 ms |
| 퀘스트 | 19.19 ms | 19.27 ms |
| 아이템 설명 | 21.26 ms | 21.60 ms |

측정 환경은 GPU가 없는 Linux 서버이며, 컴퓨터에 따라 결과가 다를 수 있습니다.

## 알려진 문제

- 단어 단위로 나누어 그리는 텍스트는 번역되지 않습니다.
- GuideME 안내서는 `F6`을 눌러도 원문이 표시되지 않습니다.
- 26.2, 26.3은 등록된 퀘스트, 안내서 번역이 없어 해당 기능을 테스트하지 못했습니다.
- 1.16.5: Forge 모드 목록에 망치가 표시되지 않습니다.
- 1.12.2: 한글이 게임의 작은 글꼴로 표시됩니다. GUI 크기를 짝수로 설정하면 선명해집니다.

## 빌드

### Requirements
- Java 21
- 네이티브 라이브러리: Rust(rustup), Python 3, cargo-zigbuild, ziglang. Windows용은 xwin 추가

```bash
scan/natives.sh                 # 네이티브 라이브러리 빌드 (전체 플랫폼)
scan/natives.sh linux-x86_64    # 지정한 플랫폼만 빌드
./gradlew build                 # build/libs에 jar 생성
```

네이티브 라이브러리 없이 빌드한 jar는 하드코딩된 텍스트와 이미지 번역을 지원하지 않습니다.

## Project Structure

```
mangchi/
├── core/      # 번역 다운로드, 리소스팩 생성
├── scan/      # 하드코딩된 텍스트 추출, 이미지 렌더링 (Rust)
├── hook/      # 게임, 모드 클래스 변환
├── ui/        # 게임 내 화면
├── loader/    # 로더별 진입점 (Fabric, Forge, NeoForge)
├── data/      # 테스트 데이터
└── docs/      # 문서
```

추출과 렌더링 엔진은 모루 앱과 공유합니다. 소스는 [`moru-core`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-core), [`moru-recipe`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-recipe)에 있습니다.

## Contributing

기여 환영합니다. 버그 신고에는 `logs/latest.log`를 첨부해 주세요. 개발 환경과 코드 구조는 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요. 번역은 이 저장소가 아닌 moru.gg에서 받습니다.

## Special Thanks

- [TheOnlyMann](https://github.com/TheOnlyMann) (맵 번역)
- [StrawberrySushi_](https://github.com/Strawberry-Sushi) (모드팩 번역)
- moru.gg에 번역을 등록한 기여자분들. 번역의 권리는 등록한 사람에게 있습니다.

## Third Party

- [Mod UI Fixes](https://github.com/Strawberry-Sushi/mod-ui-fixes-1.21.1/tree/v1.3.2) (MIT): 화면 수정 코드 일부 사용
- [Pretendard](https://github.com/orioncactus/pretendard) (OFL-1.1): UI 글꼴

그 밖에 jar에 포함된 라이브러리는 [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES)에 있습니다.

## Notice

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.

## License

[MIT License](LICENSE) — Copyright (c) 2026 Moru contributors
