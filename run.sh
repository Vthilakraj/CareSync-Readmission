#!/bin/sh
set -eu
cd "$(dirname "$0")"
javac -encoding UTF-8 --release 17 -d out src/*.java
java -cp out Drivers
exec java -cp 'out:lib/*' CareSync
