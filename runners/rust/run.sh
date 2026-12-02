#!/bin/sh
set -u
. /usr/local/lib/coderunner/common.sh

SRC=/code/main.rs
require_source "$SRC"
compile_step rustc --edition 2021 -O -o "$BUILD_DIR/main" "$SRC"
run_step "$BUILD_DIR/main"
