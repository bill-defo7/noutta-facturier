@echo off
REM ==================================================================
REM  Installe NOUTTA Facturier comme service Windows (démarrage auto)
REM  et ouvre le port 8080 sur le réseau privé de la boutique.
REM  Clic droit > Exécuter en tant qu'administrateur.
REM ==================================================================
setlocal
cd /d "%~dp0"

net session >nul 2>&1
if errorlevel 1 (
  echo [ERREUR] Lancez ce script en tant qu'administrateur.
  pause & exit /b 1
)

where java >nul 2>&1
if errorlevel 1 (
  echo [ERREUR] Java introuvable. Installez Temurin JRE 17 avec l'option "Add to PATH".
  pause & exit /b 1
)

if not exist "noutta-facturier.jar" ( echo [ERREUR] noutta-facturier.jar absent. & pause & exit /b 1 )
if not exist "noutta-facturier.exe" ( echo [ERREUR] noutta-facturier.exe ^(WinSW^) absent. & pause & exit /b 1 )
if not exist "config\application-prod.yml" ( echo [ERREUR] config\application-prod.yml absent. & pause & exit /b 1 )

findstr /c:"<" "config\application-prod.yml" | findstr /v /c:"#" >nul
if not errorlevel 1 (
  echo [ERREUR] config\application-prod.yml contient encore des valeurs ^<A_REMPLACER^>.
  pause & exit /b 1
)

if not exist logs mkdir logs
if not exist sauvegardes mkdir sauvegardes

echo Installation du service...
noutta-facturier.exe install || ( echo [ERREUR] Installation du service impossible. & pause & exit /b 1 )

echo Ouverture du port 8080 (reseau prive uniquement)...
netsh advfirewall firewall delete rule name="NOUTTA Facturier" >nul 2>&1
netsh advfirewall firewall add rule name="NOUTTA Facturier" dir=in action=allow protocol=TCP localport=8080 profile=private >nul

echo Demarrage...
noutta-facturier.exe start

echo.
echo  Service installe. Patientez 30 secondes puis ouvrez :
echo    sur ce PC        : http://localhost:8080
echo    sur les postes   : http://ADRESSE-IP-DE-CE-PC:8080
echo  Adresse IP de ce PC :
ipconfig | findstr /i "IPv4"
echo.
pause
