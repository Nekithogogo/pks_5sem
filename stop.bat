@echo off
cd /d "%~dp0KR2-javafx"
rem Stop the database without removing its data volume.
docker compose down
if errorlevel 1 pause
