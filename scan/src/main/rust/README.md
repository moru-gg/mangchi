# 네이티브 라이브러리

`src/lib.rs`는 Java와 엔진을 연결하는 JNI 코드입니다. 엔진은 [모루 앱](https://github.com/moru-gg/moru-app/tree/mangchi)과 공유합니다.

- [`moru-core`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-core): 모드 클래스의 텍스트 추출 ([`jar/code_text.rs`](https://github.com/moru-gg/moru-app/blob/mangchi/crates/moru-core/src/jar/code_text.rs)), 번역문의 값 순서 결정 ([`order.rs`](https://github.com/moru-gg/moru-app/blob/mangchi/crates/moru-core/src/order.rs))
- [`moru-recipe`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-recipe), [`moru-picture`](https://github.com/moru-gg/moru-app/tree/mangchi/crates/moru-picture): 이미지 속 글자 렌더링

사용하는 엔진 커밋은 `Cargo.toml`에 지정되어 있습니다.

## 빌드

```bash
scan/natives.sh                                            # 전체 플랫폼
scan/natives.sh linux-x86_64                               # 지정한 플랫폼
MORU_APP=/path/to/moru-app scan/natives.sh linux-x86_64    # 로컬 엔진 소스 사용
```

필요한 도구는 [`scan/natives.sh`](../../../natives.sh)에 있습니다.
