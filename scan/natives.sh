#!/usr/bin/env bash
# 네이티브 라이브러리를 빌드하여 src/main/resources/natives에 저장
#
# natives.sh                             전체 플랫폼
# natives.sh linux-x86_64                지정한 플랫폼
# MORU_APP=<폴더> natives.sh             로컬 moru-app 소스 사용
#
# 필요한 도구
# - 공통: rustup, Python 3
# - Linux, macOS: pip install cargo-zigbuild ziglang
# - Windows: cargo install xwin
#            xwin --accept-license --arch x86_64,aarch64 splat --output "$XWIN"
set -euo pipefail
cd "$(dirname "$0")/src/main/rust"
out=../resources/natives
mkdir -p "$out"

# 오류 메시지에 들어가는 소스 경로에서 빌드 환경의 경로 제거
cargo=${CARGO_HOME:-$HOME/.cargo}
flags="--remap-path-prefix=$PWD=scan --remap-path-prefix=$cargo/git/checkouts="
options=()
if [[ -n ${MORU_APP:-} ]]; then
    flags+=" --remap-path-prefix=$MORU_APP=moru-app"
    for crate in moru-core moru-recipe; do
        options+=(--config "patch.'https://github.com/moru-gg/moru-app'.$crate.path='$MORU_APP/crates/$crate'")
    done
else
    options+=(--locked)
fi
# 레지스트리 서버 이름이 포함된 폴더 경로 제거
cargo fetch "${options[@]}"
for folder in "$cargo"/registry/src/*; do flags+=" --remap-path-prefix=$folder="; done

for system in ${@:-linux-x86_64 linux-aarch64 macos-x86_64 macos-aarch64 windows-x86_64 windows-aarch64}; do
    arch=${system#*-}
    case $system in
        linux-*)
            # glibc 2.17 이상
            target=$arch-unknown-linux-gnu made=libscan.so name=$system.so
            RUSTFLAGS=$flags cargo zigbuild --release "${options[@]}" --target "$target.2.17" ;;
        macos-*)
            target=$arch-apple-darwin made=libscan.dylib name=$system.dylib
            # Rust가 지원하는 최소 macOS 버전
            [[ $arch = aarch64 ]] && oldest=11.0 || oldest=10.12
            MACOSX_DEPLOYMENT_TARGET=$oldest \
                RUSTFLAGS="$flags -Clink-arg=-Wl,-install_name,$name -Clink-arg=-Wl,-dead_strip_dylibs" \
                cargo zigbuild --release "${options[@]}" --target "$target" ;;
        windows-*)
            target=$arch-pc-windows-msvc made=scan.dll name=$system.dll
            # C 런타임 정적 링크. Visual C++ 재배포 패키지 불필요
            RUSTFLAGS="$flags -Clinker=rust-lld -Clink-arg=/Brepro -Ctarget-feature=+crt-static -Lnative=$XWIN/crt/lib/$arch
                -Lnative=$XWIN/sdk/lib/um/$arch -Lnative=$XWIN/sdk/lib/ucrt/$arch" \
                cargo build --release "${options[@]}" --target "$target" ;;
    esac
    cp "${CARGO_TARGET_DIR:-target}/$target/release/$made" "$out/$name"
done

if grep -lF -e "$HOME" -e "$PWD" -e "$(id -un)" "$out"/*; then
    echo "error: the libraries above contain paths or names of the build machine" >&2
    exit 1
fi
# 라이선스 목록은 빌드한 플랫폼과 관계없이 전체 플랫폼 기준으로 생성
notices=$(cargo metadata --format-version 1 "${options[@]}" \
    --filter-platform={x86_64,aarch64}-{unknown-linux-gnu,apple-darwin,pc-windows-msvc} | python3 ../../../notices.py)
echo "$notices" > ../../../../THIRD_PARTY_NOTICES
# 모드가 라이브러리를 로드하기 전에 확인하는 체크섬
(cd "$out" && shasum -a 256 -- *-*.* > SHA256SUMS)
ls -l "$out"
