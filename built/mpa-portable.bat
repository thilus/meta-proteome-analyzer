@echo off
cd /d "%~dp0"
java -Xmx3000m -jar "mpa-portable-${project.version}.jar"
if errorlevel 1 pause