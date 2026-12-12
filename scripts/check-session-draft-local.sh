#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
compiler=$(command -v kotlinc)
compiler=$(readlink -f "$compiler")
coroutines=${COROUTINES_JAR:-"$(dirname "$(dirname "$compiler")")/lib/kotlinx-coroutines-core-jvm.jar"}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
src=app/src/main/java/com/doxaiz/netoptimizer/core/session
kotlinc -cp "$coroutines" scripts/session-draft-stubs/android/content/Context.kt \
    "$src/SessionDraft.kt" "$src/SessionProgress.kt" "$src/SessionDraftStore.kt" \
    scripts/SessionDraftStoreSmoke.kt -include-runtime -d "$tmp/draft.jar"
java -cp "$tmp/draft.jar:$coroutines" SessionDraftStoreSmokeKt
