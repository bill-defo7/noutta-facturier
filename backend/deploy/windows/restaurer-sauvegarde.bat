@echo off
REM ==================================================================
REM  RESTAURATION : remplace TOUTES les données actuelles par celles d'une sauvegarde.
REM  Usage : glisser-déposer un fichier .dump sur ce script, ou
REM          restaurer-sauvegarde.bat C:\NOUTTA\sauvegardes\noutta_20261021_200000.dump
REM  Lancer en administrateur (le service est arrêté pendant l'opération).
REM ==================================================================
setlocal
cd /d "%~dp0"
set PG_BIN=C:\Program Files\PostgreSQL\16\bin

if "%~1"=="" ( echo Indiquez le fichier .dump a restaurer. & pause & exit /b 1 )
if not exist "%~1" ( echo Fichier introuvable : %~1 & pause & exit /b 1 )

echo.
echo  ATTENTION : toutes les donnees actuelles seront remplacees par :
echo    %~1
set /p CONFIRM=Tapez OUI pour continuer :
if /i not "%CONFIRM%"=="OUI" ( echo Annule. & pause & exit /b 0 )

echo Sauvegarde de securite de l'etat actuel...
call "%~dp0sauvegarde-manuelle.bat" nopause

echo Arret du service...
noutta-facturier.exe stop
timeout /t 5 /nobreak >nul

echo Restauration...
"%PG_BIN%\pg_restore.exe" --host=localhost --port=5432 --username=noutta --dbname=noutta_facturier --clean --if-exists --no-owner --no-privileges --single-transaction "%~1"
if errorlevel 1 (
  echo [ERREUR] Restauration en echec : la base n'a pas ete modifiee.
) else (
  echo Restauration terminee.
)

echo Redemarrage du service...
noutta-facturier.exe start
pause
