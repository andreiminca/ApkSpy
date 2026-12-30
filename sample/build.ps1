$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$tools = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
$platform = "$env:LOCALAPPDATA\Android\Sdk\platforms\android-37.0\android.jar"
Push-Location $PSScriptRoot
try {
New-Item -ItemType Directory -Force build | Out-Null
& "$tools\aapt2.exe" compile --dir res -o build/resources.zip
& "$tools\aapt2.exe" link -I $platform --manifest AndroidManifest.xml -o build/sample.apk build/resources.zip
javac --release 8 -g -cp $platform -d build MainActivity.java Helper.java Edges.java
jar cf build/fixture.jar -C build dev
java -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $platform --output build build/fixture.jar
New-Item -ItemType Directory -Force build/secondary | Out-Null
$gson = Resolve-Path ../cli/build/install/ApkStudio/lib/gson-2.14.0.jar
java -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $platform --output build/secondary $gson
Copy-Item build/secondary/classes.dex build/classes2.dex -Force
jar uf build/sample.apk -C build classes.dex -C build classes2.dex
} finally { Pop-Location }
