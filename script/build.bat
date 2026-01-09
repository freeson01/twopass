@echo off
setlocal enabledelayedexpansion

REM 스크립트 디렉토리에서 상위 디렉토리로 이동
cd /d "%~dp0.."

REM pom.xml 파일 존재 확인
if not exist "pom.xml" (
    echo pom.xml 파일을 찾을 수 없습니다. 현재 디렉토리: %CD%
    exit /b 1
)

REM pom.xml에서 현재 버전 추출 및 업데이트 (PowerShell 사용)
powershell -NoProfile -ExecutionPolicy Bypass -Command "$filePath = (Resolve-Path pom.xml).Path; $content = Get-Content $filePath -Raw -Encoding UTF8; $match = [regex]::Match($content, '<revision>([^<]+)</revision>'); if ($match.Success) { $currentVersion = $match.Groups[1].Value.Trim(); Write-Host '현재 버전:' $currentVersion; $parts = $currentVersion -split '\.'; $major = $parts[0]; $minor = $parts[1]; $patch = if ($parts.Length -gt 2) { [int]$parts[2] } else { 0 }; $patch++; $newVersion = $major + '.' + $minor + '.' + $patch; Write-Host '새 버전:' $newVersion; $content = $content -replace ([regex]::Escape('<revision>' + $currentVersion + '</revision>')), ('<revision>' + $newVersion + '</revision>'); [System.IO.File]::WriteAllText($filePath, $content, [System.Text.UTF8Encoding]::new($false)); Write-Host ('버전이 ' + $newVersion + '으로 업데이트되었습니다.'); exit 0 } else { Write-Host '버전을 찾을 수 없습니다.'; exit 1 }"

echo 버전이 !NEW_VERSION!으로 업데이트되었습니다.

REM 빌드 실행
mvn -s .mvn/settings.xml clean package -DskipTests