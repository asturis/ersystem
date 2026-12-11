@echo off
setlocal
cd /d "%~dp0"
set "JAVA=java"
if exist "C:\code\jdk21\jdk-21.0.12.1\bin\java.exe" set "JAVA=C:\code\jdk21\jdk-21.0.12.1\bin\java.exe"
"%JAVA%" docs\UpdateReport.java
if errorlevel 1 pause
