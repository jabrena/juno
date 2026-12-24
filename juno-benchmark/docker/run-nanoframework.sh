#!/bin/sh
# Usage (inside juno-benchmark/nanoframework, with the NanoFramework solution mounted at /src):
#   run-nanoframework.sh <board id> <time limit in seconds>
# Builds LoopAndGpioBenchmark.nfproj with dotnet msbuild and the nanoFramework project system, for the board's LED,
# deploys its .pe with the packages' .pe files into the flash image of the board's nanoFramework firmware, and boots it
# on the board's Espressif QEMU machine until the first complete round. With no debugger attached, nanoCLR writes
# Console output as plain text to UART0.
set -eu
. /benchmark/boards.sh
board_settings "$1"
limit="$2"
if [ -z "${NANOFRAMEWORK_FIRMWARE:-}" ]; then
    echo "run-nanoframework.sh: no nanoFramework firmware for $1" >&2
    exit 2
fi
cp -r /src /tmp/solution
ln -s /opt/nanoframework/packages /tmp/solution/packages
cd /tmp/solution/LoopAndGpioBenchmark
# The board's built-in LED, the pin Juno drives on it.
sed -i "s/private const int LedPin = [0-9]*;/private const int LedPin = $LED_GPIO;/" Program.cs
grep -q "LedPin = $LED_GPIO;" Program.cs
dotnet msbuild LoopAndGpioBenchmark.nfproj -nologo -p:Configuration=Release \
    -p:NanoFrameworkProjectSystemPath=/opt/nanoframework/v1.0/ \
    -p:NF_MDP_MSBUILDTASK_PATH=/opt/nanoframework/mdp/lib/net6.0 >&2
packages=/opt/nanoframework/packages
python3 /benchmark/nanoframework-flash.py "/opt/nanoframework/firmware/$NANOFRAMEWORK_FIRMWARE" "$FLASH_MIB" \
    "$BOOTLOADER_OFFSET" /tmp/nanoframework-flash.bin \
    "$packages/nanoFramework.CoreLibrary.1.17.11/lib/mscorlib.pe" \
    "$packages/nanoFramework.Runtime.Events.1.11.39/lib/nanoFramework.Runtime.Events.pe" \
    "$packages/nanoFramework.System.Device.Gpio.1.1.64/lib/System.Device.Gpio.pe" \
    bin/Release/LoopAndGpioBenchmark.pe
exec /benchmark/run-qemu.sh "$1" /tmp/nanoframework-flash.bin "$limit"
