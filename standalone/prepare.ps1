param([switch]$Server, [string]$Destination = $PSScriptRoot, [switch]$ModernLogging)
$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Force $Destination | Out-Null
function Get-VerifiedFile($name, $url, $hash) {
    $file = Join-Path $Destination $name
    if (!(Test-Path -LiteralPath $file)) {
        $tmp = "$file.$([guid]::NewGuid()).download"
        Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $tmp
        if ((Get-FileHash -LiteralPath $tmp).Hash -ne $hash) { throw "Checksum mismatch for $name" }
        Move-Item -LiteralPath $tmp -Destination $file
    }
    if ((Get-FileHash -LiteralPath $file).Hash -ne $hash) { throw "Unexpected existing file $file" }
}
Get-VerifiedFile asm-9.7.1.jar 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.7.1/asm-9.7.1.jar' '8CADD43AC5EB6D09DE05FAECCA38B917A040BB9139C7EDEB4CC81C740B713281'
Get-VerifiedFile asm-analysis-9.7.1.jar 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.7.1/asm-analysis-9.7.1.jar' '85B29371884BA31BB76EDF22323C2C24E172C3267A67152EBA3D1CCC2E041EF2'
Get-VerifiedFile asm-tree-9.7.1.jar 'https://repo.maven.apache.org/maven2/org/ow2/asm/asm-tree/9.7.1/asm-tree-9.7.1.jar' '9929881F59EB6B840E86D54570C77B59CE721D104E6DFD7A40978991C2D3B41F'
Get-VerifiedFile core-3.6.7.jar 'https://repo.maven.apache.org/maven2/com/electronwill/night-config/core/3.6.7/core-3.6.7.jar' 'FA1272C026B500338DAE2997F5EA4B02C632F54769DE9649A6A390CA1CB234BE'
Get-VerifiedFile toml-3.6.7.jar 'https://repo.maven.apache.org/maven2/com/electronwill/night-config/toml/3.6.7/toml-3.6.7.jar' 'C0A69BB6E3DADEBB183184B57F92B865C9FD7C8191F37133A70E519AC09DAD11'
Get-VerifiedFile brigadier-1.3.10.jar 'https://libraries.minecraft.net/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar' 'C8EE4136E474AC7723CA2B432EC8D1A2BC88EF7D1EC57C314BA9E33CDC83DD75'
if ($ModernLogging) {
    Get-VerifiedFile log4j-api-2.25.2.jar 'https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-api/2.25.2/log4j-api-2.25.2.jar' '9FD66C9FE0BEA06FA9666C147989A46CAFAA92B4A88753697D3945CC43338CBB'
    Get-VerifiedFile log4j-core-2.25.2.jar 'https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-core/2.25.2/log4j-core-2.25.2.jar' 'E50DB7701430FF907981850EF527A41D51A53DD0017F53A0860AFCBAB8570277'
}
if ($Server) {
    Get-VerifiedFile server.jar 'https://launcher.mojang.com/v1/objects/a028f00e678ee5c6aef0e29656dca091b5df11c7/server.jar' '40E23F3823D6F0E3CBADC491CEDB55B8BA53F8AB516B68182DDD1536BABEB291'
    Get-VerifiedFile log4j2_17-111.xml 'https://launcher.mojang.com/v1/objects/4bb89a97a66f350bc9f73b3ca8509632682aea2e/log4j2_17-111.xml' 'C04EB15A3B6B0CC5642A439793C295172491A86DA34C176403752FAC61BAFD72'
}
