subprojects {
    tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
}
allprojects { group = "dev.apkjadx"; version = "0.1.0-SNAPSHOT" }
