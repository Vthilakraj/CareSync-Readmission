@echo off
setlocal
cd /d "%~dp0"
if not exist "data\console.mv.db" (
  echo No local CareSync database found in data. Run this in the original project folder.
  exit /b 1
)
javac -encoding UTF-8 --release 17 -d out src\*.java tools\TransferMySql.java
if errorlevel 1 exit /b 1
set "CARE_URL=jdbc:h2:./data/console"
java -cp out Drivers
if errorlevel 1 exit /b 1
set "CARE_URL=jdbc:mysql://localhost:3306/careconsole"
java -cp out Drivers
if errorlevel 1 exit /b 1
java -cp "out;lib/*" TransferMySql
if errorlevel 1 exit /b 1
endlocal
