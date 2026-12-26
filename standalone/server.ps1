param([string]$Java = 'java', [switch]$EventBenchmark, [switch]$ConsoleFilter)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    & ./prepare.ps1 -Server -ModernLogging:$ConsoleFilter
    $vm = @()
    if ($EventBenchmark) { $vm += '-Dneoforge.compat.eventbenchmark=true' }
    if ($ConsoleFilter) {
        $vm += '-Dneoforge.compat.consolefilter=true'
        $vm += '-DLog4jContextSelector=org.apache.logging.log4j.core.selector.BasicContextSelector'
        $vm += '-Dlog4j.configurationFile=modern-log.xml'
        $main = @('-cp','log4j-api-2.25.2.jar;log4j-core-2.25.2.jar;server.jar','net.minecraft.server.MinecraftServer')
    } else {
        $vm += '-Dlog4j.configurationFile=log4j2_17-111.xml'
        $main = @('-jar','server.jar')
    }
    & $Java @vm '-javaagent:neoforge18.jar' @main nogui
    if ($LASTEXITCODE) { throw "Server exited with code $LASTEXITCODE" }
} finally { Pop-Location }
