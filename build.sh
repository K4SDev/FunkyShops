#!/bin/sh
# Builds dist/FunkyShops-<version>.jar. Put a CraftBukkit 1060 or Poseidon server jar at lib/craftbukkit.jar first.
set -e
cd "$(dirname "$0")"
[ -f lib/craftbukkit.jar ] || { echo "Copy your CraftBukkit 1060 / Poseidon server jar to lib/craftbukkit.jar"; exit 1; }
VER=$(sed -n 's/^version: "\(.*\)"/\1/p' src/main/resources/plugin.yml)
rm -rf build && mkdir -p build dist
javac -source 8 -target 8 -encoding UTF-8 -nowarn -cp lib/craftbukkit.jar -d build $(find src/main/java -name "*.java")
cp src/main/resources/plugin.yml build/
(cd build && jar cf "../dist/FunkyShops-$VER.jar" .)
echo "Built dist/FunkyShops-$VER.jar"
