#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
runtime=${1:-"$HOME/touchline-grf"}
mkdir -p "$runtime/source"
runtime=$(realpath "$runtime")
git -C football archive HEAD | tar -x -C "$runtime/source"
git -C "$runtime/source" apply "$PWD/tools/grf_shots.patch"
python3 -m venv "$runtime/venv"
python="$runtime/venv/bin/python"
"$python" -m pip install 'numpy==1.26.4' 'opencv-python-headless==4.11.0.86' 'gym==0.26.2' absl-py psutil six

engine="$runtime/source/third_party/gfootball_engine"
cmake -S "$engine" -B "$runtime/build" -G Ninja
cmake --build "$runtime/build" -j "${GRF_BUILD_JOBS:-4}"
ln -sfn "$engine" "$runtime/source/gfootball_engine"
ln -sfn "$runtime/build/libgame.so" "$engine/_gameplayfootball.so"
ln -sfn "$runtime/source/third_party/fonts" "$engine/fonts"
site_packages=$("$python" -c 'import sysconfig; print(sysconfig.get_paths()["purelib"])')
printf '%s\n' "$runtime/source" > "$site_packages/touchline-grf.pth"
"$python" -c 'import gfootball_engine; print("GRF native engine loaded")'
