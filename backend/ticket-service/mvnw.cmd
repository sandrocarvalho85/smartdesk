@echo off
setlocal
set "BASE_DIR=%~dp0"
set "MAVEN_VERSION=3.9.16"
set "DIST_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip"
if defined MAVEN_USER_HOME (
  set "CACHE_ROOT=%MAVEN_USER_HOME%\wrapper\dists\course-launcher-%MAVEN_VERSION%"
) else (
  set "CACHE_ROOT=%USERPROFILE%\.m2\wrapper\dists\course-launcher-%MAVEN_VERSION%"
)
set "MAVEN_HOME=%CACHE_ROOT%\apache-maven-%MAVEN_VERSION%"
set "ARCHIVE=%CACHE_ROOT%\apache-maven-%MAVEN_VERSION%-bin.zip"

if not exist "%MAVEN_HOME%\bin\mvn.cmd" (
  if not exist "%CACHE_ROOT%" mkdir "%CACHE_ROOT%"
  echo Downloading Apache Maven %MAVEN_VERSION%...
  rem Use Windows PowerShell's own archive module even when called from PowerShell 7.
  set "PSModulePath=%SystemRoot%\System32\WindowsPowerShell\v1.0\Modules"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference = 'Stop'; Invoke-WebRequest -UseBasicParsing $env:DIST_URL -OutFile $env:ARCHIVE; Expand-Archive -LiteralPath $env:ARCHIVE -DestinationPath $env:CACHE_ROOT -Force; Remove-Item -LiteralPath $env:ARCHIVE"
  if errorlevel 1 exit /b 1
)

if not exist "%MAVEN_HOME%\bin\mvn.cmd" exit /b 1
cd /d "%BASE_DIR%" || exit /b 1
call "%MAVEN_HOME%\bin\mvn.cmd" %*
exit /b %errorlevel%
