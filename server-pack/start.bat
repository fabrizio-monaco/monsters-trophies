@echo off
rem Starts a Minecraft server with Monsters' Trophies. Needs Java 25: https://adoptium.net
setlocal
cd /d "%~dp0"
set "URL=https://fill-data.papermc.io/v1/objects/4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80/paper-26.3-278.jar"
set "SHA=4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80"
set "JAVA=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
set "V=0"
"%JAVA%" -version 2>java-version.tmp
for /f "tokens=3" %%v in ('findstr /i "version" java-version.tmp') do for /f "delims=.-+ tokens=1" %%m in ("%%~v") do set "V=%%m"
del java-version.tmp
if %V% LSS 25 (
  echo Java 25 or newer is needed. Get it from https://adoptium.net
  pause
  exit /b 1
)
if exist paper.jar goto eula
echo Downloading the Paper server ...
curl.exe -fL -o paper.part "%URL%"
if errorlevel 1 goto failed
certutil -hashfile paper.part SHA256 | findstr /i "%SHA%" >nul
if errorlevel 1 goto failed
ren paper.part paper.jar
:eula
findstr /b "eula=true" eula.txt >nul 2>&1
if not errorlevel 1 goto run
echo Running a Minecraft server requires accepting Mojang's EULA: https://aka.ms/MinecraftEULA
set "ANSWER="
set /p "ANSWER=Do you accept it? Type yes: "
if /i not "%ANSWER%"=="yes" exit /b 1
>eula.txt echo eula=true
:run
"%JAVA%" -Xms1G -Xmx3G -jar paper.jar --nogui
pause
exit /b
:failed
echo The download failed or is damaged, please try again.
if exist paper.part del paper.part
pause
exit /b 1
