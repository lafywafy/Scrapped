param([string]$Jdk = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (!$Jdk) { $Jdk = (Get-ChildItem .local/*/bin/javac.exe | Select-Object -First 1).Directory.Parent.FullName }
    if (!$Jdk -or !(Test-Path "$Jdk/bin/javac.exe")) { throw 'Supply -Jdk with a Java 8 JDK directory' }
    function Invoke-JdkTool($tool) {
        & "$Jdk/bin/$tool.exe" @args
        if ($LASTEXITCODE) { throw "$tool failed" }
    }
    function Get-Library($name, $url, $hash) {
        $path = ".local/$name.jar"
        if (!(Test-Path $path)) { Invoke-WebRequest -UseBasicParsing $url -OutFile $path }
        if ((Get-FileHash $path).Hash -ne $hash) { throw "Invalid checksum for $path" }
    }
    New-Item -ItemType Directory -Force .local,build | Out-Null
    Get-Library forge 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.8-11.14.4.1577/forge-1.8-11.14.4.1577-universal.jar' 'E6F89F6FA17535AC9721B8339AA5AF370B3A95AA11D12EA228FBC69F44425B86'
    Get-Library guava 'https://libraries.minecraft.net/com/google/guava/guava/17.0/guava-17.0.jar' '8C36A80EA613D0B6B8040A17CF837C5BBE3677BC1B06A058A6C174FDB787EBBC'
    $work = "build/" + [guid]::NewGuid()
    New-Item -ItemType Directory "$work/main","$work/tests" | Out-Null
    $libs = '.local/forge.jar;.local/guava.jar'
    Invoke-JdkTool javac -encoding UTF-8 -source 8 -target 8 '-proc:none' -cp $libs -d "$work/main" (Get-ChildItem src -Recurse -Filter *.java).FullName
    Invoke-JdkTool javac -encoding UTF-8 -source 8 -target 8 '-proc:none' -cp "$libs;$work/main" -d "$work/tests" (Get-ChildItem test -Filter *.java).FullName
    foreach ($test in 'UtilityTest','BridgeTest') {
        Invoke-JdkTool java -ea -cp "$libs;$work/main;$work/tests" $test
    }
    $root = if (Test-Path LICENSE.txt) { "." } else { ".." }
    Copy-Item "$root/LICENSE.txt","$root/CREDITS.txt",README.md "$work/main"
    Invoke-JdkTool jar cf build/neoforge18-api-0.1.0.jar -C "$work/main" .
    Invoke-JdkTool jar cf build/neoforge18-api-0.1.0-sources.jar src test build.ps1 README.md -C $root LICENSE.txt -C $root CREDITS.txt
} finally {
    Pop-Location
}
