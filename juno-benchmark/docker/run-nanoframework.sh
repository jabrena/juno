#!/bin/sh
# Usage (inside juno-benchmark/nanoframework, with the NanoFramework solution mounted at /src):
#   run-nanoframework.sh [time limit in seconds]
# Builds LoopAndGpioBenchmark.nfproj with dotnet msbuild and the nanoFramework project system, then loads its .pe
# with the packages' .pe files on the nanoclr virtual device until the first complete round.
set -eu
limit="${1:-1800}"
cp -r /src /tmp/solution
ln -s /opt/nanoframework/packages /tmp/solution/packages
cd /tmp/solution/LoopAndGpioBenchmark
dotnet msbuild LoopAndGpioBenchmark.nfproj -nologo -p:Configuration=Release \
    -p:NanoFrameworkProjectSystemPath=/opt/nanoframework/v1.0/ \
    -p:NF_MDP_MSBUILDTASK_PATH=/opt/nanoframework/mdp/tasks/net10.0 >&2
packages=/opt/nanoframework/packages
timeout -k 5 "$limit" nanoclr run --assemblies \
    "$packages/nanoFramework.CoreLibrary.1.17.11/lib/mscorlib.pe" \
    "$packages/nanoFramework.Runtime.Events.1.11.39/lib/nanoFramework.Runtime.Events.pe" \
    "$packages/nanoFramework.System.Device.Gpio.1.1.64/lib/System.Device.Gpio.pe" \
    bin/Release/LoopAndGpioBenchmark.pe 2>&1 | {
    while IFS= read -r line; do
        printf '%s\n' "$line"
        case "$line" in
            *gpio-frequency*|*'gpio-toggle unsupported'*)
                pkill -f nanoclr || true
                exit 0
                ;;
        esac
    done
    echo "run-nanoframework.sh: no complete round within ${limit} s" >&2
    exit 1
}
