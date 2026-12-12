@echo off
setlocal EnableDelayedExpansion
cd /d "%~dp0"
title MCCTier Tagger - one click build

set "TOOLS=%~dp0.tools"
set "GRADLE_VER=9.5.1"
set "JDK_URL=https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse"
set "GRADLE_URL=https://services.gradle.org/distributions/gradle-%GRADLE_VER%-bin.zip"
set "PS=powershell -NoProfile -ExecutionPolicy Bypass -Command"
set "DL=[Net.ServicePointManager]::SecurityProtocol='Tls12'; $ProgressPreference='SilentlyContinue';"

echo.
echo ===== MCCTier Tagger - building for Minecraft 26.2 =====
echo.

if not exist "%TOOLS%" mkdir "%TOOLS%"

rem ---------- 1. Java 25 (must be a full JDK with javac) ----------
set "JMAJOR=0"
set "JHOME="
rem Prefer the portable JDK from a previous run
if exist "%TOOLS%\jdk\bin\javac.exe" set "JHOME=%TOOLS%\jdk"
rem Otherwise try the java found on PATH, and use ITS home (not a stale JAVA_HOME)
if not defined JHOME (
    for /f "delims=" %%p in ('where javac 2^>nul') do if not defined JHOME set "JHOME=%%~dpp.."
)
if defined JHOME if exist "!JHOME!\bin\javac.exe" (
    for /f "tokens=2" %%v in ('"!JHOME!\bin\javac.exe" -version 2^>^&1') do set "JV=%%v"
    for /f "delims=. tokens=1" %%m in ("!JV!") do set "JMAJOR=%%m"
)
if !JMAJOR! LSS 25 (
    echo [1/3] JDK 25 not found ^(found: !JMAJOR!^) - downloading a portable JDK 25 ^(one time, about 200 MB^)...
    if exist "%TOOLS%\jdk-tmp" rmdir /s /q "%TOOLS%\jdk-tmp"
    %PS% "%DL% Invoke-WebRequest -UseBasicParsing -Uri '%JDK_URL%' -OutFile '%TOOLS%\jdk.zip'"
    if not exist "%TOOLS%\jdk.zip" goto :fail_download
    %PS% "Expand-Archive -Force -Path '%TOOLS%\jdk.zip' -DestinationPath '%TOOLS%\jdk-tmp'"
    if exist "%TOOLS%\jdk" rmdir /s /q "%TOOLS%\jdk"
    for /d %%d in ("%TOOLS%\jdk-tmp\*") do move "%%d" "%TOOLS%\jdk" >nul
    rmdir /s /q "%TOOLS%\jdk-tmp" 2>nul
    del "%TOOLS%\jdk.zip" 2>nul
    set "JHOME=%TOOLS%\jdk"
) else (
    echo [1/3] JDK !JMAJOR! found.
)
if not exist "!JHOME!\bin\javac.exe" goto :fail_java
rem Force Gradle and everything else to use this JDK
set "JAVA_HOME=!JHOME!"
set "PATH=!JHOME!\bin;%PATH%"

rem ---------- 2. Gradle ----------
set "GRADLE=%TOOLS%\gradle-%GRADLE_VER%\bin\gradle.bat"
if not exist "%GRADLE%" (
    echo [2/3] Downloading Gradle %GRADLE_VER% ^(one time^)...
    %PS% "%DL% Invoke-WebRequest -UseBasicParsing -Uri '%GRADLE_URL%' -OutFile '%TOOLS%\gradle.zip'"
    if not exist "%TOOLS%\gradle.zip" goto :fail_download
    %PS% "Expand-Archive -Force -Path '%TOOLS%\gradle.zip' -DestinationPath '%TOOLS%'"
    del "%TOOLS%\gradle.zip" 2>nul
) else (
    echo [2/3] Gradle %GRADLE_VER% ready.
)
if not exist "%GRADLE%" goto :fail_download

rem ---------- 3. Build ----------
echo [3/3] Building ^(first build downloads Minecraft, takes a few minutes^)...
echo.
call "%GRADLE%" build --console=plain "-Dorg.gradle.java.home=!JHOME:\=/!"
if errorlevel 1 goto :fail_build

if exist dist rmdir /s /q dist
mkdir dist
set "FOUND="
for %%f in (build\libs\mcctier-tagger-*.jar) do (
    echo %%~nxf | findstr /i "sources" >nul
    if errorlevel 1 (
        copy /y "%%f" "dist\" >nul
        set "FOUND=%%~nxf"
    )
)
if not defined FOUND goto :fail_build

echo.
echo ===== DONE =====
echo Your mod: %~dp0dist\!FOUND!
echo Put it in .minecraft\mods together with Fabric API 0.156.0+26.2
echo.
explorer "%~dp0dist"
pause
exit /b 0

:fail_download
echo.
echo [ERROR] Download failed. Check your internet connection and run build.bat again.
pause
exit /b 1

:fail_java
echo.
echo [ERROR] Could not set up Java 25. Install JDK 25 from https://adoptium.net and run build.bat again.
pause
exit /b 1

:fail_build
echo.
echo [ERROR] Build failed. Scroll up for the first red error line and send it to me.
pause
exit /b 1
