#!/usr/bin/env sh
# Compila a física (sem Minecraft) e corre os testes. Precisa de um JDK 21 (javac).
set -e
cd "$(dirname "$0")/.."
rm -rf /tmp/rlcars-out && mkdir -p /tmp/rlcars-out
javac -d /tmp/rlcars-out src/main/java/com/rlcars/physics/*.java physics-test/PhysicsTest.java
java -cp /tmp/rlcars-out PhysicsTest
