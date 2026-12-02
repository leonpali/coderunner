#!/bin/sh
set -u
. /usr/local/lib/coderunner/common.sh

# Flags are passed explicitly because JAVA_TOOL_OPTIONS prints a banner on stderr. The heap is
# capped well below the container limit, so a runaway allocation ends in OutOfMemoryError
# (exit 1) instead of an OOM kill; -UsePerfData stops the JVM from writing hsperfdata files.
JVM_OPTS="-XX:+UseSerialGC -XX:-UsePerfData -XX:MaxRAMPercentage=60"

require_source /code/Main.java
SRC="$BUILD_DIR/src"
CLASSES="$BUILD_DIR/classes"
mkdir -p "$SRC" "$CLASSES"
cp /code/*.java "$SRC"/
cd "$SRC" || exit 1

javac_all() {
    javac -J-XX:+UseSerialGC -J-XX:-UsePerfData -J-XX:TieredStopAtLevel=1 -J-Duser.language=en \
        -encoding UTF-8 -d "$CLASSES" *.java
}

# A single upload is always saved as Main.java, but javac wants a public class in a file of the
# same name. Retry once under the name javac asks for, so "public class Hello" works too.
build() {
    javac_all > "$BUILD_DIR/javac.log" 2>&1 && return 0
    cls=$(sed -n 's/^Main\.java:[0-9]*: error: class \([A-Za-z_][A-Za-z0-9_]*\) is public, should be declared in a file named .*/\1/p' \
        "$BUILD_DIR/javac.log" | head -n 1)
    if [ -z "$cls" ] || [ -e "$cls.java" ]; then
        cat "$BUILD_DIR/javac.log"
        return 1
    fi
    mv Main.java "$cls.java"
    echo "$cls" > "$BUILD_DIR/main-class"
    javac_all
}

compile_step build

MAIN=Main
[ -f "$BUILD_DIR/main-class" ] && MAIN=$(cat "$BUILD_DIR/main-class")
if [ ! -f "$CLASSES/$MAIN.class" ]; then
    # A single file whose only top-level class isn't public, e.g. "class Hello".
    tops=$(cd "$CLASSES" && ls -- *.class 2>/dev/null | grep -v '[$]')
    if [ "$(ls /code/*.java | wc -l)" -eq 1 ] && [ "$(echo "$tops" | grep -c .)" -eq 1 ]; then
        MAIN=${tops%.class}
    else
        echo "No class to run: Main.java must declare class Main, or a single public class with a main method"
        exit 100
    fi
fi

cd /tmp || exit 1
# shellcheck disable=SC2086
run_step java $JVM_OPTS -cp "$CLASSES" "$MAIN"
