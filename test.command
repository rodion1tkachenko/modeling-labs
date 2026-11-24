#!/bin/sh
set -eu
cd "$(dirname "$0")"
mvn -q test
for module in src/main/resources/static/*.js; do
  node --input-type=module --check < "$module"
done
