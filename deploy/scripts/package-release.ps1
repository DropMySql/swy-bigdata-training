# 在 Windows 构建机上生成正式服务器发布包
$ErrorActionPreference = 'Stop'
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$Jar = Join-Path $Root 'swyBigdataSystem\target\swy-bigdata-system.jar'
$Html = Join-Path $Root 'deploy\nginx\html\index.html'
if (-not (Test-Path $Jar)) { throw "缺少后端 jar：$Jar，请先执行 mvn clean package -DskipTests" }
if (-not (Test-Path $Html)) { throw "缺少前端构建产物：$Html，请先执行 npm run build 并复制 dist" }

$Stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$Release = Join-Path $Root 'release'
New-Item -ItemType Directory -Force -Path $Release | Out-Null
$Out = Join-Path $Release "swybigdata-release-$Stamp.tar.gz"

Push-Location $Root
try {
  tar -czf $Out README.md docs deploy `
    swyBigdataSystem/Dockerfile `
    swyBigdataSystem/target/swy-bigdata-system.jar `
    swyBigdataSystem/src/main/resources/db `
    swyBigdataSystem/certs
} finally {
  Pop-Location
}

Write-Host "发布包已生成：$Out"
Write-Host "正式服务器执行："
Write-Host "  mkdir -p /opt/swybigdata"
Write-Host "  tar -xzf $(Split-Path $Out -Leaf) -C /opt/swybigdata"
Write-Host "  cd /opt/swybigdata/deploy"
Write-Host "  cp .env.example .env && vi .env"
Write-Host "  docker compose up -d --build"
