<#
.SYNOPSIS
  Cluster PostgreSQL 18 TEMPORAL y AISLADO para pruebas de concurrencia de polleria-integral.

.DESCRIPTION
  - Nunca usa la base de desarrollo: puerto fijo 55432 (el de desarrollo es 5432), base 'polleria_test'.
  - Autenticacion 'trust' solo en 127.0.0.1: no se solicita ni se guarda ninguna contrasena.
  - Directorio de datos: %TEMP%\polleria_pg_aislado. Solo se crea si NO existe, y solo se borra si
    contiene la marca '.polleria-pg-aislado' creada por este mismo script.
  - No ejecuta V1/V2 ni Flyway. El esquema lo crea Hibernate (create-drop) desde las pruebas, solo aqui.

.EXAMPLE
  .\scripts\pg-aislado.ps1 iniciar     # crea (si hace falta) e inicia el cluster
  .\scripts\pg-aislado.ps1 estado
  .\scripts\pg-aislado.ps1 detener
  .\scripts\pg-aislado.ps1 destruir    # detiene y elimina el directorio temporal
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidateSet('iniciar', 'detener', 'destruir', 'estado')]
    [string]$Accion
)

$ErrorActionPreference = 'Stop'

$Puerto  = 55432
$Usuario = 'polleria_test'
$Base    = 'polleria_test'
$Bin     = 'C:\Program Files\PostgreSQL\18\bin'
$Dir     = Join-Path $env:TEMP 'polleria_pg_aislado'
$Marca   = Join-Path $Dir '.polleria-pg-aislado'
$Log     = Join-Path $env:TEMP 'polleria_pg_aislado.log'

if ($Puerto -eq 5432) { throw 'Proteccion: el puerto 5432 es el de desarrollo y no puede usarse.' }
foreach ($exe in 'initdb.exe', 'pg_ctl.exe', 'psql.exe') {
    if (-not (Test-Path (Join-Path $Bin $exe))) { throw "No se encontro $exe en $Bin" }
}

function Test-ClusterNuestro {
    # $true si el directorio existe, tiene nuestra marca y pg_ctl lo reporta en ejecucion
    if (-not (Test-Path $Marca)) { return $false }
    & (Join-Path $Bin 'pg_ctl.exe') status -D $Dir *> $null
    return ($LASTEXITCODE -eq 0)
}

function Write-Url {
    Write-Host ''
    Write-Host 'Cluster aislado listo. Para ejecutar las pruebas de concurrencia:'
    Write-Host "  `$env:TEST_PG_URL = 'jdbc:postgresql://127.0.0.1:$Puerto/$Base'"
    Write-Host "  `$env:TEST_PG_USER = '$Usuario'"
    Write-Host '  .\mvnw.cmd test -Dtest=Fase4ConcurrenciaPostgresTest'
}

switch ($Accion) {
    'estado' {
        $enUso = [bool](Get-NetTCPConnection -LocalPort $Puerto -State Listen -ErrorAction SilentlyContinue)
        Write-Host "Directorio: $Dir (existe: $(Test-Path $Dir), marca nuestra: $(Test-Path $Marca))"
        Write-Host "Puerto ${Puerto} escuchando: $enUso"
        Write-Host "Cluster nuestro en ejecucion: $(Test-ClusterNuestro)"
    }

    'iniciar' {
        $enUso = [bool](Get-NetTCPConnection -LocalPort $Puerto -State Listen -ErrorAction SilentlyContinue)
        if (Test-ClusterNuestro) {
            Write-Host 'El cluster aislado ya esta en ejecucion.'
            Write-Url
            return
        }
        if ($enUso) { throw "El puerto $Puerto esta ocupado por otro proceso. Abortando sin tocar nada." }

        if (Test-Path $Dir) {
            if (-not (Test-Path $Marca)) {
                throw "El directorio $Dir existe y NO tiene la marca de este script. Abortando para no tocar datos ajenos."
            }
            Write-Host 'Reutilizando el directorio temporal existente (tiene nuestra marca).'
        }
        else {
            Write-Host "Inicializando cluster en $Dir ..."
            & (Join-Path $Bin 'initdb.exe') -D $Dir -U $Usuario --auth=trust -E UTF8 --no-locale
            if ($LASTEXITCODE -ne 0) { throw "initdb fallo (codigo $LASTEXITCODE)" }
            Set-Content -Path $Marca -Value "Creado por scripts/pg-aislado.ps1 el $(Get-Date -Format s)" -Encoding ASCII
        }

        # Ajustes solo para este cluster descartable (rapidez y deteccion de deadlocks mas agil)
        $opciones = "-p $Puerto -c listen_addresses=127.0.0.1 -c fsync=off -c synchronous_commit=off -c deadlock_timeout=200ms -c max_connections=100"
        # Se arranca vía WMI (Win32_Process.Create): el servidor queda fuera del arbol de procesos y de las
        # tuberias del llamador. Con 'pg_ctl start' directo (o Start-Process) el comando que invoca este
        # script no termina nunca, y al cancelarlo se cae tambien el servidor.
        $pgctl = Join-Path $Bin 'pg_ctl.exe'
        $lineaComando = "`"$pgctl`" start -D `"$Dir`" -l `"$Log`" -o `"$opciones`""
        $r = Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{ CommandLine = $lineaComando }
        if ($r.ReturnValue -ne 0) { throw "No se pudo lanzar pg_ctl (WMI codigo $($r.ReturnValue))" }

        $psql = Join-Path $Bin 'psql.exe'
        $listo = $false
        for ($i = 0; $i -lt 60 -and -not $listo; $i++) {
            Start-Sleep -Milliseconds 500
            & $psql -h 127.0.0.1 -p $Puerto -U $Usuario -d postgres -tAc 'SELECT 1' *> $null
            $listo = ($LASTEXITCODE -eq 0)
        }
        if (-not $listo) { throw "El cluster no acepto conexiones en 30 s. Revise $Log" }

        $existe = & $psql -h 127.0.0.1 -p $Puerto -U $Usuario -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$Base'"
        if (-not $existe) {
            & $psql -h 127.0.0.1 -p $Puerto -U $Usuario -d postgres -v ON_ERROR_STOP=1 -c "CREATE DATABASE $Base"
            if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la base de pruebas.' }
        }
        $version = & $psql -h 127.0.0.1 -p $Puerto -U $Usuario -d $Base -tAc 'SHOW server_version'
        Write-Host "PostgreSQL aislado en 127.0.0.1:$Puerto (version $($version.Trim()))"
        Write-Url
    }

    'detener' {
        if (Test-ClusterNuestro) {
            & (Join-Path $Bin 'pg_ctl.exe') stop -D $Dir -m fast -w
        }
        else {
            Write-Host 'No hay un cluster aislado propio en ejecucion.'
        }
    }

    'destruir' {
        if (Test-ClusterNuestro) {
            & (Join-Path $Bin 'pg_ctl.exe') stop -D $Dir -m fast -w
        }
        if (Test-Path $Dir) {
            if (-not (Test-Path $Marca)) {
                throw "El directorio $Dir no tiene la marca de este script. No se elimina."
            }
            Remove-Item -Path $Dir -Recurse -Force
            Write-Host "Directorio temporal eliminado: $Dir"
        }
        if (Test-Path $Log) { Remove-Item $Log -Force }
    }
}
