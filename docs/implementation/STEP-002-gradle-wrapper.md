# STEP-002 — Gradle Wrapper Bootstrap

The repository includes `gradlew` and `gradlew.bat` so contributors and CI can run the build without installing Gradle globally.

## Commands

```bash
./gradlew test
./gradlew build
```

Windows:

```powershell
.\gradlew.bat test
```

## Version

The wrapper configuration currently uses:

```text
Gradle 9.6.1
```

The declared distribution is in:

```text
gradle/wrapper/gradle-wrapper.properties
```

## Note

This project uses a lightweight bootstrap wrapper script that downloads the configured Gradle distribution and verifies its SHA-256 checksum. It avoids requiring a preinstalled Gradle during the initial repository setup.

If the team later wants the official Gradle-generated wrapper JAR, run the official wrapper generation command from a machine that already has Gradle installed:

```bash
gradle wrapper --gradle-version 9.6.1 --distribution-type bin
```

Then commit the generated `gradle/wrapper/gradle-wrapper.jar` if policy allows committing wrapper binaries.
