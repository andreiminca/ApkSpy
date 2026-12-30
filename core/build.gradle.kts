plugins { `java-library` }

dependencies {
    api("io.github.skylot:jadx-core:1.5.6")
    runtimeOnly("io.github.skylot:jadx-dex-input:1.5.6")
    implementation("com.android.tools.smali:smali-baksmali:3.0.9")
    implementation("com.android.tools.smali:smali-dexlib2:3.0.9")
    implementation("org.ow2.asm:asm:9.8")
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped", "standardOut", "standardError") }
    inputs.files(rootProject.file("sample/build/sample.apk"), rootProject.file("audit/BarcodeScanner.apk"),
        rootProject.file("audit/edit.txt"), rootProject.file("tools/apktool.jar"))
    workingDir = rootDir
}
