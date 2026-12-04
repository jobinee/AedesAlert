@echo off
rem Compiles AedesAlert with the checks in test\ and runs them (needs Java 17 or newer).
cd /d "%~dp0"
if not exist out-test mkdir out-test
dir /s /b src\*.java test\*.java > sources.txt
javac --release 17 -d out-test @sources.txt || exit /b 1
del sources.txt
java -cp out-test ph.aedesalert.MissingWeekTest
