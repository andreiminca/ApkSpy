plugins { application }

application { applicationName = "ApkStudio" }
distributions { main { contents {
    from("../tools/apktool.jar") { into("tools") }
    from("../Launch.cmd","../README.md")
    from("../sample/build/sample.apk")
    from("../upstream/Apktool/LICENSE.md") { rename { "Apktool-LICENSE.md" } }
    from("../upstream/jadx/LICENSE") { rename { "JADX-LICENSE" } }
} } }
dependencies {
    implementation("com.google.code.gson:gson:2.14.0")
    implementation("com.fifesoft:rsyntaxtextarea:3.6.0")
    implementation("io.github.java-diff-utils:java-diff-utils:4.15")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
}
tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "failed", "skipped", "standardOut", "standardError") }
    inputs.files(rootProject.file("sample/build/sample.apk"), rootProject.file("tools/apktool.jar"))
    workingDir = rootDir
}
dependencies { implementation(project(":core")) }
application { mainClass.set("dev.apkjadx.cli.Main") }
