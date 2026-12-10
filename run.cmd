@echo off
setlocal
if exist "C:\code\jdk21\jdk-21.0.12.1\bin\java.exe" set "JAVA_HOME=C:\code\jdk21\jdk-21.0.12.1"
cd /d "%~dp0"
call mvnw.cmd javafx:run
if errorlevel 1 pause
