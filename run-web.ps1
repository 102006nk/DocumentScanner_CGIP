# Document Scanner Web Studio Launcher (PowerShell)
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ScriptDir

Write-Host "===============================================================================" -ForegroundColor Cyan
Write-Host "Starting Document Scanner Web Studio (Google Chrome Interface)" -ForegroundColor Cyan
Write-Host "===============================================================================" -ForegroundColor Cyan

$MvnCmd = "mvn"
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    $ScratchMvn = Join-Path $ScriptDir "..\maven\bin\mvn.cmd"
    if (Test-Path $ScratchMvn) {
        $MvnCmd = $ScratchMvn
    }
}

& $MvnCmd exec:java -pl web
