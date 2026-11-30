#!/bin/sh
# Compiles and starts AedesAlert (needs Java 17 or newer). Open http://localhost:8080
cd "$(dirname "$0")" || exit 1
mkdir -p out
javac --release 17 -d out $(find src -name '*.java') || exit 1
exec java -cp out ph.aedesalert.App "$@"
