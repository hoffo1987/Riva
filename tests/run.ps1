#requires -Version 5.1
<#
.SYNOPSIS
    Runs every test in this folder: *.java, *.cjs and test_*.py. No Gradle, phone, account or network.
.DESCRIPTION
    New files are picked up by name. A Java test is a class in io.github.hoffo1987.riva with a main method.
    Needs JDK 17 or 21, Node.js, Python 3.12 and the Android SDK platform. Works on Windows, Linux and macOS.
.PARAMETER JsonJar
    org.json 20250517 from Maven Central. The Android SDK only has an empty copy, so without it the
    tests that read JSON are skipped.
.PARAMETER Full
    A skipped test is an error. The automatic checks on GitHub use it.
#>
param([string] $JsonJar = '', [switch] $Full)

$ErrorActionPreference = 'Stop'
if ($JsonJar) {
    $JsonJar = (Resolve-Path -LiteralPath $JsonJar).Path
    if ((Get-FileHash -LiteralPath $JsonJar).Hash -ne '3EA61B2A06E31EDF1C91134FE9106B0EBB16628BE169F3DB75BC7A2B06B45796') {
        throw 'The tests need org.json version 20250517 from Maven Central.'
    }
}

# Leaves the lines in $script:said and returns the exit code. Under 'Stop', Windows PowerShell
# would turn the first line on stderr into an exception.
function Invoke-Tool {
    param([string] $Program, [string[]] $Arguments)
    $ErrorActionPreference = 'Continue'
    $script:said = @(& $Program @Arguments 2>&1 | ForEach-Object {
        if ($_ -is [Management.Automation.ErrorRecord]) { "$($_.TargetObject)" } else { "$_" }
    })
    $LASTEXITCODE
}

function Find-Tool {
    param([string[]] $Names, [string] $Hint)
    foreach ($name in $Names) {
        if ($name) {
            $tool = Get-Command $name -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($tool) { return $tool.Source }
        }
    }
    throw $Hint
}

$script:passed = 0
$script:failed = @()
$script:skipped = @()
function Invoke-Test {
    param([string] $Name, [string] $Program, [string[]] $Arguments, [string] $SkipWhen, [string] $Reason)
    $code = Invoke-Tool $Program $Arguments
    if ($code -and $SkipWhen -and ($script:said -match $SkipWhen)) {
        $script:skipped += $Name
        Write-Output "$Name skipped. $Reason"
        return
    }
    $script:said | ForEach-Object { Write-Output $_ }
    if ($code) {
        $script:failed += $Name
        Write-Output "$Name failed."
    } else { $script:passed++ }
}

# Only for tests that reach screens or background work: the app's libraries from the Gradle cache
# and the R class, made by aapt2 as in a build.
function Get-Library {
    param([string] $Sdk, [string] $Platform, [string] $Out, [hashtable] $Config)
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $gradle = $env:GRADLE_USER_HOME
    if (!$gradle) { $gradle = Join-Path $HOME '.gradle' }
    $cache = Join-Path $gradle 'caches/modules-2/files-2.1'
    if (!(Test-Path -LiteralPath $cache)) { throw 'These tests need the libraries of the app. Build it once with Gradle.' }
    New-Item -ItemType Directory -Force "$Out/lib", "$Out/gen" | Out-Null
    Get-ChildItem -LiteralPath $cache -Directory |
        Where-Object { $_.Name -match '^(androidx\.(?!databinding).+|com\.google\.guava|com\.chaquo\.python\.runtime)$' } |
        Get-ChildItem -Directory | ForEach-Object {
            $file = Get-ChildItem -LiteralPath $_.FullName -Directory | Sort-Object Name -Descending |
                Get-ChildItem -Recurse -File | Where-Object { $_.Name -match '\.(aar|jar)$' -and $_.Name -notmatch 'sources' } |
                Select-Object -First 1
            if ($file -and $file.Extension -eq '.jar') { $file.FullName }
            elseif ($file) {
                $jar = "$Out/lib/$($file.BaseName).jar"
                if (!(Test-Path -LiteralPath $jar)) {
                    $zip = [IO.Compression.ZipFile]::OpenRead($file.FullName)
                    try { [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'), $jar) }
                    finally { $zip.Dispose() }
                }
                $jar
            }
        }
    $aapt = Get-ChildItem -Path "$Sdk/build-tools/*/aapt2*" -File | Sort-Object FullName -Descending | Select-Object -First 1
    if (!$aapt) { throw 'These tests need the Android SDK Build Tools.' }
    $manifest = Get-Content -Raw -LiteralPath 'app/src/main/AndroidManifest.xml'
    [IO.File]::WriteAllText("$Out/manifest.xml", $manifest.Replace('<manifest ', '<manifest package="io.github.hoffo1987.riva" '))
    if (Invoke-Tool $aapt.FullName @('compile', '--dir', 'app/src/main/res', '-o', "$Out/res.zip")) { throw ($script:said -join "`n") }
    if (Invoke-Tool $aapt.FullName @('link', '-I', $Platform, '--manifest', "$Out/manifest.xml", '--java', "$Out/gen",
            '--min-sdk-version', $Config.rivaMinSdk, '--target-sdk-version', $Config.rivaTargetSdk, '--auto-add-overlay', '-o', "$Out/res.apk", "$Out/res.zip")) { throw ($script:said -join "`n") }
}

$root = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
$savedPath = $env:PYTHONPATH
try {
    $config = ConvertFrom-StringData -StringData (Get-Content -Raw -LiteralPath 'gradle.properties')
    $sdk = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA/Android/Sdk", "$HOME/AppData/Local/Android/Sdk",
        "$HOME/Android/Sdk", "$HOME/Library/Android/sdk") |
        Where-Object { $_ -and (Test-Path -LiteralPath "$_/platforms/android-$($config.rivaCompileSdk)/android.jar") } | Select-Object -First 1
    if (!$sdk) { throw "Set ANDROID_HOME to an SDK with platform $($config.rivaCompileSdk)." }
    $platform = "$sdk/platforms/android-$($config.rivaCompileSdk)/android.jar"
    $jdk = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin' }
    $hint = 'Set JAVA_HOME to JDK 17 or 21.'
    $javac = Find-Tool @($(if ($jdk) { Join-Path $jdk 'javac' }), 'javac') $hint
    $java = Find-Tool @($(if ($jdk) { Join-Path $jdk 'java' }), 'java') $hint
    $python = Find-Tool @($env:RIVA_PYTHON, 'python', 'python3') 'Set RIVA_PYTHON to Python 3.12.'
    $node = Find-Tool @('node') 'Install Node.js.'

    $join = [IO.Path]::PathSeparator
    $classes = Join-Path $root 'build/tests'
    New-Item -ItemType Directory -Force $classes | Out-Null
    $sources = @(Get-ChildItem -Path 'tests/*.java' | Sort-Object Name)
    $options = @('-encoding', 'UTF-8', '--release', '11', '-proc:none', '-implicit:class', '-Xlint:-options', '-d', $classes)
    $names = @($sources | ForEach-Object { "tests/$($_.Name)" })
    $jars = @($platform)
    if (Invoke-Tool $javac ($options + @('-sourcepath', 'app/src/main/java', '-classpath', $platform) + $names)) {
        $work = Join-Path $root 'build/tests-app'
        $jars += @(Get-Library $sdk $platform $work $config)
        if (Invoke-Tool $javac ($options + @('-sourcepath', "app/src/main/java$join$work/gen", '-classpath', ($jars -join $join)) + $names)) {
            $script:said | ForEach-Object { Write-Output $_ }
            throw 'The tests do not compile.'
        }
    }

    $run = @($classes) + $jars
    if ($JsonJar) { $run = @($JsonJar) + $run }
    foreach ($source in $sources) {
        if ((Get-Content -Raw -LiteralPath $source.FullName) -match 'static\s+void\s+main\s*\(') {
            $skip = if (!$JsonJar) { 'java\.lang\.RuntimeException: Stub!' }
            Invoke-Test $source.BaseName $java @('-cp', ($run -join $join), "io.github.hoffo1987.riva.$($source.BaseName)") $skip 'It needs -JsonJar with org.json 20250517.'
        }
    }

    foreach ($source in @(Get-ChildItem -Path 'tests/*.cjs' | Sort-Object Name)) {
        Invoke-Test $source.Name $node @("tests/$($source.Name)")
    }

    # After a build, the yt-dlp that goes into the app is already here and is the one to test.
    $pinned = Join-Path $root 'app/build/python/pip/debug/common'
    if (Test-Path -LiteralPath $pinned) { $env:PYTHONPATH = (@($pinned, $savedPath) | Where-Object { $_ }) -join $join }
    foreach ($source in @(Get-ChildItem -Path 'tests/test_*.py' | Sort-Object Name)) {
        Invoke-Test $source.Name $python @('-B', "tests/$($source.Name)") "No module named 'yt_dlp'" 'It needs yt-dlp: build the app once, or install app/src/main/requirements.txt.'
    }

    Write-Output "$($script:passed) test files passed, $($script:failed.Count) failed, $($script:skipped.Count) skipped."
    if ($script:failed) { throw "Failed: $($script:failed -join ', ')." }
    if ($Full -and $script:skipped) { throw "Skipped: $($script:skipped -join ', ')." }
} finally {
    $env:PYTHONPATH = $savedPath
    Pop-Location
}
