@echo off
setlocal
cd /d "%~dp0"
echo ===============================================================================
echo Starting Document Scanner Web Studio (Google Chrome Interface)
echo ===============================================================================

REM Try standard mvn if available, otherwise check scratch maven
where mvn >nul 2>nul
if %ERRORLEVEL% EQU 0 (
    set MVN_CMD=mvn
) else (
    set MVN_CMD="%~dp0..\maven\bin\mvn.cmd"
)

%MVN_CMD% exec:java -pl web
pause
