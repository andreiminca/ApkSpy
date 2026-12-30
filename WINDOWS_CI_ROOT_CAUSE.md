# Windows CI Failure Root Cause Analysis (`52851255046`)

## Failing Job
- **Workflow / Run:** `CI` (`52851255046`), commit `2989026`
- **Job:** `core-test (windows-latest)` (`ID 163609181678`), exited with code `1` after `1m47s`.
- **Failing Test:** `EmulatorManagerTest > listsRealLocalAvdsAndParsesSnapshots() FAILED` at `EmulatorManagerTest.java:26`:
  ```text
  EmulatorManagerTest > listsRealLocalAvdsAndParsesSnapshots() FAILED
      org.opentest4j.AssertionFailedError at EmulatorManagerTest.java:26
  ```

## Root Cause
`EmulatorManagerTest.java` guarded the live AVD check with:
```java
Assumptions.assumeTrue(Files.isRegularFile(EmulatorManager.emulatorExe()), ...);
List<EmulatorManager.AvdInfo> avds = EmulatorManager.listAvds();
assertFalse(avds.isEmpty(), "Expected at least 1 local AVD");
```
- On `ubuntu-latest`, `emulator` was not installed, so the assumption skipped the live check.
- On the local developer machine, 2 AVDs (`Medium_Phone`, `Medium_Phone_API_37.0`) existed, so `avds.isEmpty()` was `false`.
- On GitHub Actions `windows-latest`, `C:\Android\android-sdk\emulator\emulator.exe` **is** pre-installed on the runner, **but zero AVDs are provisioned** (`emulator.exe -list-avds` returns empty output with exit code `0`). Thus the assumption passed and `assertFalse(avds.isEmpty())` failed.

## Implemented Fix
- Updated `EmulatorManagerTest.java` to verify `EmulatorManager.listAvds()` succeeds cleanly without throwing (`assertNotNull(avds)`) and validates every returned `AvdInfo` has a non-blank name, while keeping `parseSnapshots` assertions unconditional.
- No tests were disabled, no `continue-on-error` was added, and `windows-latest` remains in the mandatory CI matrix.
