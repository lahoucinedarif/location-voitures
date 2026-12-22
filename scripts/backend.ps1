param([switch]$TestData,[switch]$Stop,[switch]$Postman)
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
if ($Postman) { $TestData=$true }
$folder = if ($Postman) { "target/postman-demo" } elseif ($TestData) { "target/integration" } else { ".local-data" }
$dir = (New-Item -ItemType Directory -Path $folder -Force).FullName
$services = [ordered]@{'auth-service'=8081;'client-service'=8092;'vehicle-service'=8093;'reservation-service'=8094;'rental-service'=8095;'payment-service'=8096;'api-gateway'=8082}
if ($Postman) {
    foreach ($key in @($services.Keys)) { $services[$key]+=10000 }
}
function Stop-LocationBackend {
    foreach ($name in $services.Keys) {
        $file = Join-Path $dir "$name.pid"
        if (Test-Path $file) {
            $record = Get-Content $file -Raw | ConvertFrom-Json
            $process = Get-Process -Id $record.id -ErrorAction SilentlyContinue
            if ($process -and $process.ProcessName -eq 'java' -and $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $record.start) {
                Stop-Process -Id $process.Id -Force
                $process.WaitForExit()
            }
        }
    }
}
if ($Stop) { Stop-LocationBackend; return }
foreach ($port in $services.Values) {
    if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains $port) {
        throw "Port $port occupe. Arretez l'ancienne instance avant le lancement."
    }
}
if (!$TestData -and (Test-Path "$dir/accounts.mv.db")) {
    try { $handle=[IO.File]::Open("$dir/accounts.mv.db",'Open','Read','None'); $handle.Dispose() }
    catch { throw 'Base H2 occupee. Dans IntelliJ, selectionnez la connexion H2 puis Deactivate.' }
    if (!(Test-Path "$dir/accounts-before-roles.bak")) { Copy-Item "$dir/accounts.mv.db" "$dir/accounts-before-roles.bak" }
}
$secret=[guid]::NewGuid().ToString('N')+[guid]::NewGuid().ToString('N')
$adminFile=Join-Path $dir 'admin.txt'
if (!(Test-Path $adminFile)) {
    @('admin@ait-brayim-location.local',[guid]::NewGuid().ToString('N')) | Set-Content $adminFile -Encoding ASCII
}
$credentials=Get-Content $adminFile
if ($Postman) {
    # Keep the entire demo (including service-to-service calls) off the normal ports.
    $gateway=Get-Content api-gateway/src/main/resources/application-local.yml -Raw
    $gateway.Replace('127.0.0.1:80','127.0.0.1:180') | Set-Content "$dir/gateway.yml" -Encoding ASCII
}
try {
    foreach ($name in $services.Keys) {
        $jar=(Resolve-Path "$name/target/$name-1.0.0-SNAPSHOT.jar").Path
        $argsList=@('-Xms32m','-Xmx160m','-XX:TieredStopAtLevel=1','-XX:ActiveProcessorCount=2','-XX:+UseSerialGC','-jar',('"' + $jar + '"'),'--spring.profiles.active=local','--spring.datasource.hikari.maximum-pool-size=4')
        if ($TestData) { $argsList+='--spring.datasource.url=jdbc:h2:mem:test' }
        if ($Postman) {
            $argsList+="--server.port=$($services[$name])"
            $argsList+='--spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:18081/.well-known/jwks.json'
            if ($name -eq 'api-gateway') {
                $argsList+='--spring.config.additional-location=file:./target/postman-demo/gateway.yml'
            } else {
                foreach ($service in 'auth','client','vehicle','reservation','rental','payment') {
                    $argsList+="--$($service.ToUpperInvariant())_URL=http://127.0.0.1:$($services[$service+'-service'])"
                }
            }
        }
        $env:INTERNAL_SECRET=$secret
        if ($name -eq 'auth-service') { $env:ADMIN_EMAIL=$credentials[0]; $env:ADMIN_PASSWORD=$credentials[1] }
        $p=Start-Process java -WorkingDirectory $PWD.Path -ArgumentList $argsList -WindowStyle Hidden -RedirectStandardOutput "$dir/$name.log" -RedirectStandardError "$dir/$name.err" -PassThru
        if ($name -eq 'auth-service') { $env:ADMIN_PASSWORD=$null; $env:ADMIN_EMAIL=$null }
        @{id=$p.Id; start=$p.StartTime.ToUniversalTime().Ticks.ToString()} | ConvertTo-Json | Set-Content "$dir/$name.pid"
        Write-Host "$name : $($p.Id)"
    }
    $env:INTERNAL_SECRET=$null
    foreach ($name in $services.Keys) {
        $deadline=(Get-Date).AddMinutes(4)
        while (!(Select-String -Path "$dir/$name.log" -Pattern 'Started \w+Application in' -Quiet)) {
            $idJava=(Get-Content "$dir/$name.pid" -Raw | ConvertFrom-Json).id
            if (!(Get-Process -Id $idJava -ErrorAction SilentlyContinue) -or (Get-Date) -gt $deadline) { throw "Echec du lancement : $dir/$name.log" }
            Start-Sleep -Seconds 2
        }
    }
    Write-Host "API disponible sur http://127.0.0.1:$($services['api-gateway']) - compte initial : $adminFile"
} catch { Stop-LocationBackend; throw }
