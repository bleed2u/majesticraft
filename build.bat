@echo off
cd /d "%~dp0"
call gradlew.bat build --stacktrace
if errorlevel 1 (
  echo.
  echo BUILD FAILED. Copy the error text above and send it to the assistant.
) else (
  echo.
  echo DONE. The mod is in build\libs\majesticraft-1.0.0.jar
)
pause
