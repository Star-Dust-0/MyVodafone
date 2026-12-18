#!/usr/bin/env bash
set -euo pipefail

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}
manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
if [[ ! -x "$manager" ]]; then
  # Some hosted runner images do not expose Android's command-line tools.
  sdk="$RUNNER_TEMP/android-sdk"
  staging=$(mktemp -d)
  trap 'rm -rf "$staging"' EXIT
  archive="$staging/commandline-tools.zip"
  curl --fail --silent --show-error --location --retry 3 \
    'https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip' -o "$archive"
  printf '5fdcc763663eefb86a5b8879697aa6088b041e70  %s\n' "$archive" | sha1sum -c -
  unzip -q "$archive" -d "$staging"
  mkdir -p "$sdk/cmdline-tools"
  mv "$staging/cmdline-tools" "$sdk/cmdline-tools/latest"
  manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
fi
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
# sdkmanager exits after consuming the required answers; SIGPIPE from yes is expected.
(set +o pipefail; yes | "$manager" --sdk_root="$sdk" --licenses) > "$RUNNER_TEMP/android-licenses.log"
"$manager" --sdk_root="$sdk" 'platforms;android-36' 'build-tools;36.0.0' 'platform-tools'
printf 'ANDROID_HOME=%s\nANDROID_SDK_ROOT=%s\n' "$sdk" "$sdk" >> "$GITHUB_ENV"
printf '%s\n%s\n' "$(dirname "$manager")" "$sdk/platform-tools" >> "$GITHUB_PATH"
