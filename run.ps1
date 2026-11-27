# Document Scanner Launcher (PowerShell)
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $ScriptDir

Write-Host "===============================================================================" -ForegroundColor Cyan
Write-Host "Starting Document Scanner (Java 25 + JavaFX 25 + OpenCV + LWJGL OpenGL FBO)" -ForegroundColor Cyan
Write-Host "===============================================================================" -ForegroundColor Cyan

$MvnCmd = "mvn"
if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
    $ScratchMvn = Join-Path $ScriptDir "..\maven\bin\mvn.cmd"
    if (Test-Path $ScratchMvn) {
        $MvnCmd = $ScratchMvn
    }
}

& $MvnCmd javafx:run -pl frontend
