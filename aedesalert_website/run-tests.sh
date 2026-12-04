#!/bin/sh
# Compiles AedesAlert with the checks in test/ and runs them (needs Java 17 or newer).
cd "$(dirname "$0")" || exit 1
mkdir -p out-test
javac --release 17 -d out-test $(find src test -name '*.java') || exit 1
exec java -cp out-test ph.aedesalert.MissingWeekTest
