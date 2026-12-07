# MediCode 백엔드 실행 (Spring Boot 8080, 화면 포함) — Gradle Wrapper
# 화면(Thymeleaf)과 서버가 한 프로그램이라 이 창 하나만 띄우면 된다: http://localhost:8080
# 컴파일·실행은 Java Toolchain 17(build.gradle)로 하고, 없으면 Gradle이 Eclipse Temurin 17을 자동으로 받는다.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

# Gradle 자체를 띄울 JDK (17 이상). 시스템 기본 JAVA_HOME이 없으면 Program Files\Java에서 17/21을 찾는다.
if (-not $env:JAVA_HOME) {
    $jdk = Get-ChildItem -LiteralPath (Join-Path $env:ProgramFiles 'Java') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '^jdk-(17|21)' } | Sort-Object Name -Descending | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
}

# 이 PC는 3306이 MySQL, MariaDB는 3300 포트 (금융프로젝트와 같은 설정). 접속 정보는 application-local.yml
$maria = Get-Service -Name 'MariaDB' -ErrorAction SilentlyContinue
if ($maria -and $maria.Status -ne 'Running') {
    Write-Warning 'MariaDB 서비스가 꺼져 있습니다. 관리자 권한으로 "Start-Service MariaDB"를 실행해 주세요.'
}

Set-Location (Join-Path $root 'backend')
.\gradlew.bat bootRun
