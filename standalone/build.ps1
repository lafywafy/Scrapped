param([string]$Jdk = $env:JAVA_HOME, [switch]$Smoke)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (!$Jdk) { $Jdk = (Get-ChildItem ../port-1.8/.local/*/bin/javac.exe | Select-Object -First 1).Directory.Parent.FullName }
    if (!$Jdk -or !(Test-Path "$Jdk/bin/javac.exe")) { throw 'Specify -Jdk with a Java 8 JDK directory' }
    $Jdk = (Resolve-Path $Jdk).Path
    function Invoke-JdkTool($tool) {
        & "$Jdk/bin/$tool.exe" @args
        if ($LASTEXITCODE) { throw "$tool failed" }
    }
    & ./prepare.ps1 -Destination .local -Server:$Smoke
    $work = "build/" + [guid]::NewGuid()
    $dist = "$work/release"
    $source = "$work/source"
    New-Item -ItemType Directory -Force "$work/classes","$work/tests","$work/example",$dist,$source | Out-Null
    Copy-Item src,test,example,modern -Destination $source -Recurse
    if (Test-Path LICENSE.txt) {
        Copy-Item LICENSE.txt,CREDITS.txt $source
    } else {
        Copy-Item ../LICENSE.txt,../CREDITS.txt $source
        $shared = '../port-1.8/src'
        foreach ($file in Get-ChildItem $shared -Filter *.java -Recurse) {
            if ($file.Name -eq 'LegacyMod.java') { continue }
            $rel = $file.FullName.Substring((Resolve-Path $shared).Path.Length + 1)
            $target = Join-Path "$source/src" $rel
            New-Item -ItemType Directory -Force (Split-Path $target) | Out-Null
            Copy-Item $file.FullName $target
        }
        Copy-Item ../port-1.8/test/UtilityTest.java "$source/test"
    }
    Copy-Item agent.mf,build.ps1,prepare.ps1,server.ps1,modern-log.xml,README.md,GAMEPLAY.txt $source
    Copy-Item "$source/LICENSE.txt","$source/CREDITS.txt",README.md "$work/classes"
    $libraries = @("asm-9.7.1.jar","asm-tree-9.7.1.jar","asm-analysis-9.7.1.jar","core-3.6.7.jar","toml-3.6.7.jar","brigadier-1.3.10.jar") | ForEach-Object { ".local/$_" }
    $deps = $libraries -join ";"
    $compile = @('-encoding','UTF-8','-source','8','-target','8','-proc:none')
    Invoke-JdkTool javac @compile -cp $deps -d "$work/classes" (Get-ChildItem "$source/src" -Recurse -Filter *.java).FullName
    Invoke-JdkTool jar cfm "$dist/neoforge18.jar" agent.mf -C "$work/classes" .
    $cp = "$deps;$dist/neoforge18.jar"
    Invoke-JdkTool javac @compile -cp $cp -d "$work/example" example/Example.java
    Invoke-JdkTool jar cf "$dist/example.jar" -C "$work/example" . -C $source LICENSE.txt -C example assets -C example pack.mcmeta
    Invoke-JdkTool javac @compile -cp $cp -d "$work/tests" (Get-ChildItem "$source/test" -Filter *.java).FullName
    foreach ($test in 'UtilityTest','FluidTest','EnergyTest','BusTest','SubscriberTest','ConfigTest','CapabilityTest','LoaderTest','RegistryTest','HookTest','BlockTest','RenderTest','NetworkTest','ResourceTest','WorldFluidTest','PersistenceTest','SyncTest','AdvancedRenderTest') {
        $extra = @()
        if ($test -in 'HookTest','BlockTest','RenderTest','NetworkTest','ResourceTest','WorldFluidTest','PersistenceTest','SyncTest','AdvancedRenderTest') {
            foreach ($file in '.local/client.jar','.local/server.jar') { if (Test-Path $file) { $extra += $file } }
        }
        Invoke-JdkTool java -ea -cp "$cp;$work/tests" $test @extra
    }
    Invoke-JdkTool java -ea -cp "$cp;$work/tests" LoaderTest CLIENT
    Invoke-JdkTool java -ea -cp "$cp;$work/tests" SubscriberTest CLIENT
    Copy-Item prepare.ps1,server.ps1,modern-log.xml,README.md,GAMEPLAY.txt,"$source/LICENSE.txt","$source/CREDITS.txt" $dist
    Invoke-JdkTool jar cMf "$dist/neoforge18-sources.zip" -C $source .
    if ($Smoke) {
        $run = "$work/smoke"
        New-Item -ItemType Directory -Force "$run/mods" | Out-Null
        Copy-Item $libraries $run
        Copy-Item "$dist/neoforge18.jar",.local/server.jar,.local/log4j2_17-111.xml $run
        Copy-Item "$dist/example.jar" "$run/mods"
        if (Test-Path .local/client.jar) {
            Invoke-JdkTool java "-javaagent:$run/neoforge18.jar" "-Dneoforge.mods=$run/mods" -cp "$work/tests;.local/client.jar" ClientProbe
        }
        Push-Location $run
        try {
            $proc = Start-Process -FilePath "$Jdk/bin/java.exe" -ArgumentList '-Dlog4j.configurationFile=log4j2_17-111.xml','-javaagent:neoforge18.jar','-jar','server.jar','nogui' -RedirectStandardOutput stdout.log -RedirectStandardError stderr.log -WindowStyle Hidden -PassThru
            try {
                for ($i=0; $i -lt 120 -and !$proc.HasExited; $i++) {
                    if ((Test-Path eula.txt) -and (Select-String -Quiet -Path stdout.log -Pattern 'agree to the EULA')) { break }
                    Start-Sleep -Milliseconds 250
                }
            } finally {
                if (!$proc.HasExited -and !$proc.WaitForExit(2000)) { $proc.Kill() }
                $proc.WaitForExit()
            }
            $log = Get-Content stdout.log -Raw
            Get-Content stderr.log
            Write-Host $log
            if ($log -notmatch 'Verified block and item example:slate' -or $log -notmatch 'Hello from 1.8' -or $log -notmatch 'Verified example:token' -or $log -notmatch 'Hooked net/minecraft/server/MinecraftServer' -or !(Test-Path eula.txt)) { throw 'Server smoke test failed' }
        } finally { Pop-Location }
    }
    Invoke-JdkTool jar cMf build/neoforge18-standalone.zip -C $dist .
    Write-Host 'Built build/neoforge18-standalone.zip'
} finally { Pop-Location }
