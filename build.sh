#!/bin/bash
# Compile and test in this project only. No deployment or application startup.
set -euo pipefail
cd "$(dirname "$0")"
case "${1:-test}" in
  jar|test|bundle) ;;
  *) echo "Usage: ./build.sh [jar|test|bundle]" >&2; exit 2 ;;
esac

if [[ -n "${JAVA_HOME:-}" ]]; then
  export PATH="$JAVA_HOME/bin:$PATH"
elif [[ -x /opt/homebrew/opt/openjdk/bin/javac ]]; then
  export PATH="/opt/homebrew/opt/openjdk/bin:$PATH"
fi
home=${MW_HOME:-/Applications/MotiveWave.app/Contents}
sdk=${MW_SDK:-"$home/Java/mwave_sdk.jar"}
runtime=${MW_RUNTIME:-"$home/Java/*:$home/javafx/*"}
if [[ ! -r "$sdk" ]]; then
  echo "Set MW_SDK to the path of your local mwave_sdk.jar." >&2
  exit 1
fi
mkdir -p build dist
work=$(mktemp -d build/pullback.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/main" "$work/test" "$work/classes" "$work/checks"
name=RSIStochasticPullback
jarfile="$work/$name.jar"

# The SDK in some Mac builds omits InnerClasses metadata for common.Enums.
# Use the public types' binary names only in that build's temporary copies.
lint=all
javap -classpath "$sdk" -verbose com.motivewave.platform.sdk.common.Enums > "$work/enums"
if ! grep -q '^InnerClasses:' "$work/enums"; then lint=all,-auxiliaryclass; fi
prepare_sources() {
  local dest=$1 source
  shift
  for source in "$@"; do
    if [[ $lint == all ]]; then
      cp "$source" "$dest/"
    else
      sed 's/Enums\./com.motivewave.platform.sdk.common.Enums$/g' "$source" > "$dest/$(basename "$source")"
    fi
  done
}
flags=(--release 25 -proc:none -encoding UTF-8 -Xlint:"$lint" -Werror)
prepare_sources "$work/main" src/com/qseworks/pullback/*.java
javac "${flags[@]}" -classpath "$sdk" -d "$work/classes" "$work/main/"*.java
jar --create --file "$jarfile" --date=2025-01-01T00:00:00Z --no-manifest -C "$work/classes" com
if [[ ${1:-test} != jar ]]; then
  prepare_sources "$work/test" test/com/qseworks/pullback/*.java test/headless/Settings.java
  javac "${flags[@]}" -classpath "$jarfile:$sdk" -d "$work/checks" "$work/test/"*.java
  cp_base="$jarfile:$sdk:$runtime"
  java -Djava.awt.headless=true -classpath "$cp_base:$work/checks" \
    com.qseworks.pullback.JarTest "$jarfile"
  java -Djava.awt.headless=true -classpath "$jarfile:$work/checks" \
    com.qseworks.pullback.EngineTest
  java -Djava.awt.headless=true -classpath "$work/checks:$cp_base" \
    com.qseworks.pullback.StudyTest "$jarfile"
fi
mv "$jarfile" "dist/$name.jar"
printf 'Built dist/%s.jar\n' "$name"
if [[ ${1:-test} == bundle ]]; then
  zip -q -X "$work/$name-source-tests.zip" README.md .gitignore build.sh \
    src/com/qseworks/pullback/*.java test/com/qseworks/pullback/*.java \
    test/headless/Settings.java fixtures/*.csv
  mv "$work/$name-source-tests.zip" dist/
  printf 'Built dist/%s-source-tests.zip\n' "$name"
fi
