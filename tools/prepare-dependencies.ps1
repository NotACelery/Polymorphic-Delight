$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..')).Path
$libs = Join-Path $project 'libs'
New-Item -ItemType Directory -Path $libs -Force | Out-Null
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$headers = @{ 'User-Agent' = 'PolymorphicDelightBuild/1.1.0 (https://github.com/NotACelery/Polymorphic-Delight)'; 'Accept' = 'application/json' }

function Test-Jar([string]$File) {
    if (-not (Test-Path -LiteralPath $File -PathType Leaf)) { return $false }
    try {
        $zip = [System.IO.Compression.ZipFile]::OpenRead($File)
        try { return ($zip.Entries.Count -gt 0) }
        finally { $zip.Dispose() }
    } catch { return $false }
}

function Get-ExactModrinthJar([string]$ProjectId, [string]$Filename, [string]$GameVersion, [string]$Destination) {
    if (Test-Jar $Destination) {
        Write-Host "Ya existe: $Filename"
        return
    }
    $game = [uri]::EscapeDataString('["' + $GameVersion + '"]')
    $loaders = [uri]::EscapeDataString('["fabric"]')
    $url = "https://api.modrinth.com/v2/project/$ProjectId/version?loaders=$loaders&game_versions=$game"
    Write-Host "Buscando dependencia exacta: $Filename"
    $versions = @(Invoke-RestMethod -Uri $url -Headers $headers -TimeoutSec 90)
    $asset = $null
    foreach ($version in $versions) {
        foreach ($file in $version.files) {
            $matchesName = $file.filename -eq $Filename
            if (-not $matchesName -and $ProjectId -eq '3uT4J18I') {
                $matchesName = $file.filename -match '^polymorph_plus-fabric-1\.5\.0[+-]26\.1\.2\.jar$'
            }
            if ($matchesName -and $file.url -like 'https://*') {
                $asset = $file
                break
            }
        }
        if ($null -ne $asset) { break }
    }
    if ($null -eq $asset) {
        throw "No encontre '$Filename' para Fabric $GameVersion en el proyecto Modrinth $ProjectId. No descargare otra version automaticamente."
    }
    $partial = "$Destination.partial"
    try {
        if (Test-Path $partial) { Remove-Item $partial -Force }
        Invoke-WebRequest -Uri $asset.url -Headers $headers -UseBasicParsing -TimeoutSec 900 -OutFile $partial
        if (-not (Test-Jar $partial)) { throw "Archivo descargado no es un JAR valido: $Filename" }
        if ($asset.hashes.sha512) {
            $hash = (Get-FileHash -LiteralPath $partial -Algorithm SHA512).Hash
            if ($hash -ine $asset.hashes.sha512) { throw "SHA512 incorrecto: $Filename" }
        } elseif ($asset.hashes.sha1) {
            $hash = (Get-FileHash -LiteralPath $partial -Algorithm SHA1).Hash
            if ($hash -ine $asset.hashes.sha1) { throw "SHA1 incorrecto: $Filename" }
        }
        Move-Item -LiteralPath $partial -Destination $Destination -Force
    } finally {
        if (Test-Path $partial) { Remove-Item $partial -Force }
    }
}

$fdr = 'FarmersDelight-26.1-3.6.30+refabricated.jar'
$poly = 'polymorph_plus-fabric-1.5.0-26.1.2.jar'
Get-ExactModrinthJar '7vxePowz' $fdr '26.1.2' (Join-Path $libs $fdr)
Get-ExactModrinthJar '3uT4J18I' $poly '26.1.2' (Join-Path $libs $poly)
$zip = [System.IO.Compression.ZipFile]::OpenRead((Join-Path $libs $poly))
try {
    foreach ($module in @('base', 'block')) {
        $entry = @($zip.Entries | Where-Object { $_.FullName -eq "META-INF/jars/cardinal-components-$module-8.0.0.jar" } | Select-Object -First 1)
        if ($entry.Count -eq 0) { throw "Polymorph+ no contiene Cardinal Components $module, necesario para compilar Fabric 26.1.x." }
        $dst = Join-Path $libs "cardinal-components-$module-8.0.0.jar"
        if (-not (Test-Jar $dst)) {
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry[0], $dst, $true)
            if (-not (Test-Jar $dst)) { throw "No se pudo extraer $dst" }
        }
    }
} finally { $zip.Dispose() }
Write-Host 'Dependencias de Fabric 26.1.x preparadas.' -ForegroundColor Green
