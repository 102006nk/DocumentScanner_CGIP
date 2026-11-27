@echo off
setlocal
cd /d "%~dp0"
echo ===============================================================================
echo Starting Document Scanner (Java 25 + JavaFX 25 + OpenCV + LWJGL OpenGL FBO)
echo ===============================================================================

REM Try standard mvn if available, otherwise check scratch maven
where mvn >nul 2>nul
if %ERRORLEVEL% EQU 0 (
    set MVN_CMD=mvn
) else (
    set MVN_CMD="%~dp0..\maven\bin\mvn.cmd"
)

%MVN_CMD% javafx:run -pl frontend
pause
