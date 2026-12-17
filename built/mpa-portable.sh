#!/bin/sh
cd -- "$(dirname -- "$0")" || exit 1
exec java -Xmx3000m -jar "mpa-portable-${project.version}.jar"