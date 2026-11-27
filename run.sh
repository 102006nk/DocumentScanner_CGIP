#!/usr/bin/env bash
set -e
DIR="$( cd "$( dirname "${BASH_SOURCE[0]}" )" >/dev/null 2>&1 && pwd )"
cd "$DIR"

echo "==============================================================================="
echo "Starting Document Scanner (Java 25 + JavaFX 25 + OpenCV + LWJGL OpenGL FBO)"
echo "==============================================================================="

mvn javafx:run -pl frontend
