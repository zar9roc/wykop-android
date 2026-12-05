#!/usr/bin/env bash
# Gradle z automatycznym zdjeciem blokady plikow na Windows.
#
# Objaw: ":app:processDebugResources" -> "Couldn't delete ...\R.jar" / "Proces nie moze
# uzyskac dostepu do pliku, poniewaz jest on uzywany przez inny proces". Plik trzyma
# otwarty demon Gradle (lub demon Kotlina) z poprzedniego builda.
#
# Skrypt uruchamia ./gradlew z podanymi argumentami; jesli build padnie na blokadzie
# pliku, zatrzymuje demony Gradle (./gradlew --stop), ubija demona Kotlina i ponawia
# build RAZ. Inne bledy przechodza bez zmian (ten sam kod wyjscia).
#
# Uzycie:  scripts/gradlew-unlock.sh :app:assembleDebug [inne argumenty gradle]
# Uwaga: --stop zatrzymuje tez demona uzywanego przez Android Studio - IDE uruchomi
# nowy przy nastepnym sync/buildzie.

set -uo pipefail

cd "$(dirname "$0")/.."

LOCK_PATTERN="Couldn't delete|Unable to delete|being used by another process|używany przez inny proces|u.ywany przez inny proces|AccessDeniedException|The process cannot access the file"

run_gradle() {
    local log="$1"
    shift
    ./gradlew "$@" 2>&1 | tee "$log"
    return "${PIPESTATUS[0]}"
}

release_locks() {
    echo ">>> Blokada pliku - zatrzymuje demony Gradle i Kotlina..."
    ./gradlew --stop -q || true
    # Demon Kotlina nie jest zatrzymywany przez --stop.
    powershell.exe -NoProfile -Command \
        "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { \$_.CommandLine -match 'KotlinCompileDaemon|kotlin-daemon' } | ForEach-Object { Write-Output ('    kill kotlin daemon pid=' + \$_.ProcessId); Stop-Process -Id \$_.ProcessId -Force -ErrorAction SilentlyContinue }" \
        || true
}

log="$(mktemp -t gradlew-unlock.XXXXXX)"
trap 'rm -f "$log"' EXIT

run_gradle "$log" "$@"
status=$?

if [ "$status" -ne 0 ] && grep -Eq "$LOCK_PATTERN" "$log"; then
    release_locks
    echo ">>> Ponawiam: ./gradlew $*"
    run_gradle "$log" "$@"
    status=$?
fi

exit "$status"
