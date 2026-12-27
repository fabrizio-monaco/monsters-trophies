#!/usr/bin/env bash
# Starts a Minecraft server with Monsters' Trophies. Needs Java 25: https://adoptium.net
set -e
cd "$(dirname "$0")"
URL="https://fill-data.papermc.io/v1/objects/4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80/paper-26.3-278.jar"
SHA="4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
V=$("$JAVA" -version 2>&1 | sed -n 's/.*version "\([0-9]*\).*/\1/p' | head -1) || true
if [ "${V:-0}" -lt 25 ]; then echo "Java 25 or newer is needed (found: ${V:-none}). Get it from https://adoptium.net"; exit 1; fi
sum() { if command -v sha256sum >/dev/null; then sha256sum "$1"; else shasum -a 256 "$1"; fi | cut -d' ' -f1; }
if [ ! -f paper.jar ]; then
  echo "Downloading the Paper server ..."
  curl -fL -o paper.part "$URL"
  if [ "$(sum paper.part)" != "$SHA" ]; then echo "The download is damaged, please try again."; rm -f paper.part; exit 1; fi
  mv paper.part paper.jar
fi
if ! grep -qs '^eula=true' eula.txt; then
  echo "Running a Minecraft server requires accepting Mojang's EULA: https://aka.ms/MinecraftEULA"
  read -r -p "Do you accept it? Type yes: " answer
  [ "$answer" = yes ] || exit 1
  echo "eula=true" > eula.txt
fi
exec "$JAVA" -Xms1G -Xmx3G -jar paper.jar --nogui
