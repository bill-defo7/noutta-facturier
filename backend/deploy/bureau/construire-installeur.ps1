<#
.SYNOPSIS
  Fabrique l'installeur Windows « NOUTTA Facturier » (version bureau, un seul PC).

.DESCRIPTION
  1. Build du frontend React (npm ci + npm run build)
  2. Build du backend avec le frontend intégré (mvnw -Pavec-frontend package, tests compris)
  3. Extraction du jar Spring Boot (démarrage plus rapide, cache CDS possible)
  4. Téléchargement et allègement de PostgreSQL (binaires officiels EDB pour Windows)
  5. Image applicative jpackage avec un Java réduit (jlink)
  6. Installeur Inno Setup : target\bureau\NOUTTA-Facturier-Setup-<version>.exe

  Prérequis (déjà présents sur les machines GitHub Actions windows-latest) :
  JDK 21, Node 22, Inno Setup 6, accès internet.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File backend\deploy\bureau\construire-installeur.ps1
  ... -Version 1.1.1 -SansTests -PgZip C:\Telechargements\postgresql-16.16-2-windows-x64-binaries.zip
#>
param(
    [string]$Version = "",
    [string]$PgVersion = "16.16-2",
    [string]$PgZip = "",
    [switch]$SansTests
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"   # Invoke-WebRequest beaucoup plus rapide

$ici      = $PSScriptRoot
$backend  = (Resolve-Path (Join-Path $ici "..\..")).Path
$frontend = (Resolve-Path (Join-Path $backend "..\frontend")).Path
$travail  = Join-Path $backend "target\bureau"
$entree   = Join-Path $travail "entree"
$image    = Join-Path $travail "image"
$nomAppli = "NOUTTA Facturier"

function Etape($texte) { Write-Host ""; Write-Host "=== $texte" -ForegroundColor Cyan }
function Verifier($code, $quoi) { if ($code -ne 0) { throw "$quoi a échoué (code $code)" } }

# ------------------------------------------------------------------ version
if (-not $Version) {
    if ($env:GITHUB_REF_TYPE -eq "tag" -and $env:GITHUB_REF_NAME -match '^v?(\d+\.\d+\.\d+)$') {
        $Version = $Matches[1]
    } else {
        $Version = ([xml](Get-Content (Join-Path $backend "pom.xml"))).project.version
    }
}
if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw "Version invalide : $Version (attendu : 1.2.3)" }
Write-Host "NOUTTA Facturier $Version - PostgreSQL $PgVersion"

# --------------------------------------------------------------- frontend
Etape "1/6 Frontend React"
Push-Location $frontend
try {
    npm ci --no-audit --no-fund; Verifier $LASTEXITCODE "npm ci"
    npm run build;               Verifier $LASTEXITCODE "npm run build"
} finally { Pop-Location }

# ---------------------------------------------------------------- backend
Etape "2/6 Backend Spring Boot (frontend intégré)"
Push-Location $backend
try {
    $argsMaven = @("-B", "-ntp", "-Pavec-frontend", "clean", "package")
    if ($SansTests) { $argsMaven += "-DskipTests" }
    & .\mvnw.cmd @argsMaven; Verifier $LASTEXITCODE "Maven"
} finally { Pop-Location }

# --------------------------------------------------------------- extraction
Etape "3/6 Extraction du jar"
if (Test-Path $travail) { Remove-Item $travail -Recurse -Force }
New-Item -ItemType Directory -Force -Path $travail | Out-Null
& java "-Djarmode=tools" -jar (Join-Path $backend "target\noutta-facturier.jar") extract --destination $entree
Verifier $LASTEXITCODE "Extraction du jar"
if (-not (Test-Path (Join-Path $entree "noutta-facturier.jar"))) { throw "Jar extrait introuvable dans $entree" }

# ---------------------------------------------------------------- PostgreSQL
Etape "4/6 PostgreSQL $PgVersion embarqué"
if (-not $PgZip) {
    $PgZip = Join-Path $travail "postgresql-$PgVersion-windows-x64-binaries.zip"
    $url = "https://get.enterprisedb.com/postgresql/postgresql-$PgVersion-windows-x64-binaries.zip"
    Write-Host "Téléchargement $url"
    try {
        Invoke-WebRequest -Uri $url -OutFile $PgZip -UseBasicParsing
    } catch {
        if ($PgVersion -ne "16.16-2") { throw "Téléchargement de PostgreSQL impossible : $url" }
        # Lien de la page officielle https://www.enterprisedb.com/download-postgresql-binaries
        Write-Warning "Lien direct indisponible, essai du lien de la page de téléchargement EDB"
        Invoke-WebRequest -Uri "https://sbp.enterprisedb.com/getfile.jsp?fileid=1260731" -OutFile $PgZip -UseBasicParsing
    }
    $attendu = $null
    try {
        $attendu = ((Invoke-WebRequest -Uri "$url.sha256" -UseBasicParsing).Content -split '\s+')[0].Trim().ToLower()
    } catch {
        Write-Warning "Empreinte SHA-256 non disponible : vérification ignorée"
    }
    if ($attendu) {
        $obtenu = (Get-FileHash $PgZip -Algorithm SHA256).Hash.ToLower()
        if ($attendu -ne $obtenu) { throw "Empreinte SHA-256 incorrecte pour $PgZip" }
        Write-Host "Empreinte SHA-256 vérifiée"
    }
}
$pgTemp = Join-Path $travail "pg"
Expand-Archive -Path $PgZip -DestinationPath $pgTemp -Force
$pgsql = Join-Path $entree "pgsql"
Move-Item (Join-Path $pgTemp "pgsql") $pgsql
# Allègement : ni pgAdmin, ni documentation, ni fichiers de développement
foreach ($inutile in @("pgAdmin 4", "StackBuilder", "doc", "include", "symbols")) {
    $p = Join-Path $pgsql $inutile
    if (Test-Path $p) { Remove-Item $p -Recurse -Force }
}
Get-ChildItem $pgsql -Recurse -Include *.lib, *.pdb | Remove-Item -Force
Remove-Item (Join-Path $pgsql "lib\pgxs") -Recurse -Force -ErrorAction SilentlyContinue
foreach ($outil in @("pg_ctl", "initdb", "postgres", "psql", "createdb", "pg_dump", "pg_restore")) {
    if (-not (Test-Path (Join-Path $pgsql "bin\$outil.exe"))) { throw "PostgreSQL incomplet : $outil.exe absent" }
}
Remove-Item $pgTemp -Recurse -Force
"{0:N0} Mo de PostgreSQL embarqué" -f ((Get-ChildItem $pgsql -Recurse | Measure-Object Length -Sum).Sum / 1MB)

# ----------------------------------------------------------------- jpackage
Etape "5/6 Image applicative (jpackage + Java réduit)"
$optionsJava = @(
    "-Xms64m", "-Xmx384m", "-Xss512k",
    "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1",
    # Cache de démarrage (CDS) créé au premier lancement : les suivants sont nettement plus rapides
    "-XX:SharedArchiveFile=C:/NOUTTA/donnees/cache/noutta.jsa", "-XX:+AutoCreateSharedArchive",
    "-Dfile.encoding=UTF-8", "-Duser.timezone=Africa/Douala", "-Duser.language=fr", "-Duser.country=CM",
    "-Dsun.java2d.dpiaware=true"
)
$argsJpackage = @(
    "--type", "app-image",
    "--dest", $image,
    "--name", $nomAppli,
    "--app-version", $Version,
    "--vendor", "NOUTTA SARL",
    "--description", "Facturation, ventes et stock",
    "--copyright", "NOUTTA SARL",
    "--icon", (Join-Path $ici "icone.ico"),
    "--input", $entree,
    "--main-jar", "noutta-facturier.jar",
    "--main-class", "cm.noutta.facturier.bureau.Lanceur",
    # jdk.localedata : dates en français dans les PDF (« 22 octobre 2026 »)
    "--add-modules", "java.se,jdk.unsupported,jdk.localedata,jdk.charsets,jdk.crypto.ec,jdk.zipfs,jdk.management",
    "--jlink-options", "--strip-native-commands --strip-debug --no-man-pages --no-header-files --compress=zip-6 --include-locales=en,fr"
)
foreach ($o in $optionsJava) { $argsJpackage += @("--java-options", $o) }
& jpackage @argsJpackage; Verifier $LASTEXITCODE "jpackage"
$dossierImage = Join-Path $image $nomAppli
"{0:N0} Mo pour l'application complète" -f ((Get-ChildItem $dossierImage -Recurse | Measure-Object Length -Sum).Sum / 1MB)

# --------------------------------------------------------------- Inno Setup
Etape "6/6 Installeur Inno Setup"
$iscc = (Get-Command iscc.exe -ErrorAction SilentlyContinue).Source
foreach ($c in @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe")) {
    if (-not $iscc -and (Test-Path $c)) { $iscc = $c }
}
if (-not $iscc) {
    Write-Host "Inno Setup absent : installation via Chocolatey"
    choco install innosetup -y --no-progress; Verifier $LASTEXITCODE "Installation d'Inno Setup"
    $iscc = "${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe"
}
Push-Location $ici
try {
    & $iscc "/Qp" "/DAppVersion=$Version" "/DSourceDir=$dossierImage" "/DOutputDir=$travail" "noutta-facturier.iss"
    Verifier $LASTEXITCODE "Inno Setup"
} finally { Pop-Location }

$installeur = Join-Path $travail "NOUTTA-Facturier-Setup-$Version.exe"
Write-Host ""
Write-Host ("Installeur prêt : {0} ({1:N0} Mo)" -f $installeur, ((Get-Item $installeur).Length / 1MB)) -ForegroundColor Green
