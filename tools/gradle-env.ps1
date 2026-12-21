function Invoke-GameGradle {
    param(
        [Parameter(Mandatory = $true)][string]$ProjectRoot,
        [Parameter(Mandatory = $true)][string[]]$Tasks,
        [switch]$Offline
    )
    $buildTemp = Join-Path $ProjectRoot 'build\tmp'
    New-Item -ItemType Directory -Force $buildTemp | Out-Null
    $previous = @{
        JAVA_TOOL_OPTIONS = $env:JAVA_TOOL_OPTIONS
        GRADLE_USER_HOME = $env:GRADLE_USER_HOME
        GRADLE_RO_DEP_CACHE = $env:GRADLE_RO_DEP_CACHE
    }
    try {
        # Separate generated caches from other Android projects; reuse downloaded artifacts read-only.
        if (-not $env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME = Join-Path $ProjectRoot '.gradle-user' }
        $sharedCache = Join-Path ([Environment]::GetFolderPath('UserProfile')) '.gradle\caches'
        if (-not $env:GRADLE_RO_DEP_CACHE -and (Test-Path -LiteralPath (Join-Path $sharedCache 'modules-2'))) {
            $env:GRADLE_RO_DEP_CACHE = $sharedCache
        }
        $javaOptions = '-Djdk.net.unixdomain.tmpdir="' + $buildTemp.Replace('\', '/') + '"'
        $repository = [uri]'https://repo.maven.apache.org'
        $proxy = [System.Net.WebRequest]::DefaultWebProxy.GetProxy($repository)
        if ($proxy -and $proxy.Authority -ne $repository.Authority -and -not $proxy.UserInfo) {
            $javaOptions += " -Dhttps.proxyHost=$($proxy.Host) -Dhttps.proxyPort=$($proxy.Port)"
            $javaOptions += " -Dhttp.proxyHost=$($proxy.Host) -Dhttp.proxyPort=$($proxy.Port)"
            $javaOptions += ' -Dhttp.nonProxyHosts="localhost|127.*|[::1]"'
        }
        $env:JAVA_TOOL_OPTIONS = ($previous.JAVA_TOOL_OPTIONS + ' ' + $javaOptions).Trim()
        $gradleArgs = @('-p', $ProjectRoot) + $Tasks + @('--no-daemon', '--console', 'plain')
        if ($Offline) { $gradleArgs += '--offline' }
        & (Join-Path $ProjectRoot 'gradlew.bat') @gradleArgs
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed (exit $LASTEXITCODE)." }
    } finally {
        foreach ($name in $previous.Keys) {
            [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
        }
    }
}
