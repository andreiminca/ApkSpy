@echo off
setlocal
if "%~1"=="" exit /b 2
set "JADX_CONFIG_DIR=%LOCALAPPDATA%\ApkSpy\config"
set "JADX_CACHE_DIR=%LOCALAPPDATA%\ApkSpy\cache"
"%~dp0runtime\bin\java.exe" -cp "%~dp0lib\*" dev.apkjadx.cli.Main --mcp "%~f1"
