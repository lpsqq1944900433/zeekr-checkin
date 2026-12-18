[CmdletBinding()]
param(
    [string]$PhoneIP,
    [switch]$CheckOnly
)

$ErrorActionPreference = 'Stop'
$ts = Join-Path $env:ProgramFiles 'Tailscale\tailscale.exe'
if (-not (Test-Path -LiteralPath $ts)) { throw '请先安装 Windows 版 Tailscale。' }
$state = & $ts status --json | ConvertFrom-Json
if ($state.BackendState -ne 'Running') { throw '请先在电脑 Tailscale 中登录并连接。' }
$android = @($state.Peer.PSObject.Properties.Value | Where-Object { $_.OS -eq 'android' })
$addresses = @($android | ForEach-Object { $_.TailscaleIPs } | Where-Object { $_ -match '^100\.\d+\.\d+\.\d+$' })
if (!$PhoneIP -and $addresses.Count -eq 1) { $PhoneIP = $addresses[0] }
if (!$PhoneIP -or $PhoneIP -notin $addresses) {
    $android | Select-Object HostName, TailscaleIPs, Online | Format-Table | Out-Host
    throw '请确认手机已登录同一网络。若有多台 Android 设备，用 -PhoneIP 参数指定小米的 Tailscale IPv4 地址。'
}
# 沿用本机 xiaomi13 的端口、登录密钥和预先核对过的主机密钥。
$options = @('-o', "HostName=$PhoneIP", '-o', 'StrictHostKeyChecking=yes', '-o', 'BatchMode=yes', 'xiaomi13')
if ($CheckOnly) {
    & ssh @options 'whoami; uptime'
} else {
    & ssh @options
}
if ($LASTEXITCODE -ne 0) { throw 'SSH 连接失败。请检查手机网络、Tailscale 入站连接和 Termux 的 sshd。' }
