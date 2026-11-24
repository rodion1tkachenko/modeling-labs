#!/bin/sh
set -eu
cd "$(dirname "$0")"
mvn -q -DskipTests package
exec java -jar target/modeling-labs.jar "$@"
