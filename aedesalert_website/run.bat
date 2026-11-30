@echo off
rem Compiles and starts AedesAlert (needs Java 17 or newer). Open http://localhost:8080
cd /d "%~dp0"
if not exist out mkdir out
dir /s /b src\*.java > sources.txt
javac --release 17 -d out @sources.txt || exit /b 1
del sources.txt
java -cp out ph.aedesalert.App %*
