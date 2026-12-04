$ErrorActionPreference = 'Stop'

$projectDirectory = Split-Path -Parent $PSScriptRoot
$bootJar = Join-Path $PSScriptRoot 'admin/target/admin.jar'
$devConfig = Join-Path $PSScriptRoot 'admin/src/main/resources/application-dev.yml'

if (-not (Test-Path -LiteralPath $bootJar -PathType Leaf)) {
    throw 'JAR missing. Run mvn -f backend/pom.xml clean verify from the repository root.'
}
if (-not (Test-Path -LiteralPath $devConfig -PathType Leaf)) {
    throw 'Local application-dev.yml missing. See backend/README.md.'
}

Push-Location -LiteralPath $projectDirectory
try {
    & java.exe '-Dfile.encoding=UTF-8' -jar $bootJar '--spring.profiles.active=druid,dev' `
        '--spring.config.additional-location=file:./backend/admin/src/main/resources/application-dev.yml'
    if ($LASTEXITCODE -ne 0) {
        throw "Backend exited with code $LASTEXITCODE."
    }
} finally {
    Pop-Location
}
