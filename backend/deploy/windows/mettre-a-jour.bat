@echo off
REM ==================================================================
REM  Mise à jour de l'application :
REM  1. placez le nouveau jar dans ce dossier sous le nom noutta-facturier.new.jar
REM  2. lancez ce script en administrateur
REM  Une sauvegarde est faite avant ; l'ancien jar est gardé (retour arrière possible).
REM ==================================================================
setlocal
cd /d "%~dp0"
net session >nul 2>&1
if errorlevel 1 ( echo [ERREUR] Lancez ce script en tant qu'administrateur. & pause & exit /b 1 )
if not exist "noutta-facturier.new.jar" ( echo [ERREUR] noutta-facturier.new.jar absent. & pause & exit /b 1 )

echo 1/4 Sauvegarde de la base avant mise a jour...
call "%~dp0sauvegarde-manuelle.bat" nopause
if errorlevel 1 ( echo [ERREUR] Sauvegarde en echec : mise a jour annulee. & pause & exit /b 1 )

echo 2/4 Arret du service...
noutta-facturier.exe stop
timeout /t 5 /nobreak >nul

echo 3/4 Remplacement du jar (ancien garde en noutta-facturier.old.jar)...
if exist noutta-facturier.old.jar del noutta-facturier.old.jar
ren noutta-facturier.jar noutta-facturier.old.jar
ren noutta-facturier.new.jar noutta-facturier.jar

echo 4/4 Redemarrage (les migrations de base s'appliquent automatiquement)...
noutta-facturier.exe start
echo Termine. Verifiez http://localhost:8080 dans 30 secondes.
echo En cas de probleme : arreter le service, remettre noutta-facturier.old.jar, restaurer la sauvegarde.
pause
