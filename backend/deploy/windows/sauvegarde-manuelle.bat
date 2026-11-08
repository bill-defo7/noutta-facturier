@echo off
REM ==================================================================
REM  Sauvegarde immédiate de la base dans C:\NOUTTA\sauvegardes
REM  (en plus de la sauvegarde automatique de 20h faite par l'application).
REM  Le mot de passe est demandé, ou lu dans la variable PGPASSWORD.
REM ==================================================================
setlocal
set PG_BIN=C:\Program Files\PostgreSQL\16\bin
set DOSSIER=%~dp0sauvegardes
if not exist "%DOSSIER%" mkdir "%DOSSIER%"

for /f %%i in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd_HHmmss"') do set HORO=%%i
set FICHIER=%DOSSIER%\noutta_%HORO%_manuel.dump

"%PG_BIN%\pg_dump.exe" --host=localhost --port=5432 --username=noutta --format=custom --no-owner --no-privileges --file="%FICHIER%" noutta_facturier
if errorlevel 1 (
  echo [ERREUR] Sauvegarde en echec.
  if not "%1"=="nopause" pause
  exit /b 1
)
echo Sauvegarde OK : %FICHIER%
echo Pensez a copier ce fichier sur une cle USB ou un disque externe.
if not "%1"=="nopause" pause
exit /b 0
