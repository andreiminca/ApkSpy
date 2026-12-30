@echo off
setlocal
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\javac.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
set "STUDIO_LIB=%~dp0lib"
if exist "%~dp0bin\jadx-gui.bat" goto combined
if exist "%~dp0bin\ApkStudio.bat" goto packaged
if "%~1"=="" goto desktop
if "%~2"=="" goto desktop
if not exist "%~dp0cli\build\install\ApkStudio\bin\ApkStudio.bat" call "%~dp0gradlew.bat" -p "%~dp0." :cli:installDist
"%~dp0cli\build\install\ApkStudio\bin\ApkStudio.bat" %*
:packaged
"%~dp0bin\ApkStudio.bat" %*
:desktop
set "STUDIO_LIB=%~dp0upstream\jadx\jadx-gui\build\install\jadx-gui\lib"
if not exist "%STUDIO_LIB%\jadx-gui-dev.jar" call "%~dp0gradlew.bat" -p "%~dp0upstream\jadx" :jadx-gui:installDist
:combined
set "STUDIO_JAVA=javaw.exe"
if exist "%JAVA_HOME%\bin\javaw.exe" set "STUDIO_JAVA=%JAVA_HOME%\bin\javaw.exe"
start "" "%STUDIO_JAVA%" -Xms128M -XX:MaxRAMPercentage=70.0 --add-opens=java.base/java.lang=ALL-UNNAMED --enable-native-access=ALL-UNNAMED -Dsun.java2d.d3d=false -Dsun.java2d.noddraw=true -cp "%STUDIO_LIB%\*" jadx.gui.JadxGUI %*
