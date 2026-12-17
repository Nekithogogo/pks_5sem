@echo off
cd /d "%~dp0"
if not exist "target\autosalon-testdrive.jar" (
    echo target\autosalon-testdrive.jar not found. Build the project first: mvn clean package
    pause
    exit /b 1
)
java -jar target\autosalon-testdrive.jar
pause
