$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Instale y abra Docker Desktop con contenedores Linux antes de iniciar.' }
    if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) { throw 'Detenga el aplicativo anterior con Ctrl+C.' }
    $secretos = Join-Path $PSScriptRoot '.env.whatsapp'
    if (-not (Test-Path $secretos)) {
        @("EVOLUTION_KEY=$([guid]::NewGuid().ToString('N'))","EVOLUTION_DB_PASSWORD=$([guid]::NewGuid().ToString('N'))") | Set-Content -Encoding ascii $secretos
    }
    $cfg = ConvertFrom-StringData (Get-Content $secretos -Raw)
    $env:EVOLUTION_KEY = $cfg.EVOLUTION_KEY
    $env:EVOLUTION_DB_PASSWORD = $cfg.EVOLUTION_DB_PASSWORD
    $env:EVOLUTION_INSTANCE = 'mardique'
    $env:EVOLUTION_URL = 'http://127.0.0.1:8085'
    docker compose --env-file $secretos -f compose-whatsapp.yml up -d
    if ($LASTEXITCODE) { throw 'Docker no pudo levantar Evolution.' }
    $headers = @{apikey=$env:EVOLUTION_KEY}
    $listo = $false
    for ($i=0;$i -lt 60;$i++) {
        try { $instances = Invoke-RestMethod "$env:EVOLUTION_URL/instance/fetchInstances" -Headers $headers -TimeoutSec 3; $listo=$true; break }
        catch { Start-Sleep 2 }
    }
    if (-not $listo) { throw 'Evolution no responde. Revise docker compose -f compose-whatsapp.yml logs evolution.' }
    if (-not ($instances | Where-Object name -eq 'mardique')) {
        Invoke-RestMethod "$env:EVOLUTION_URL/instance/create" -Headers $headers -Method Post -ContentType application/json -Body '{"instanceName":"mardique","integration":"WHATSAPP-BAILEYS"}' | Out-Null
    }
    $qr = Join-Path $env:TEMP 'mardique-vincular.png'
    try {
        while ((Invoke-RestMethod "$env:EVOLUTION_URL/instance/connectionState/mardique" -Headers $headers).instance.state -ne 'open') {
            $datos = Invoke-RestMethod "$env:EVOLUTION_URL/instance/connect/mardique" -Headers $headers
            if ($datos.base64) {
                [IO.File]::WriteAllBytes($qr,[Convert]::FromBase64String(($datos.base64 -split ',')[-1]))
                Invoke-Item $qr
                Read-Host 'En WhatsApp abra Dispositivos vinculados, escanee el QR y pulse Enter aqui' | Out-Null
            } else { Start-Sleep 2 }
        }
    } finally { if (Test-Path $qr) { Remove-Item -LiteralPath $qr } }
    & java -jar '.\target\programacion-whatsapp-turnos.jar' '--spring.profiles.include=whatsapp'
} finally { Pop-Location }
