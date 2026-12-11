#!/usr/bin/env bash
set -euo pipefail

# Read-only diagnostics for a manually selected test device, except explicit
# reset of Android graphics statistics. Never installs, clears or uploads data.
package=pe.ruletea.app
case "${1:-capture}" in
  reset)
    adb shell dumpsys gfxinfo "$package" reset
    ;;
  capture)
    echo '=== Device / Android ==='
    adb shell getprop ro.product.model
    adb shell getprop ro.build.version.sdk
    echo '=== Graphics statistics ==='
    adb shell dumpsys gfxinfo "$package"
    echo '=== Process memory ==='
    adb shell dumpsys meminfo "$package"
    ;;
  *)
    echo 'Usage: bash ci/perf_snapshot.sh {reset|capture}' >&2
    exit 2
    ;;
esac
