#!/usr/bin/env bash
set -euo pipefail
case "${GITHUB_REF:-}:${PROFILE:-}" in
  refs/heads/develop:dev|refs/heads/product:prod) ;;
  *) echo "Invalid branch/profile pair" >&2; exit 1 ;;
esac

# Only include the intended application configuration. Never package a local profile.
test -f "src/main/resources/application-$PROFILE.yml"
./gradlew --no-daemon -Dorg.gradle.java.home="$JAVA_HOME" -PimageProfile="$PROFILE" clean test bootJar
jars=()
for file in build/libs/*.jar; do
  [[ -f "$file" && "$file" != *-plain.jar ]] && jars+=("$file")
done
[[ ${#jars[@]} -eq 1 ]] || { echo "Expected one executable JAR" >&2; exit 1; }
python3 .github/scripts/check-image-jar.py "$PROFILE" "${jars[0]}"
mkdir -p build/image
cp "${jars[0]}" build/image/app.jar
cp Dockerfile build/image/Dockerfile
