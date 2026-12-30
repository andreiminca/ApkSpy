# Run in PowerShell 7 from the project root after sample/build.ps1
$ErrorActionPreference='Stop'
$env:JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
$apk='audit/BarcodeScanner.apk'
if (!(Test-Path $apk)) {
    Invoke-WebRequest https://github.com/zxing/zxing/releases/download/BS-4.7.8/BarcodeScanner-4.7.8.apk -OutFile $apk
}
if ((Get-FileHash $apk).Hash -ne '4D8C739E115E7AAF824DDA3F2A55667459C48C2F140D15EADFD6D3D6271BB0B3') {throw 'Unexpected APK hash'}
$dir='audit/run-'+(Get-Date -Format yyyyMMdd-HHmmss)
New-Item -ItemType Directory $dir | Out-Null
Write-Output $dir
function Invoke-Captured([string]$name,[string]$exe,[string[]]$arguments,[int]$expected=0) {
    $proc=Start-Process -FilePath $exe -ArgumentList $arguments -WindowStyle Hidden -Wait -PassThru -RedirectStandardOutput "$dir/$name.stdout" -RedirectStandardError "$dir/$name.stderr"
    Write-Output "$name exit $($proc.ExitCode)"
    if ($proc.ExitCode -ne $expected) { throw "See $dir/$name.stderr" }
}
Invoke-Captured build java @('-classpath','gradle/wrapper/gradle-wrapper.jar','org.gradle.wrapper.GradleWrapperMain','--console=plain','--parallel','--rerun-tasks','build',':cli:installDist')
$owner='com.google.zxing.client.android.book.SearchBookContentsListItem'
$id='set(Lcom/google/zxing/client/android/book/SearchBookContentsResult;)V'
Invoke-Captured edit java @('-cp','cli/build/install/ApkStudio/lib/*','dev.apkjadx.cli.Main',$apk,"$dir/work",$owner,$id,'audit/edit.txt')
$signed=Get-ChildItem "$dir/work" -Filter signed.apk -Recurse | Select-Object -ExpandProperty FullName
Invoke-Captured reopen java @('-jar','tools/apktool.jar','d','-o',"$dir/reopened",('"' + $signed + '"'))
$target='smali/com/google/zxing/client/android/book/SearchBookContentsListItem.smali'
$backup=Get-ChildItem "$dir/work/backup-*/SearchBookContentsListItem.smali" | Select-Object -ExpandProperty FullName
Invoke-Captured diff git @('diff','--no-index','--no-color',('"' + $backup + '"'),"$dir/reopened/$target") 1
Copy-Item "$dir/diff.stdout" "$dir/rebuilt.diff"
Copy-Item core/build/test-results/test/TEST-*.xml,cli/build/test-results/test/TEST-*.xml $dir
Get-ChildItem $dir -File | Select-Object Name,Length
