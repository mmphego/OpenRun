#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash tests/openrun-regressions.sh A B F H I
