@echo off
rem Compile and start SmartRescue 2027 (run from the project folder)
cd /d "%~dp0"
if not exist out mkdir out
javac -d out src\*.java && java -cp out MainGUI
