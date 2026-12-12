@ECHO OFF
SETLOCAL
SET "MVNW_DIR=%~dp0"
SET "MAVEN_HOME=%MVNW_DIR%.mvn\apache-maven-3.9.16"
IF NOT EXIST "%MAVEN_HOME%\bin\mvn.cmd" (
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $zip=Join-Path '%MVNW_DIR%.mvn' 'apache-maven.zip'; Invoke-WebRequest 'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/apache-maven-3.9.16-bin.zip' -OutFile $zip; Expand-Archive -Force $zip '%MVNW_DIR%.mvn'; Remove-Item $zip"
  IF ERRORLEVEL 1 EXIT /B 1
)
CALL "%MAVEN_HOME%\bin\mvn.cmd" %*

