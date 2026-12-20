#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
runtime=${1:-"$HOME/touchline-grf-manager"}
upstream=3d9e754720a95621bba6475c4d3b0d56fe919014
if [[ $(git -C football rev-parse HEAD) != "$upstream" ]]; then
  echo "Expected GRF $upstream" >&2
  exit 1
fi
mkdir -p "$runtime"
runtime=$(realpath "$runtime")
build_id=$(
  {
    echo "$upstream"
    c++ --version
    python3 --version
    sha256sum tools/build_grf_linux.sh tools/grf_{facts,manager}.patch tools/grf/*.{hpp,cpp} tools/grf_manager.py
  } | sha256sum | cut -d' ' -f1
)
work="$runtime/$build_id"
mkdir -p "$work"
g++ -std=c++14 -Wall -Wextra -Werror tools/grf/tests/rules.cpp -o "$work/rules"
"$work/rules"
if [[ ! -d "$work/source" ]]; then
  stage=$(mktemp -d "$work/stage.XXXXXXXX")
  git -C football archive "$upstream" | tar -x -C "$stage"
  for patch in grf_facts grf_manager; do
    git -C "$stage" apply "$PWD/tools/$patch.patch"
  done
  cp tools/grf/*.{hpp,cpp} "$stage/third_party/gfootball_engine/src/"
  printf '%s\n' "$build_id" > "$stage/third_party/gfootball_engine/manager-build-id"
  mv -T "$stage" "$work/source"
fi
python3 -m venv "$runtime/venv"
python="$runtime/venv/bin/python"
site_packages=$("$python" -c 'import sysconfig; print(sysconfig.get_paths()["purelib"])')
if [[ -n "${GRF_DEPENDENCY_PYTHON:-}" ]]; then
  "$GRF_DEPENDENCY_PYTHON" -c 'import sysconfig; print(sysconfig.get_paths()["purelib"])' > "$site_packages/grf-dependencies.pth"
else
  "$python" -m pip install 'numpy==1.26.4' 'opencv-python-headless==4.11.0.86' 'gym==0.26.2' absl-py psutil six
fi

engine="$work/source/third_party/gfootball_engine"
cmake -S "$engine" -B "$work/build" -G Ninja
cmake --build "$work/build" -j "${GRF_BUILD_JOBS:-4}"
ln -sfn "$engine" "$work/source/gfootball_engine"
ln -sfn "$work/build/libgame.so" "$engine/_gameplayfootball.so"
ln -sfn "$work/source/third_party/fonts" "$engine/fonts"
printf '%s\n' "$work/source" > "$site_packages/touchline-grf.pth"
"$python" -c 'import gfootball_engine as g; assert hasattr(g.GameEnv, "advance_manager")'
echo "GRF manager $build_id ready at $python"
