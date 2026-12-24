#!/bin/sh
# Usage: fetch-nuget.sh <id> <version> <sha256>
# Restores one NuGet package into /opt/nanoframework/packages/<id>.<version>, the packages.config layout the .nfproj
# HintPaths expect, after checking its SHA-256.
set -eu
id="$1"
version="$2"
sha256="$3"
lower="$(printf '%s' "$id" | tr '[:upper:]' '[:lower:]')"
curl -fsSL -o /tmp/package.nupkg "https://api.nuget.org/v3-flatcontainer/${lower}/${version}/${lower}.${version}.nupkg"
echo "${sha256}  /tmp/package.nupkg" | sha256sum -c -
unzip -q /tmp/package.nupkg -d "/opt/nanoframework/packages/${id}.${version}"
rm /tmp/package.nupkg
