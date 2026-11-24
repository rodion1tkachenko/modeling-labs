#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build
javac -encoding UTF-8 --release 21 -d build src/*.java
exec java -cp build Main "$@"
