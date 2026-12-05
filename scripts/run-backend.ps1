param(
    [string]$Profile = "dev"
)

$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $RootDir "backend")
try {
    & .\mvnw.cmd -pl hazri-server spring-boot:run "-Dspring-boot.run.profiles=$Profile"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
