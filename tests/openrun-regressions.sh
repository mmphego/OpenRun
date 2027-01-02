#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

json_jar=${JSON_JAR:-.ci/json.jar}
kxml_jar=${KXML2_JAR:-.ci/kxml.jar}
if [[ ! -f "$json_jar" || ! -f "$kxml_jar" ]]; then
  echo "Run python3 scripts/run-host-tests.py to provision the pinned JARs, or set JSON_JAR and KXML2_JAR." >&2
  exit 2
fi

classes=$(mktemp -d)
trap 'rm -rf -- "$classes"' EXIT
classpath="$json_jar:$kxml_jar"
sources=app/src/main/java
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release 17 -cp "$classpath" -d "$classes" \
  -sourcepath "$sources:tests/storage-host:tests/host" \
  tests/storage-host/app/rwun/{OpenRunRegressionTest,TrackingService}.java
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -Xmx192m -cp "$classes:$classpath" app.rwun.OpenRunRegressionTest "$@"
