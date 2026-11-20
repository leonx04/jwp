# Build the Rust core for Android and generate Kotlin bindings (UniFFI).
# (ASCII only: Windows PowerShell 5.1 misreads UTF-8 files without BOM.)
#
#   .\scripts\build-rust.ps1                    # arm64 (real device) + x86_64 (emulator), release
#   .\scripts\build-rust.ps1 -Abis arm64-v8a    # real device only, faster
#
# Output:
#   android/app/src/main/jniLibs/<abi>/libjwp_core.so
#   android/app/src/main/java/uniffi/jwp_core/jwp_core.kt   (generated, do not edit by hand)

param(
    [string[]]$Abis = @('arm64-v8a', 'x86_64')
)

# cargo prints progress on stderr; PowerShell 5.1 would treat that as an error, so rely on exit codes.
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$rustDir = Join-Path $root 'rust'
$manifest = Join-Path $rustDir 'Cargo.toml'
$jniLibs = Join-Path $root 'android\app\src\main\jniLibs'
$kotlinOut = Join-Path $root 'android\app\src\main\java'

if (-not $env:ANDROID_HOME) { throw 'ANDROID_HOME is not set.' }
if (-not $env:ANDROID_NDK_HOME) {
    $ndk = Get-ChildItem (Join-Path $env:ANDROID_HOME 'ndk') -Directory | Sort-Object Name | Select-Object -Last 1
    if (-not $ndk) { throw 'No NDK found under ANDROID_HOME\ndk.' }
    $env:ANDROID_NDK_HOME = $ndk.FullName
}
Write-Host "NDK: $env:ANDROID_NDK_HOME"

$targetArgs = @()
foreach ($abi in $Abis) { $targetArgs += @('-t', $abi) }

Write-Host '== Building Rust library'
Push-Location $rustDir   # cargo-ndk only works from inside the crate directory
try {
    cargo ndk @targetArgs -o $jniLibs build --release
    if ($LASTEXITCODE -ne 0) { throw 'cargo ndk failed.' }
}
finally {
    Pop-Location
}

# The release library is stripped, so it no longer carries the UniFFI metadata. Generate the Kotlin
# bindings from an unstripped debug build of the first ABI instead (the .so itself is not shipped).
$tripleByAbi = @{
    'arm64-v8a'   = 'aarch64-linux-android'
    'x86_64'      = 'x86_64-linux-android'
    'armeabi-v7a' = 'armv7-linux-androideabi'
}
Write-Host '== Building unstripped library for metadata'
Push-Location $rustDir
try {
    cargo ndk -t $Abis[0] -o (Join-Path $env:TEMP 'jwp-metadata-libs') build
    if ($LASTEXITCODE -ne 0) { throw 'cargo ndk (metadata build) failed.' }
}
finally {
    Pop-Location
}
$library = Join-Path $rustDir ("target\" + $tripleByAbi[$Abis[0]] + "\debug\libjwp_core.so")
if (-not (Test-Path $library)) { throw "Library not found: $library" }

Write-Host '== Generating Kotlin bindings'
# Debug build of the generator on purpose: it is a one-shot tool and the release profile (LTO) compiles very slowly.
Push-Location $rustDir   # uniffi-bindgen runs `cargo metadata`, which needs the crate directory
try {
    cargo run --features cli --bin uniffi-bindgen -- generate --library $library --language kotlin --out-dir $kotlinOut --no-format
    if ($LASTEXITCODE -ne 0) { throw 'uniffi-bindgen failed.' }
}
finally {
    Pop-Location
}

Write-Host '== Done'
