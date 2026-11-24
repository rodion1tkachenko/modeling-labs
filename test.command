#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p build/tests
javac -encoding UTF-8 --release 21 -d build/tests src/*.java tests/*.java
java -cp build/tests SimulationCheck
node --check web/app.js
