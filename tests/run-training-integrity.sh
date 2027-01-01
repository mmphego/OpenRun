#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
bash tests/openrun-regressions.sh C D E G
