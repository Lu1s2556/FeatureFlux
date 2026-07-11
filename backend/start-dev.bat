@echo off
setlocal enabledelayedexpansion
title FeatureFlux Dev Launcher

echo ===================================================
echo   FeatureFlux - Lanzador de Entorno de Desarrollo
echo ===================================================
echo.

:: 1. Comprobar si Docker está corriendo
echo [*] Comprobando el estado de Docker...
docker info >nul 2>&1
if %errorlevel% neq 0 (
    echo [!] Docker no esta ejecutandose. Iniciando Docker Desktop...
    
    :: Ruta por defecto de Docker Desktop
    set "DOCKER_PATH=C:\Program Files\Docker\Docker\Docker Desktop.exe"
    
    if exist "!DOCKER_PATH!" (
        :: Iniciar Docker Desktop de forma asíncrona
        start "" "!DOCKER_PATH!"
        echo [*] Esperando a que el motor de Docker este listo...
        
        :: Bucle de espera
        :WAIT_DOCKER
        timeout /t 3 /nobreak >nul
        docker info >nul 2>&1
        if !errorlevel! neq 0 (
            echo     Aun esperando a Docker...
            goto WAIT_DOCKER
        )
        echo [OK] Docker esta activo y listo.
    ) else (
        echo [ERROR] No se encontro Docker Desktop en la ruta: !DOCKER_PATH!
        echo Por favor, inicia Docker manualmente.
        pause
        exit /b 1
    )
) else (
    echo [OK] Docker ya se esta ejecutando.
)
echo.

:: 2. Asegurar el contenedor de PostgreSQL
echo [*] Buscando contenedor PostgreSQL (featureflux-db)...
docker ps -a --format "{{.Names}}" | findstr "featureflux-db" >nul
if %errorlevel% neq 0 (
    echo [!] El contenedor 'featureflux-db' no existe. Creandolo...
    docker run --name featureflux-db -e POSTGRES_DB=featureflux -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres -p 5432:5432 -d postgres:alpine 2>nul
    if !errorlevel! neq 0 (
        echo [ERROR] No se pudo crear el contenedor de PostgreSQL.
        pause
        exit /b 1
    )
    echo [OK] Contenedor PostgreSQL creado e iniciado.
) else (
    :: El contenedor existe, comprobar si esta corriendo
    docker ps --format "{{.Names}}" | findstr "featureflux-db" >nul
    if !errorlevel! neq 0 (
        echo [!] El contenedor 'featureflux-db' esta detenido. Iniciandolo...
        docker start featureflux-db 2>nul
        if !errorlevel! neq 0 (
            echo [ERROR] No se pudo iniciar el contenedor 'featureflux-db'.
            pause
            exit /b 1
        )
        echo [OK] Contenedor PostgreSQL iniciado.
    ) else (
        echo [OK] El contenedor PostgreSQL ya esta corriendo.
    )
)
echo.
:: Esperar a que PostgreSQL acepte conexiones
echo [*] Esperando a que PostgreSQL este listo...
timeout /t 3 /nobreak >nul
echo [OK] Continuando...

:: 3. Compilar y Ejecutar Spring Boot
echo [*] Iniciando servidor Spring Boot en el puerto 9091...
echo.
call mvnw.cmd spring-boot:run
if %errorlevel% neq 0 (
    echo [ERROR] La aplicacion Spring Boot termino con errores.
    pause
)
