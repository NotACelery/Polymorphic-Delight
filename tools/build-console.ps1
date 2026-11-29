function Write-PdLine {
    param([AllowEmptyString()][string]$Line)

    if ($Line -match '^\s*(BUILD SUCCESSFUL|\[OK\]|JAR final:|Compilacion (completada|terminada))') {
        Write-Host $Line -ForegroundColor Green
    } elseif ($Line -match '^\s*(FAILURE:|BUILD FAILED|ERROR:|.*\.java:\d+: error:|\[FALLO\])') {
        Write-Host $Line -ForegroundColor Red
    } elseif ($Line -match '^\s*(Note:|Warning:|WARNING:|ADVERTENCIA:|Deprecated |.*\.java:\d+: warning:)') {
        Write-Host $Line -ForegroundColor Yellow
    } elseif ($Line -match '^\s*(> Task|> Configure project|---|===)') {
        Write-Host $Line -ForegroundColor Cyan
    } else {
        Write-Host $Line
    }
}

# Run through cmd with stderr merged at the native process, before PowerShell sees it.
# Environment-variable expansion (without CALL or delayed expansion) protects spaces,
# percent signs and backslashes in paths from a second command-line parsing pass.
function Invoke-PdNative {
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [string[]]$Arguments = @(),
        [string]$LogPath,
        [switch]$Append,
        [switch]$QuietStack
    )

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $env:ComSpec
    $psi.WorkingDirectory = (Get-Location).ProviderPath
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.EnvironmentVariables['PD_NATIVE_EXE'] = $FilePath
    $tokens = @('"%PD_NATIVE_EXE%"')
    for ($i = 0; $i -lt $Arguments.Count; $i++) {
        $arg = $Arguments[$i]
        if ($arg -match '["\r\n]') { throw 'Argumento nativo con comillas o salto de linea no soportado.' }
        $key = "PD_NATIVE_ARG_$i"
        $psi.EnvironmentVariables[$key] = $arg
        $tokens += ('"%' + $key + '%"')
    }
    if ($FilePath -match '["\r\n]') { throw 'Ruta de ejecutable invalida.' }
    $psi.Arguments = '/d /s /v:off /c "' + ($tokens -join ' ') + ' 2>&1"'

    $writer = $null
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi
    try {
        if ($LogPath) {
            $writer = [System.IO.StreamWriter]::new($LogPath, [bool]$Append, [System.Text.UTF8Encoding]::new($false))
            $writer.AutoFlush = $true
        }
        if (-not $process.Start()) { throw "No se pudo iniciar $FilePath" }
        while ($null -ne ($line = $process.StandardOutput.ReadLine())) {
            if ($writer) { $writer.WriteLine($line) }
            if ($QuietStack -and $line -match '^\s+at\s+[\w.$]+\(') { continue }
            Write-PdLine $line
        }
        $process.WaitForExit()
        return [int]$process.ExitCode
    } finally {
        if ($writer) { $writer.Dispose() }
        $process.Dispose()
    }
}

function Invoke-PdGradle {
    param(
        [Parameter(Mandatory = $true)][string]$Executable,
        [switch]$Version,
        [string]$LogPath,
        [switch]$Append
    )

    if ($Version) {
        return (Invoke-PdNative -FilePath $Executable -Arguments @('--version'))
    }
    # Explicit JVM home wins over stale Gradle user properties. Forward slashes avoid
    # a Windows closing quote being escaped by a trailing backslash.
    $javaHome = $env:JAVA_HOME.Replace('\', '/').TrimEnd('/')
    if (-not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\java.exe') -PathType Leaf)) {
        throw "JAVA_HOME no contiene java.exe: $env:JAVA_HOME"
    }
    $arguments = @('--no-daemon', '--console=plain', '--stacktrace', "-Dorg.gradle.java.home=$javaHome")
    if ($env:PD_MAX_WORKERS -match '^[1-9][0-9]*$') {
        $arguments += "--max-workers=$env:PD_MAX_WORKERS"
    }
    $arguments += @('clean', 'build')
    return (Invoke-PdNative -FilePath $Executable -Arguments $arguments -LogPath $LogPath -Append:$Append -QuietStack)
}
