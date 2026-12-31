#!/usr/bin/env bash
# A Gradle check (the screen check, the device previews; (2.95.8) also the build, the unit tests
# and lint, in both apps) that tells a failed check from a failed download.
# Usage: gradle-check.sh <log file> -- <gradle arguments...>
#
# These checks need Robolectric's libraries, which only they use, so they come from Maven Central
# more often than the rest; Central sometimes answers "429 Too Many Requests" to GitHub's
# runners. When a run fails only because something couldn't be downloaded, it waits and tries
# again (three tries in all, 90 s then 180 s apart). It never retries a check that ran and failed.
# Robolectric's Android jar comes through Gradle too (robolectricSdk in the app's build file), so a
# refused download fails before any test runs and is retried here; the tests never go online.
#
# Exit: 0 passed; 1 the check failed (a page crashed, a test failed, it didn't compile);
# 2 it couldn't download what it needs.
set -u
log=$1; shift
if [ "${1:-}" = "--" ]; then shift; fi
# (2.92.2) Also a Gradle plugin that couldn't be fetched: Gradle reports that as "could not resolve
# plugin artifact" (plugin "was not found"), with the repository's refusal only in --info.
download='Could not (GET|HEAD|download|resolve all)|could not resolve plugin artifact|Received status code (408|429|5[0-9][0-9])|Too Many Requests|Connection reset|Read timed out|Remote host terminated the handshake'
ran='There were failing tests|tests completed, [0-9]+ failed|Compilation error|e: file:|Lint found errors'
for try in 1 2 3; do
  if gradle "$@" 2>&1 | tee "$log"; [ "${PIPESTATUS[0]}" -eq 0 ]; then exit 0; fi
  # The check ran and failed, or failed for another reason: that's the answer.
  # A library that isn't there at all ("Could not find", and no server refused) won't appear by waiting.
  if grep -qE 'Could not find [a-z]' "$log" && ! grep -qE 'Received status code|Too Many Requests' "$log"; then exit 1; fi
  if grep -qE "$ran" "$log" || ! grep -qE "$download" "$log"; then exit 1; fi
  if [ "$try" -lt 3 ]; then
    wait=$((try * ${GRADLE_CHECK_WAIT:-90}))
    echo "::warning::Couldn't download a library the check needs (try $try of 3); trying again in $wait s"
    sleep "$wait"
  fi
done
exit 2
