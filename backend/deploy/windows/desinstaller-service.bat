@echo off
REM Arrête et supprime le service (les données en base et les sauvegardes sont conservées).
cd /d "%~dp0"
net session >nul 2>&1
if errorlevel 1 ( echo [ERREUR] Lancez ce script en tant qu'administrateur. & pause & exit /b 1 )
noutta-facturier.exe stop
noutta-facturier.exe uninstall
netsh advfirewall firewall delete rule name="NOUTTA Facturier" >nul 2>&1
echo Service supprime.
pause
