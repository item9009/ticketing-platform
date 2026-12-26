<#
락 방식 비교 측정 자동화 (#44). 방식마다 서버를 새로 띄우고, 같은 k6 시나리오를 여러 번 돌려 중앙값을 낸다.

  사전 조건: docker compose up -d (MySQL), 8080 포트가 비어 있을 것
  참고:      optimistic·redis 방식은 #44에서 코드를 지웠다. 네 방식 비교는 태그 lock-comparison에서 한다 (docs/load-test.md).
  환경 변수: ADMIN_EMAIL, ADMIN_PASSWORD (서버에 만들 관리자 계정이자 k6가 로그인할 계정)
  실행 예:   .\k6\compare.ps1                       # 2가지 방식 x 2가지 시나리오 x 3회
             .\k6\compare.ps1 -Strategies pessimistic -Runs 1

  결과: k6\results\<시각>\ 에 실행별 원본(.txt)과 summary.md (이 폴더는 git에 올리지 않는다)
#>
param(
    [string[]]$Strategies = @('none', 'pessimistic'),
    [string[]]$Scenarios = @('hot-seat', 'spread'),
    [int]$Runs = 3,
    [int]$PoolSize = 10,
    [int]$Vus = 50,
    [int]$SpreadSeats = 4000,
    [int]$HotRounds = 20
)

$ErrorActionPreference = 'Continue'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$root = Split-Path -Parent $PSScriptRoot
$k6Dir = Join-Path $root 'k6'
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$outDir = Join-Path $k6Dir "results\$stamp"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

if (-not $env:ADMIN_EMAIL -or -not $env:ADMIN_PASSWORD) { throw 'ADMIN_EMAIL, ADMIN_PASSWORD 환경 변수가 필요합니다.' }
if (-not $env:JWT_SECRET) { $env:JWT_SECRET = 'local-dev-only-jwt-secret-do-not-use-in-production' } # build.gradle의 개발용 키와 같다

Write-Host "== 빌드 (bootJar)"
Push-Location $root
& .\gradlew.bat bootJar -q
Pop-Location
$jar = Get-ChildItem (Join-Path $root 'build\libs') -Filter '*.jar' | Where-Object { $_.Name -notlike '*-plain.jar' } | Select-Object -First 1
if (-not $jar) { throw 'bootJar 결과를 찾지 못했습니다.' }

function Wait-Health {
    for ($i = 0; $i -lt 60; $i++) {
        try { if ((Invoke-RestMethod 'http://localhost:8080/actuator/health' -TimeoutSec 2).status -eq 'UP') { return } } catch { }
        Start-Sleep -Seconds 2
    }
    throw '서버가 시작되지 않았습니다.'
}

function Invoke-K6([string]$scenario, [hashtable]$extra) {
    $envArgs = @('-e', 'BASE_URL=http://host.docker.internal:8080', '-e', "ADMIN_EMAIL=$env:ADMIN_EMAIL",
        '-e', "ADMIN_PASSWORD=$env:ADMIN_PASSWORD", '-e', "VUS=$Vus")
    foreach ($key in $extra.Keys) { $envArgs += @('-e', "$key=$($extra[$key])") }
    & docker run --rm -v "${k6Dir}:/scripts" @envArgs grafana/k6 run --quiet "/scripts/$scenario.js" 2>$null
}

function Clear-K6Data {
    Get-Content (Join-Path $k6Dir 'cleanup.sql') -Raw -Encoding UTF8 | & docker exec -i ticketing-mysql mysql -uticketing -pticketing ticketing 2>$null
}

# Prometheus가 떠 있으면 직전 $seconds초(= 그 k6 실행 시간)의 커넥션 풀 최대값을 읽는다 (없으면 '-')
function Get-PoolMax([string]$metric, [int]$seconds) {
    try {
        $r = Invoke-RestMethod -Uri 'http://localhost:9090/api/v1/query' -Body @{ query = "max_over_time($metric[${seconds}s])" } -TimeoutSec 3
        return [double]$r.data.result[0].value[1]
    } catch { return $null }
}

function Parse-Result([string[]]$lines) {
    $r = @{}
    foreach ($line in $lines) {
        if ($line -match 'SEAT_BUSY') {
            $n = [regex]::Matches($line, '\d+') | ForEach-Object { [int]$_.Value }
            $r.total = $n[0]; $r.ok = $n[1]; $r.already = $n[2]; $r.busy = $n[3]; $r.limit = $n[4]; $r.other = $n[5]
        } elseif ($line -match '^TPS:') {
            $r.tps = [double]([regex]::Match($line, '\d+\.\d+')).Value
        } elseif ($line -match 'p95') {
            $d = [regex]::Matches($line, '\d+\.\d+') | ForEach-Object { [double]$_.Value }
            $r.avg = $d[0]; $r.p95 = $d[1]; $r.max = $d[2]
        } elseif ($line -match '%$') {
            $r.fail = [double]([regex]::Match($line, '[\d.]+(?=%)')).Value
        } elseif ($line -match 'RESERVED') {
            $n = [regex]::Matches($line, '\d+') | ForEach-Object { [int]$_.Value }
            $r.reserved = $n[1]; $r.dup = [Math]::Max(0, $n[0] - $n[1])
        }
    }
    return $r
}

function Median($values) {
    $v = @($values | Where-Object { $_ -ne $null } | Sort-Object)
    if ($v.Count -eq 0) { return $null }
    $mid = [int][Math]::Floor($v.Count / 2)
    if ($v.Count % 2 -eq 1) { return $v[$mid] } else { return ($v[$mid - 1] + $v[$mid]) / 2 }
}

$all = @{}   # "<scenario>|<strategy>" -> 실행별 결과 목록
foreach ($strategy in $Strategies) {
    Write-Host "`n===== 방식: $strategy (풀 ${PoolSize}) ====="
    $env:RESERVATION_LOCK_STRATEGY = $strategy
    $env:SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE = "$PoolSize"
    $env:LOGGING_LEVEL_ORG_HIBERNATE_SQL = 'info'
    $app = Start-Process -FilePath 'java' -ArgumentList @('-Duser.timezone=Asia/Seoul', '-jar', $jar.FullName) -PassThru -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $outDir "app-$strategy.log") -RedirectStandardError (Join-Path $outDir "app-$strategy.err.log")
    try {
        Wait-Health
        Write-Host '  워밍업 (결과는 버린다)'
        Invoke-K6 'spread' @{ SEATS = 800 } | Out-Null
        Clear-K6Data
        foreach ($scenario in $Scenarios) {
            for ($run = 1; $run -le $Runs; $run++) {
                $extra = if ($scenario -eq 'spread') { @{ SEATS = $SpreadSeats } } else { @{ ROUNDS = $HotRounds } }
                $watch = [System.Diagnostics.Stopwatch]::StartNew()
                $lines = @(Invoke-K6 $scenario $extra)
                $seconds = [int][Math]::Ceiling($watch.Elapsed.TotalSeconds) # 여유를 더하면 직전 실행(워밍업)의 끝부분이 섞인다
                $lines | Out-File -Encoding utf8 (Join-Path $outDir "$strategy-$scenario-$run.txt")
                $result = Parse-Result $lines
                $result.activeMax = Get-PoolMax 'hikaricp_connections_active' $seconds
                $result.pendingMax = Get-PoolMax 'hikaricp_connections_pending' $seconds
                $key = "$scenario|$strategy"
                if (-not $all.ContainsKey($key)) { $all[$key] = @() }
                $all[$key] += , $result
                Write-Host ("  {0} #{1}: ok={2} dup={3} busy={4} tps={5} p95={6} pending={7}" -f $scenario, $run, $result.ok, $result.dup, $result.busy, $result.tps, $result.p95, $result.pendingMax)
                Clear-K6Data
            }
        }
    } finally {
        if ($app -and -not $app.HasExited) { Stop-Process -Id $app.Id -Force }
        Start-Sleep -Seconds 3
    }
}

# 요약표 (중앙값, 중복 건수는 합계)
$md = @("# 락 방식 비교 ($stamp, 풀 ${PoolSize}, 동시 ${Vus}명, 방식당 ${Runs}회 중앙값)", '')
foreach ($scenario in $Scenarios) {
    $md += "## $scenario"
    $md += ''
    $md += '| 방식 | 성공 | 중복(합) | 이미 예약됨 | SEAT_BUSY | 기타 | 예상 밖 실패율(%) | TPS | p95(ms) | 평균(ms) | 풀 active 최대 | 풀 pending 최대 |'
    $md += '|---|---|---|---|---|---|---|---|---|---|---|---|'
    foreach ($strategy in $Strategies) {
        $cells = $all["$scenario|$strategy"]
        if (-not $cells) { continue }
        $f = { param($name) $m = Median ($cells | ForEach-Object { $_[$name] }); if ($m -eq $null) { '-' } else { [Math]::Round($m, 1) } }
        $dupSum = ($cells | ForEach-Object { $_.dup } | Measure-Object -Sum).Sum
        $md += "| $strategy | $(& $f 'ok') | $dupSum | $(& $f 'already') | $(& $f 'busy') | $(& $f 'other') | $(& $f 'fail') | $(& $f 'tps') | $(& $f 'p95') | $(& $f 'avg') | $(& $f 'activeMax') | $(& $f 'pendingMax') |"
    }
    $md += ''
}
$md | Out-File -Encoding utf8 (Join-Path $outDir 'summary.md')
Write-Host "`n$($md -join "`n")"
Write-Host "원본: $outDir"
