"""THIRD_PARTY_NOTICES 생성: cargo metadata | notices.py > THIRD_PARTY_NOTICES

natives.sh에서 빌드 후 실행.
"""
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).parent
GRANT = "Permission is hereby granted"
# 배포된 크레이트에 라이선스 파일이 없는 경우의 저작권 표시
WITHOUT_FILE = {"jni": "Copyright (c) 2016 Prevoty, Inc. and jni-rs contributors"}

about = json.load(sys.stdin)
packages = {package["id"]: package for package in about["packages"]}
needs = {node["id"]: node["deps"] for node in about["resolve"]["nodes"]}


def in_the_library():
    """라이브러리에 포함되는 크레이트. 테스트, 빌드 스크립트, 매크로 전용 크레이트는 제외."""
    inside, left = set(), [about["resolve"]["root"]]
    while left:
        for need in needs[left.pop()]:
            of = packages[need["pkg"]]
            is_used = any(kind["kind"] is None for kind in need["dep_kinds"])
            is_macro = any("proc-macro" in target["kind"] for target in of["targets"])
            if is_used and not is_macro and of["id"] not in inside:
                inside.add(of["id"])
                left.append(of["id"])
    # 레지스트리 외의 크레이트는 moru-app의 코드이며 이 저장소와 라이선스가 같음
    others = [packages[each] for each in inside if (packages[each]["source"] or "").startswith("registry+")]
    return sorted(others, key=lambda each: (each["name"], each["version"]))


def texts(crate):
    files = sorted(Path(crate["manifest_path"]).parent.iterdir())
    named = {file.name.upper(): file for file in files if re.match("(?i)licen[cs]e|copying|copyright|notice", file.name)}
    # 여러 라이선스 중 선택할 수 있으면 MIT 적용
    chosen = [name for name in named if "MIT" in name] or list(named)
    chosen += [name for name in named if name not in chosen and re.match("COPYRIGHT|NOTICE|.*UNICODE", name)]
    if chosen:
        return [named[name].read_text("utf-8") for name in chosen]
    if crate["name"] in WITHOUT_FILE:
        return [f"{WITHOUT_FILE[crate['name']]}\n\n{mit}"]
    sys.exit(f"{crate['name']} {crate['version']} has no licence file")


def section(title, text):
    return f"{'=' * 80}\n{title}\n{'-' * 80}\n{text}\n"


mit = (HERE / "../LICENSE").read_text("utf-8")
mit = mit[mit.index(GRANT):].strip()
# 본문이 같은 라이선스는 하나로 합치고 저작권 표시는 모두 기재
same = {}
for crate in in_the_library():
    for text in texts(crate):
        text = "\n".join(line.rstrip() for line in text.strip().splitlines())
        names, grant, rest = text.partition(GRANT)
        is_mit = grant and " ".join((grant + rest).split()) == " ".join(mit.split())
        names = [line for line in names.splitlines() if line and not re.fullmatch(r"(?i)(the )?mit licen[cs]e( \(mit\))?", line)]
        key = "MIT" if is_mit else " ".join(text.split())
        of = same.setdefault(key, (mit if is_mit else text, []))[1]
        of.append(f"{crate['name']} {crate['version']} ({crate['repository']})" + "".join(f"\n    {name}" for name in names if is_mit))

serde = next(each for each in packages.values() if each["name"] == "serde")
apache = (Path(serde["manifest_path"]).parent / "LICENSE-APACHE").read_text("utf-8").strip("\n")
print("Mangchi's jar has these in it. Mod UI Fixes is in LICENSE, and the font's licence lies beside the font.\n")
print(section("Kotlin's standard library (https://github.com/JetBrains/kotlin)", (
    "Only what Mangchi calls of it, under the name gg.moru.mangchi.kotlin.\n\n"
    f"Copyright 2010-2026 JetBrains s.r.o. and respective authors and developers\n\n{apache}")))
print("What follows is in the library written in Rust.\n")
print(section("Rust's standard library (https://github.com/rust-lang/rust)", f"Copyright (c) The Rust Project Contributors\n\n{mit}"))
print("\n".join(section("\n".join(of), text) for text, of in sorted(same.values(), key=lambda each: -len(each[1]))), end="")
