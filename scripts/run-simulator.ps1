$ErrorActionPreference = "Stop"
$RootDir = Split-Path -Parent $PSScriptRoot
Push-Location (Join-Path $RootDir "backend")
try {
    & .\mvnw.cmd -q -pl hazri-core compile
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & java -cp "hazri-core\target\classes" com.xnacro.hazri.core.sim.SimulationMain
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}
