@echo off
setlocal
cd /d "%~dp0.."
set "MVN=mvn.cmd"
where mvn.cmd >nul 2>&1
if errorlevel 1 (
  set "MVN="
  for /d %%I in ("%LOCALAPPDATA%\Programs\IntelliJ IDEA*") do if exist "%%~fI\plugins\maven-plugin\lib\maven3\bin\mvn.cmd" set "MVN=%%~fI\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
)
if not defined MVN (
  echo Maven introuvable. Ajoutez Maven au PATH.
  exit /b 1
)
call "%MVN%" -pl auth-service,api-gateway,client-service,vehicle-service,reservation-service,rental-service,payment-service -am package
if errorlevel 1 exit /b 1
if not exist frontend\node_modules\.bin\vite.cmd (
  call npm.cmd --prefix frontend ci
  if errorlevel 1 exit /b 1
)
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\backend.ps1
if errorlevel 1 exit /b 1
set "API_PROXY=http://127.0.0.1:8082"
call npm.cmd --prefix frontend run dev
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\backend.ps1 -Stop
