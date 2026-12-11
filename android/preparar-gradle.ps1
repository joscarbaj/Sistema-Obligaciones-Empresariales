$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$version = '8.9'
$work = Join-Path ([System.IO.Path]::GetTempPath()) ('jd-gradle-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work | Out-Null
try {
    # Distribucion oficial y verificacion SHA256 antes de ejecutar.
    $url = "https://services.gradle.org/distributions/gradle-$version-bin.zip"
    $zip = Join-Path $work 'gradle.zip'
    Write-Host 'Descargando Gradle oficial y verificando su integridad...'
    Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing
    $sha = (Invoke-WebRequest -Uri "$url.sha256" -UseBasicParsing).Content
    if ($sha -is [byte[]]) { $sha = [Text.Encoding]::ASCII.GetString($sha) }
    $expected = $sha.Trim().Split(' ')[0].ToUpperInvariant()
    if ((Get-FileHash $zip -Algorithm SHA256).Hash -ne $expected) { throw 'El SHA256 no coincide.' }
    Expand-Archive -Path $zip -DestinationPath $work
    $jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
    if (-not $env:JAVA_HOME -and (Test-Path (Join-Path $jbr 'bin\java.exe'))) { $env:JAVA_HOME = $jbr }
    if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Instala Android Studio o configura JAVA_HOME con JDK 17.' }
    $tempProject = Join-Path $work 'wrapper-project'
    New-Item -ItemType Directory $tempProject | Out-Null
    Set-Content (Join-Path $tempProject 'settings.gradle') "rootProject.name = 'wrapper-bootstrap'" -Encoding ascii
    Set-Content (Join-Path $tempProject 'build.gradle') '' -Encoding ascii
    & (Join-Path $work "gradle-$version\bin\gradle.bat") -p $tempProject --no-daemon wrapper --gradle-version $version --distribution-type bin
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo generar el Gradle Wrapper.' }
    Copy-Item (Join-Path $tempProject 'gradlew') . -Force
    Copy-Item (Join-Path $tempProject 'gradlew.bat') . -Force
    Copy-Item (Join-Path $tempProject 'gradle\wrapper\gradle-wrapper.jar') 'gradle\wrapper\' -Force
    $props = 'gradle\wrapper\gradle-wrapper.properties'
    $lines = Get-Content $props | Where-Object { $_ -notmatch '^distributionSha256Sum=' }
    Set-Content $props $lines -Encoding ascii
    Add-Content $props "distributionSha256Sum=$($expected.ToLowerInvariant())" -Encoding ascii
    Write-Host 'Listo. Abre esta carpeta en Android Studio.' -ForegroundColor Green
} finally { Remove-Item $work -Recurse -Force -ErrorAction SilentlyContinue }
