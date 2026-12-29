# 모드팩 설정

**한국어** | [English](modpack_EN.md)

망치는 모든 모드팩에 포함할 수 있습니다. `mangchi/settings.json`에는 변경할 항목만 작성합니다. `mangchi` 폴더의 다른 파일은 포함하지 않습니다.

```json
{
  "format": 1,
  "key": "F7",
  "off": ["button", "notices"],
  "on": ["logos"],
  "names": "beside",
  "chosen": {
    "ko_kr": { "modpack": "6b117fe1-cad0-49e2-ae48-1400850d0f23" }
  }
}
```

| 이름 | 값 | 생략 시 |
|---|---|---|
| `key` | 망치 화면을 여는 키. `F1` ~ `F25`. `""`는 키 없음 | `F6` ~ `F10` 중 다른 모드가 사용하지 않는 첫 번째 키 |
| `off` | 끌 기능 | 없음 |
| `on` | 켤 기능 | 없음 |
| `names` | 영어 이름 표시. `"beside"`는 아이템, 블록, 몹 이름 옆(`다이아몬드 (Diamond)`), `"below"`는 아이템 이름 아래 | 표시하지 않음 |
| `chosen` | 언어별로 사용할 번역. moru.gg 번역 주소의 마지막 부분 | 자동 선택 |

## `off`

| 값 | 기능 |
|---|---|
| `moru` | 모루 번역 전체. 모드와 모드팩에 포함된 번역만 표시 |
| `button` | 메인 화면과 일시정지 메뉴의 버튼 |
| `updates` | 새 번역 다운로드 |
| `code` | 하드코딩된 텍스트 번역 |
| `quests` | 퀘스트 번역 |
| `pictures` | 이미지 번역 전체 |
| `guide-pictures` | 퀘스트, 안내서의 이미지 번역 |
| `menu-pictures` | 메뉴의 이미지 번역 |
| `texts` | 망치가 형식을 모르는 모드팩 파일의 텍스트 번역 |
| `search` | 영어 이름, 초성 검색 |
| `typing` | 한글 입력 |
| `notices` | 알림 |
| `mcjtylib_icons` | McJtyLib 툴팁의 아이템 아이콘 수정 |
| `custommachinery_mods` | Custom Machinery 블록 목록의 모드 이름 수정 |
| `mekanism_gauges` | JEI에서 Mekanism 게이지 클릭 수정 |

## `on`

| 값 | 기능 |
|---|---|
| `logos` | 로고 이미지 번역 |
| `typing` | 게임 언어가 한국어가 아닐 때의 한글 입력 |
| `translator` | 번역 수정("번역가 기능") |
