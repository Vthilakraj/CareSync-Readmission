@echo off
setlocal
cd /d "%~dp0"
javac -encoding UTF-8 --release 17 -d out src\*.java
if errorlevel 1 exit /b 1
java -cp out Drivers
if errorlevel 1 exit /b 1
java -cp "out;lib/*" CareSync
