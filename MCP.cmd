@echo off
setlocal
set "APP_LIB=%~dp0lib"
if not exist "%APP_LIB%\jadx-gui-dev.jar" set "APP_LIB=%~dp0upstream\jadx\jadx-gui\build\install\jadx-gui\lib"
if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\javac.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if "%~1"=="" exit /b 2
"%JAVA_HOME%\bin\java.exe" -cp "%APP_LIB%\*" dev.apkjadx.cli.Main --mcp "%~f1"
