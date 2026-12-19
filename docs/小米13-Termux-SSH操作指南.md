# 用 Windows 连接小米 13 上的 Termux

## 第一次连接

电脑和小米 13 连到同一个局域网。以下示例假设手机已安装 Termux 和 OpenSSH，且电脑公钥已添加到手机的 `~/.ssh/authorized_keys`。初次使用先按下一节配置别名，再在 Windows PowerShell 或 Windows Terminal 输入

```powershell
ssh xiaomi13
```

看到手机终端后，输入下面几条命令确认身份、工作目录和空间。最后一条退出手机，回到 Windows。

```bash
whoami
pwd
df -h "$HOME"
exit
```

手机的 Termux 用户名以手机上运行 `whoami` 的输出为准，主目录是 `/data/data/com.termux/files/home`。这是普通应用用户，没有 root 权限。手机首次开机或重启后需先用锁屏密码解锁一次，Termux:Boot 才能读取私有目录并启动 SSH。日常连接无需插 USB 线，也不用一直打开 Termux 界面。

## Windows 端连接配置

在 PowerShell 运行 `notepad "$env:USERPROFILE\.ssh\config"`。已有可用的 `xiaomi13` 配置时直接沿用。首次配置时可添加以下内容，替换尖括号中的值和密钥路径。

```sshconfig
Host xiaomi13
    HostName <手机 WLAN 的 IPv4 地址>
    User <在 Termux 中运行 whoami 的结果>
    Port 8022
    IdentityFile ~/.ssh/xiaomi13_ed25519
    IdentitiesOnly yes
    HostKeyAlias xiaomi13
    ServerAliveInterval 30
    ServerAliveCountMax 3
```

首次连接时，在手机 Termux 运行 `ssh-keygen -lf "$PREFIX/etc/ssh/ssh_host_ed25519_key.pub"`，核对电脑提示的 Ed25519 指纹再接受。主机公钥会按 `HostKeyAlias` 保存在 `known_hosts` 中。若要增加另一台电脑，在那台电脑上生成独立密钥，把新公钥追加到手机的 `authorized_keys`，原私钥无需复制。

下面两条命令可在 PowerShell 查看生效的连接参数并直接运行一条手机命令。

```powershell
ssh -G xiaomi13 | Select-String '^(hostname|user|port|identityfile) '
ssh xiaomi13 'whoami; uptime'
```

## 在 Windows 与手机之间传文件

在 Windows 项目目录运行以下示例。第一条上传项目说明，第二条把手机里的文件下载为另一个名字。

```powershell
scp .\README.md xiaomi13:~/README.md
scp xiaomi13:~/README.md .\README-from-phone.md
```

也可用 `sftp xiaomi13` 交互式传输。在 SFTP 中用 `ls` 查看手机目录、`put` 上传、`get` 下载、`bye` 退出。SSH 登录后看到的是 Termux 自己的文件，极氪签到应用的 Token 和执行日志保存在另一个应用的私有目录里。

## 开机启动的工作方式

测试环境使用 Termux 0.118.3 和 Termux:Boot 0.8.1，两者使用相同的签名。安装后先打开一次 Boot，允许自启动、加入系统电池优化白名单，并在小米「应用信息 → 省电策略」中给两者设为「无限制」。以下说明适用于已在手机上配置启动脚本的环境。

1. 首次解锁后，Termux:Boot 执行 `~/.termux/boot/10-sshd`。
2. 脚本调用 `termux-wake-lock` 保持 CPU 可运行，检查现有 SSH 服务，避免重复启动。
3. 脚本运行 `sshd -t` 验证配置，然后启动 `sshd`。启动记录和连接记录分别写入 `~/.ssh/boot.log` 和 `~/.ssh/sshd.log`。

保持唤醒会增加耗电。需要暂时释放时可在 Termux 执行 `termux-wake-unlock`，需要恢复时执行 `termux-wake-lock`。签到应用使用自己的 Android 闹钟，不依赖 SSH。

## 查看或恢复服务

小米的「一键清理」或上滑划掉 Termux 可能会同时结束 SSH 服务。建议在最近任务里锁定 Termux 和 Tailscale。若 Tailscale 仍在线，但 SSH 提示 `Connection refused`，先在手机上打开 Termux，新建一个本地终端，再从电脑重试。

这台手机的 `~/.bashrc` 已加入下面的恢复逻辑。它只在本地交互式 Bash 中调用上面的启动脚本，已有服务会直接复用。其他设备如需同样的行为，先确认启动脚本存在、可执行且会检查重复启动，再把这段内容追加到 `~/.bashrc`。

```bash
if [[ $- == *i* && -z ${SSH_CONNECTION:-} && -x "$HOME/.termux/boot/10-sshd" ]]; then
    sh "$HOME/.termux/boot/10-sshd" </dev/null
fi
```

下面的命令在手机 Termux 中执行，也可以在已经连上的 SSH 会话里运行。

```bash
# 检查 OpenSSH 配置。正常时第一条没有输出
sshd -t
sshd -T | grep -iE '^(port |addressfamily|passwordauthentication|authenticationmethods)'
cat "$PREFIX/etc/ssh/sshd_config.d/10-local.conf"

# 查看启动脚本、最近的启动情况和连接记录
cat ~/.termux/boot/10-sshd
tail -n 12 ~/.ssh/boot.log
tail -n 12 ~/.ssh/sshd.log

# 服务未运行时重新启动。已运行时会记录 sshd already running
sh ~/.termux/boot/10-sshd
```

## 常见问题

**手机换了 IP**　先在手机 WLAN 中查看当前网络的 IPv4 地址。用 PowerShell 执行 `notepad "$env:USERPROFILE\.ssh\config"`，只修改 `Host xiaomi13` 下面的 `HostName`。也可以在家用路由器里给这部手机做 DHCP 地址保留。

**连接超时**　确认两台设备在能互访的网络上。PowerShell 执行 `Test-NetConnection (Read-Host '手机 WLAN 地址') -Port 8022`。若端口能通但 SSH 长时间没有响应，打开 Termux 后重试，并检查 Termux 和 Termux:Boot 的省电策略是否都是「无限制」。若端口不通，在手机执行上面的启动脚本，检查启动日志。电脑可用 `ssh -v xiaomi13` 查看连接过程。

**提示 publickey**　确认电脑上专用私钥还在，手机的 `~/.ssh/authorized_keys` 中仍有对应公钥。手机执行 `chmod 700 ~/.ssh` 和 `chmod 600 ~/.ssh/authorized_keys` 可恢复文件权限。

本机已实测重启后首次解锁自动启动、Windows 密钥登录和熄屏后重新连接。

## 离开家后通过 Tailscale 连接

[Tailscale Personal](https://tailscale.com/pricing) 可免费用于个人设备。电脑和手机各自接入互联网，登录同一个个人网络，电脑就能通过手机的 Tailscale 地址访问原来的 Termux SSH 服务。无需购买云服务器、申请公网 IP 或在路由器上转发端口。仍使用前面配置的 SSH 密钥和 8022 端口。

1. Windows 的 Tailscale 托盘菜单选择 Log in，在浏览器完成个人账号登录并确认设备。已连接时可以跳过。
2. 小米上打开 Tailscale，允许 Android 的 VPN 连接请求，用同一账号登录，确认显示 Connected。保持允许传入连接。日常使用不需要选择出口节点。
3. 在 PowerShell 运行 `tailscale status`，记下小米 13 的专用 IPv4 地址。在 Windows 的 `~/.ssh/config` 中复制已有的 `Host xiaomi13` 配置段，把新段的别名改为 `Host xiaomi13-remote`，将新段的 `HostName` 换成手机的 Tailscale 地址。两段共用已经核对的 `HostKeyAlias`、用户名、密钥和 8022 端口。在新段加上 `StrictHostKeyChecking yes`，保留原来的局域网配置。

两端都连上 Tailscale 后，在电脑的 PowerShell 中执行

```powershell
ssh xiaomi13-remote
```

如果只想测试登录并查看连接两端的地址，可以执行

```powershell
ssh -o BatchMode=yes xiaomi13-remote 'whoami; uptime; printenv SSH_CONNECTION'
```

最后一行依次显示电脑的专用地址、客户端端口、手机的专用地址和服务端端口。两端都显示 Tailscale 地址说明 SSH 使用了虚拟网络。要验证不同物理网络下也能连通，还需按下文的方法切换移动数据。

也可以在项目根目录运行下面的脚本。它会选取网络里唯一的 Android 设备，并校验已保存的小米 SSH 主机公钥。如果有多台 Android 设备，请加上 `-PhoneIP` 指定地址。

```powershell
.\docs\连接小米13.ps1 -CheckOnly
.\docs\连接小米13.ps1
```

也可以手动连接。找到小米对应的 Android 设备，第一列是它的专用 IPv4 地址，通常以 `100.` 开头。不要填电脑自己的地址。

```powershell
tailscale status
$phoneIP = Read-Host '输入小米的 Tailscale IPv4 地址'
tailscale ping --c 3 $phoneIP
ssh -o "HostName=$phoneIP" xiaomi13
```

这条 SSH 命令只为本次连接替换目标地址，仍会核对之前保存的手机主机公钥。家里 Wi-Fi 下的 `ssh xiaomi13` 也可以继续使用。

**出门前验证**　电脑保持连接家中 Wi-Fi，让小米改用移动数据，或连接另一部手机用移动数据提供的热点。确认 Tailscale 仍在线，再运行上面的登录测试。也可以让小米留在家中 Wi-Fi，电脑改连移动热点。若 `tailscale ping` 显示 `via DERP`，说明本次探测经过中继。以 SSH 能成功返回用户名和连接地址作为登录成功的依据。测试结束后再切回原网络。

**无法连接时**　先检查两端的 Tailscale 是否在线并属于同一网络。安卓上的其他 VPN 应用可能会断开 Tailscale。若能 ping 通专用地址但 SSH 失败，检查 Termux 的启动日志、手机端是否允许传入连接，以及电脑是否仍在用正确的 SSH 密钥。手机重启后要先解锁一次。

参考 [Android 安装说明](https://tailscale.com/docs/install/android) 和 [通过 Tailscale 访问已有 SSH 服务](https://tailscale.com/docs/reference/ssh-over-tailscale)。
