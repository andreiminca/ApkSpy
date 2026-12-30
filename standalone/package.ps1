param([string]$Destination="release/ApkSpy",[string]$ZipOut="")
$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Push-Location "$PSScriptRoot/.."
try {
    $base="upstream/jadx/jadx-gui/build/install/jadx-gui"
    $jbr="C:\Program Files\Android\Android Studio\jbr"
    $sdk="$env:LOCALAPPDATA\Android\Sdk"
    $tools="build-tools/36.0.0"
    $platform="platforms/android-37.0"
    $out=(New-Item -ItemType Directory -Force $Destination).FullName
    foreach($part in 'lib','tools'){
        Copy-Item "$base/$part" $out -Recurse -Force
    }
    foreach($part in 'LICENSE','NOTICE','Apktool-LICENSE.md','ApkSpy.md'){
        Copy-Item "$base/$part" $out -Force
    }
    Copy-Item standalone/ApkSpy.png,standalone/MCP.cmd,standalone/README.txt $out -Force
    if (Test-Path "sample/build/sample.apk") {
        New-Item -ItemType Directory -Force "$out/demo" | Out-Null
        Copy-Item "sample/build/sample.apk" "$out/demo/sample.apk" -Force
    }
    $runtime=New-Item -ItemType Directory -Force "$out/runtime"
    foreach($part in 'bin','conf','legal','lib','release'){
        Copy-Item "$jbr/$part" $runtime.FullName -Recurse -Force
    }
    foreach($file in "$platform/android.jar","$platform/source.properties","$tools/lib/apksigner.jar","$tools/lib/d8.jar","$tools/zipalign.exe","$tools/lib64/libwinpthread-1.dll","$tools/libwinpthread-1.dll","$tools/NOTICE.txt","$tools/source.properties","platform-tools/adb.exe","platform-tools/AdbWinApi.dll","platform-tools/AdbWinUsbApi.dll"){
        New-Item -ItemType Directory -Force (Split-Path "$out/tools/sdk/$file") | Out-Null
        Copy-Item "$sdk/$file" "$out/tools/sdk/$file" -Force
    }
    & "$env:WINDIR/Microsoft.NET/Framework64/v4.0.30319/csc.exe" /nologo /target:winexe /platform:x64 /optimize+ /win32icon:standalone\ApkSpy.ico "/out:$out\ApkSpy.exe" /reference:System.Windows.Forms.dll standalone\Launcher.cs
    $hashes = @()
    $hashes += Get-FileHash "$out\ApkSpy.exe" -Algorithm SHA256
    $hashes += Get-ChildItem "$out\lib\*.jar" | Sort-Object Name | Get-FileHash -Algorithm SHA256
    $hashes | ForEach-Object { "$($_.Hash.ToLowerInvariant())  $($_.Path.Substring($out.Length + 1).Replace('\','/'))" } | Set-Content -Encoding UTF8 "$out\SHA256SUMS.txt"

    $sbomComponents = @(Get-ChildItem "$out\lib\*.jar" | Sort-Object Name | ForEach-Object {
        $h = (Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
        @{ type = "library"; name = $_.BaseName; hashes = @(@{ alg = "SHA-256"; content = $h }) }
    })
    @{
        bomFormat = "CycloneDX"
        specVersion = "1.5"
        version = 1
        metadata = @{ component = @{ type = "application"; name = "ApkSpy"; version = "1.1.0-rc1"; licenses = @(@{ license = @{ id = "AGPL-3.0-or-later" } }) } }
        components = $sbomComponents
    } | ConvertTo-Json -Depth 6 | Set-Content -Encoding UTF8 "$out\sbom.cdx.json"

    if ($ZipOut -ne "") {
        $zipFull = [System.IO.Path]::GetFullPath($ZipOut)
        if (Test-Path $zipFull) { Remove-Item $zipFull -Force }
        Compress-Archive -Path "$out\*" -DestinationPath $zipFull -CompressionLevel Optimal
        $zipHash = (Get-FileHash $zipFull -Algorithm SHA256).Hash.ToLowerInvariant()
        "$zipHash  $(Split-Path -Leaf $zipFull)" | Set-Content -Encoding UTF8 "$zipFull.sha256"
        Get-Item $zipFull,"$zipFull.sha256"
    }
    Get-Item "$out/ApkSpy.exe","$out/SHA256SUMS.txt","$out/sbom.cdx.json"
} finally {Pop-Location}
