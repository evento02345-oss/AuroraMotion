#!/usr/bin/env bash
# AURORA Motion — ADB Verification Helper Script
# Usage: bash scripts/adb_verify_aurora.sh [com.auroramotion.app.debug]

PKG="${1:-com.auroramotion.app.debug}"
echo "=== AURORA Motion ADB Diagnostics for $PKG ==="

echo -e "\n[1] Device & OS Info"
adb shell getprop ro.product.manufacturer
adb shell getprop ro.product.model
adb shell getprop ro.build.version.release
adb shell getprop ro.build.version.sdk

echo -e "\n[2] Memory Footprint (PSS) — Check Idle <= 30MB / Active <= 60MB"
adb shell dumpsys meminfo "$PKG" | grep -E "TOTAL PSS|TOTAL|Graphics|GL mtrack|Native Heap|Dalvik Heap"

echo -e "\n[3] Graphics Frame Stats (Jank & Frame Time)"
adb shell dumpsys gfxinfo "$PKG" | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile"

echo -e "\n[4] Check Active Overlay Windows (Should be 0 when idle)"
adb shell dumpsys window windows | grep -i "$PKG" || echo "No active windows found (Idle OK)"

echo -e "\n[5] Check Running Services"
adb shell dumpsys activity services "$PKG" | grep -E "ServiceRecord|isForeground" || echo "No active services"

echo -e "\n[6] Quick Permission Revocation Stress Test Hint:"
echo "  Run while effect is showing: adb shell appops set $PKG SYSTEM_ALERT_WINDOW deny"
echo "  Restore permission:          adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow"
echo "  Reset battery stats for 24h: adb shell dumpsys batterystats --reset"
