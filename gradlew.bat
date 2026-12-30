@echo off
setlocal
set "GRADLE_VERSION=9.2.1"
where gradle >nul 2>nul
if %errorlevel%==0 (
  gradle %*
  exit /b %errorlevel%
)
set "ROOT=%~dp0"
set "BOOT=%ROOT%.gradle-bootstrap"
set "GRADLE_HOME=%BOOT%\gradle-%GRADLE_VERSION%"
set "GRADLE_BIN=%GRADLE_HOME%\bin\gradle.bat"
if not exist "%GRADLE_BIN%" (
  if not exist "%BOOT%" mkdir "%BOOT%"
  echo Lade Gradle %GRADLE_VERSION% herunter...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%BOOT%\gradle.zip'; Expand-Archive -LiteralPath '%BOOT%\gradle.zip' -DestinationPath '%BOOT%' -Force; Remove-Item '%BOOT%\gradle.zip'"
  if errorlevel 1 exit /b %errorlevel%
)
call "%GRADLE_BIN%" %*
exit /b %errorlevel%
