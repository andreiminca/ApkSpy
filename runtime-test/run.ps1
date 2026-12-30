param([string]$Serial="emulator-5576")
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$sdk="$env:LOCALAPPDATA\Android\Sdk"
$tools="$sdk\build-tools\36.0.0"
$platform="$sdk\platforms\android-37.0\android.jar"
$env:Path="C:\Program Files\Android\Android Studio\jbr\bin;$sdk\platform-tools;$env:Path"
$env:ANDROID_SERIAL=$Serial
New-Item -ItemType Directory -Force audit/runtime | Out-Null
$out='audit/runtime'
& "$tools\aapt2.exe" link -I $platform --manifest runtime-test/AndroidManifest.xml -o "$out/probe-raw.apk"
javac --release 8 -cp $platform -d $out runtime-test/Probe.java
java -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $platform --output $out "$out/dev/apkjadx/probe/Probe.class"
jar uf "$out/probe-raw.apk" -C $out classes.dex
& "$tools\zipalign.exe" -f 4 "$out/probe-raw.apk" "$out/probe.apk"
java -jar "$tools/lib/apksigner.jar" sign --ks "$env:USERPROFILE\.apkstudio\debug.jks" --ks-pass pass:android "$out/probe.apk"
adb install -r --no-incremental "$out/probe.apk"
$result=adb shell am instrument -w dev.apkjadx.probe/.Probe
$result | Tee-Object "$out/probe.log"
if ($result -notcontains 'INSTRUMENTATION_CODE: -1' -or ($result -match 'case\d=PASS').Count -ne 3) { throw 'Probe failed' }
