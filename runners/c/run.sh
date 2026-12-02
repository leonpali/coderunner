#!/bin/sh
set -u
. /usr/local/lib/coderunner/common.sh

require_source /code/main.c
# gnu17 rather than c17 so POSIX and common extensions (M_PI, strdup, getline) are declared.
# Every .c file is a translation unit; headers are found through -I/code.
compile_step gcc -std=gnu17 -O2 -Wall -fdiagnostics-color=never -I/code -o "$BUILD_DIR/main" /code/*.c -lm
run_step "$BUILD_DIR/main"
