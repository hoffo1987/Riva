#requires -Version 5.1
<#
.SYNOPSIS
    Builds Riva with Gradle and Chaquopy, checks the APK files and puts them in build\.
.DESCRIPTION
    Needs JDK 17 or 21, Android SDK 36, Build Tools 36.0.0 and Python 3.12.
    With RIVA_KEYSTORE, RIVA_STORE_PASS and RIVA_KEY_ALIAS it makes the signed release: one APK for
    each processor, a universal one and SHA256SUMS. RIVA_KEY_PASS is for a key with its own password.
    Without them it makes a debug build for local tests, build\Riva.apk.
#>
[CmdletBinding()]
param(
    [string] $AndroidSdk = $env:ANDROID_HOME,
    [string] $Jdk = $env:JAVA_HOME,
    [string] $BuildTools = '36.0.0',
    [string] $Python = $env:RIVA_PYTHON
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Invoke-RivaTool {
    param([string] $Program, [string[]] $Arguments)
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$([IO.Path]::GetFileName($Program)) failed with code $LASTEXITCODE."
    }
}

# The processors an APK has native code for, in lib and in the Python assets.
function Get-RivaAbi {
    param([string] $Apk)
    $zip = [IO.Compression.ZipFile]::OpenRead($Apk)
    try {
        $zip.Entries | ForEach-Object {
            if ($_.FullName -match '^(?:lib|assets/chaquopy/bootstrap-native)/([^/]+)/') { $Matches[1] }
            if ($_.FullName -match '^assets/chaquopy/(?:stdlib|requirements)-(?!common)(.+)\.imy$') { $Matches[1] }
        } | Sort-Object -Unique
    } finally { $zip.Dispose() }
}

# The certificate of every release so far: Android refuses an update signed with another one.
$releaseSigner = 'f4adcd07f6ff4462336bc7396aa36a0450daeba85ea4e7a9cb86247e7b7696a0'
# Same names and order as app/build.gradle, which adds the position to the version code.
$abis = [ordered]@{ 'universal' = @('arm64-v8a', 'x86_64'); 'arm64-v8a' = @('arm64-v8a'); 'x86_64' = @('x86_64') }

$config = ConvertFrom-StringData -StringData (Get-Content -Raw -LiteralPath "$PSScriptRoot\gradle.properties")
if (!$AndroidSdk) { $AndroidSdk = $env:ANDROID_SDK_ROOT }
if (!$AndroidSdk -and $env:LOCALAPPDATA) { $AndroidSdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
if (!$AndroidSdk -or !(Test-Path -LiteralPath $AndroidSdk -PathType Container)) {
    $AndroidSdk = Join-Path $HOME 'AppData\Local\Android\Sdk'
}
if (!$Jdk) {
    $compiler = Get-Command javac.exe -CommandType Application -ErrorAction SilentlyContinue
    if ($compiler) { $Jdk = Split-Path -Parent (Split-Path -Parent $compiler.Source) }
    else { $Jdk = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr' }
}
if (!$Python) { $Python = 'python' }
$interpreter = Get-Command $Python -CommandType Application -ErrorAction SilentlyContinue
if (!$interpreter) { throw 'Set RIVA_PYTHON to the path of python.exe 3.12.' }
$Python = $interpreter.Source
$wrapper = Join-Path $PSScriptRoot 'gradlew.bat'
$tools = Join-Path $AndroidSdk "build-tools\$BuildTools"
$platform = Join-Path $AndroidSdk "platforms\android-$($config.rivaCompileSdk)\android.jar"
$java = Join-Path $Jdk 'bin\java.exe'
foreach ($required in @($wrapper, "$PSScriptRoot\gradle\wrapper\gradle-wrapper.jar", $java,
        "$Jdk\bin\javac.exe", "$tools\lib\apksigner.jar", "$tools\zipalign.exe", $platform)) {
    if (!(Test-Path -LiteralPath $required -PathType Leaf)) {
        throw "Missing file ($required). Check the wrapper, JAVA_HOME, ANDROID_HOME and Build Tools."
    }
}

# app/build.gradle reads the credentials directly from the process environment.
if ($env:RIVA_KEYSTORE) {
    if (!$env:RIVA_STORE_PASS -or !$env:RIVA_KEY_ALIAS) {
        throw 'Set RIVA_STORE_PASS and RIVA_KEY_ALIAS to use RIVA_KEYSTORE.'
    }
    $key = $env:RIVA_KEYSTORE
    if (![IO.Path]::IsPathRooted($key)) { $key = Join-Path $PSScriptRoot $key }
    if (!(Test-Path -LiteralPath $key -PathType Leaf)) { throw "Keystore not found ($key)." }
    $task = ':app:assembleRelease'
    $variant = 'release'
    $wanted = @('arm64-v8a', 'x86_64', 'universal')
} else {
    if ($env:RIVA_STORE_PASS -or $env:RIVA_KEY_ALIAS -or $env:RIVA_KEY_PASS) {
        throw 'The signing setup is incomplete. Set RIVA_KEYSTORE too.'
    }
    $task = ':app:assembleDebug'
    $variant = 'debug'
    $wanted = @('universal')
    Write-Warning 'A debug build cannot update the released app.'
}

$savedJava = $env:JAVA_HOME
$savedSdk = $env:ANDROID_HOME
$savedSdkRoot = $env:ANDROID_SDK_ROOT
$savedPython = $env:RIVA_PYTHON
$envJava = (Resolve-Path -LiteralPath $Jdk).Path
$envSdk = (Resolve-Path -LiteralPath $AndroidSdk).Path
Push-Location -LiteralPath $PSScriptRoot
try {
    $env:JAVA_HOME = $envJava
    $env:ANDROID_HOME = $envSdk
    if ($savedSdkRoot) { $env:ANDROID_SDK_ROOT = $envSdk }
    $env:RIVA_PYTHON = $Python
    $version = & $Python -c 'import sys; print(sys.version_info.major, sys.version_info.minor)'
    if ($LASTEXITCODE -ne 0 -or $version -ne '3 12') {
        throw 'This project needs Python 3.12 for Chaquopy. Check RIVA_PYTHON.'
    }

    # The commit goes into the APK, and whoever rebuilds it starts from there.
    if ($variant -eq 'release' -and (Get-Command git -CommandType Application -ErrorAction SilentlyContinue)) {
        if ((& git status --porcelain) -or !(Test-Path -LiteralPath '.git' -PathType Container)) {
            Write-Warning 'Make the public release in a normal clone at its tag, without local changes.'
        }
    }

    $build = Join-Path $PSScriptRoot 'build'
    [IO.Directory]::CreateDirectory($build) | Out-Null
    $output = Join-Path $PSScriptRoot "app\build\outputs\apk\$variant"
    $sums = @()
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    foreach ($abi in $wanted) {
        $code = [int]$config.rivaVersionCode * 10 + [Array]::IndexOf(@($abis.Keys), $abi)
        Write-Host "Building Riva $($config.rivaVersionName) ($code), $variant, $abi."
        Invoke-RivaTool $wrapper @($task, "-PrivaAbi=$abi")
        $metadata = Get-Content -Raw -LiteralPath "$output\output-metadata.json" | ConvertFrom-Json
        $entries = @($metadata.elements)
        if ($metadata.applicationId -ne $config.rivaApplicationId -or $metadata.variantName -ne $variant -or
                $entries.Count -ne 1 -or $entries[0].versionName -ne $config.rivaVersionName -or
                $entries[0].versionCode -ne $code -or $entries[0].outputFile -ne "app-$variant.apk") {
            throw 'The package made by Gradle does not match the requested variant or version.'
        }
        $apk = Join-Path $output "app-$variant.apk"
        $found = @(Get-RivaAbi $apk)
        if (($found -join ' ') -ne ($abis[$abi] -join ' ')) {
            throw "This APK should hold $($abis[$abi] -join ' and ') and holds $($found -join ' and ')."
        }
        $report = & "$envJava\bin\java.exe" -jar "$envSdk\build-tools\$BuildTools\lib\apksigner.jar" verify --verbose --print-certs $apk
        if ($LASTEXITCODE -ne 0) { throw 'apksigner did not accept the APK.' }
        # Google Play and phones with 16 KB pages need the native libraries on those boundaries.
        Invoke-RivaTool "$envSdk\build-tools\$BuildTools\zipalign.exe" @('-c', '-P', '16', '4', $apk)
        if ($variant -eq 'debug') { $name = 'Riva.apk' }
        else {
            $name = "Riva-$($config.rivaVersionName)-$abi.apk"
            if (!($report -match $releaseSigner)) {
                Write-Warning 'This key did not sign the earlier releases: the APK cannot update them.'
            }
        }
        Copy-Item -LiteralPath $apk -Destination "$build\$name" -Force
        $sums += "$((Get-FileHash -LiteralPath "$build\$name").Hash.ToLowerInvariant())  $name"
        Write-Host "Checked build\$name"
    }
    if ($variant -eq 'release') {
        [IO.File]::WriteAllText("$build\SHA256SUMS", ($sums -join "`n") + "`n")
        Write-Host "Checksums in build\SHA256SUMS"
    }
} finally {
    $env:JAVA_HOME = $savedJava
    $env:ANDROID_HOME = $savedSdk
    $env:ANDROID_SDK_ROOT = $savedSdkRoot
    $env:RIVA_PYTHON = $savedPython
    Pop-Location
}
