@echo off
setlocal
cd /d "%~dp0"
if not exist "target\gmnh-desktop-0.1.0-SNAPSHOT.jar" (
  echo Building GMNH Desktop...
  call mvn -q -f pom.xml package
  if errorlevel 1 exit /b 1
)
set "JAVAW=javaw"
if defined JAVA_HOME set "JAVAW=%JAVA_HOME%\bin\javaw.exe"
start "" "%JAVAW%" -jar "target\gmnh-desktop-0.1.0-SNAPSHOT.jar" %*
endlocal
