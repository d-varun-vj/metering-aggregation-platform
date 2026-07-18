$ErrorActionPreference = "Stop"

$AppHome = Split-Path -Parent $MyInvocation.MyCommand.Path
$PropertiesFile = Join-Path $AppHome "gradle\wrapper\gradle-wrapper.properties"

if (!(Test-Path $PropertiesFile)) {
  throw "Missing $PropertiesFile"
}

$Properties = @{}
Get-Content $PropertiesFile | ForEach-Object {
  if ($_ -match '^\s*#') { return }
  if ($_ -match '^\s*$') { return }
  $parts = $_ -split '=', 2
  if ($parts.Length -eq 2) {
    $Properties[$parts[0]] = $parts[1]
  }
}

$DistributionUrl = $Properties['distributionUrl'].Replace('\:', ':')
$DistributionSha = $Properties['distributionSha256Sum']
$DistFile = Split-Path $DistributionUrl -Leaf
$DistName = $DistFile -replace '-bin\.zip$', ''

$GradleUserHome = $env:GRADLE_USER_HOME
if ([string]::IsNullOrWhiteSpace($GradleUserHome)) {
  $GradleUserHome = Join-Path $env:USERPROFILE ".gradle"
}

$DistRoot = Join-Path $GradleUserHome "wrapper\dists\$DistName"
$ZipFile = Join-Path $DistRoot $DistFile
$ExtractedDir = Join-Path $DistRoot $DistName
$GradleBat = Join-Path $ExtractedDir "bin\gradle.bat"

if (!(Test-Path $GradleBat)) {
  New-Item -ItemType Directory -Force -Path $DistRoot | Out-Null
  if (!(Test-Path $ZipFile)) {
    Write-Host "Downloading Gradle from $DistributionUrl"
    Invoke-WebRequest -Uri $DistributionUrl -OutFile $ZipFile
  }
  if (![string]::IsNullOrWhiteSpace($DistributionSha)) {
    $Actual = (Get-FileHash $ZipFile -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($Actual -ne $DistributionSha.ToLowerInvariant()) {
      throw "Gradle distribution checksum mismatch. Expected $DistributionSha, actual $Actual"
    }
  }
  if (Test-Path $ExtractedDir) {
    Remove-Item -Recurse -Force $ExtractedDir
  }
  Expand-Archive -Path $ZipFile -DestinationPath $DistRoot -Force
}

& $GradleBat @args
exit $LASTEXITCODE
