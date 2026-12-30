<div align="center">

<img alt="ZeroTier for Magisk Icon" src="https://github.com/eventlOwOp/zerotier-magisk/blob/master/images/icon.png" width="128" />

# ZeroTier for Magisk

[中文 | [English](https://github.com/eventlOwOp/zerotier-magisk/blob/master/README.md)]

</div>

**将 ZeroTier 保持后台运行**

**不与其他 Android VPN 应用程序冲突**

**使用 Android App 进行控制**

**支持自建 Planet**

## 运行要求

1. 使用 NDK 编译的版本，支持 api 28 (Android 9.0) 及以上的设备

2. 使用 GCC 编译的版本，静态链接到 Linux Syscall，兼容性未知

均支持自建 planet；GCC AArch64 有支持 SSO (zeroidc) 的版本

AArch64 版本支持 ARMv8-A 及以上；Arm 版本均对 ARMv7-A 进行编译 (`-march=armv7-a`)

## 安装

1. 从 Release 处下载 magisk 模块压缩包，并安装
2. 从 Release 处下载控制器的 apk 安装包，并安装
3. 重启
4. 打开控制器 App，输入 16 位 network id 并加入
5. 享用 😋

## 使用

### 自建 Planet

将 `/data/adb/zerotier/home/planet` 替换为自己的 planet 文件即可

### 实验性：热点 ↔ ZeroTier 网对网（默认关闭）

需要同时安装带 `lan.sh` 的新模块与新版控制器。打开 App 的“网对网”页，明确选择现有 ZeroTier 接口（`zt*`）和带 IPv4 地址的热点接口，阅读确认提示后手动开启。默认关闭，不会凭热点名称自动启用，也不依赖某个手机厂商的接口命名。

此功能只在选定的两个接口之间添加 IPv4 NAT 与转发。需要系统已开启 IPv4 转发；不修改全局 sysctl、VPN 路由策略或其他应用的防火墙规则。IPv6、真正通过热点转发后的上网、不同 ROM 的热点钩子/休眠行为尚未实机验证。出现失败或状态不明时，不要假定已关闭。

关闭时仅移除本功能创建的 `ZTLAN_NAT`、`ZTLAN_FWD` 链及其跳转并停止监测。接口暂时消失时不会保留转发规则；接口恢复后根据已启用的配置重新添加。开启后重启会恢复；更新模块时默认停用实验功能，需再次明确开启。卸载会先尝试清理，无法确认清理时保留恢复脚本以便再次清理。

### 控制器 App

无需 root 授权

| 功能             | 支持状态 |
| :--------------- | :------- |
| 查看运行状态     | ✅       |
| 启动停止重启     | ✅       |
| 加入离开 network | ✅       |
| 加入离开 planet  | ❎       |

<div>
<img alt="ZeroTier for Magisk Icon" src="https://github.com/eventlOwOp/zerotier-magisk/blob/master/images/app_home.jpg" width="192" />
<img alt="ZeroTier for Magisk Icon" src="https://github.com/eventlOwOp/zerotier-magisk/blob/master/images/app_network.jpg" width="192" />
</div>

### 命令行

查看运行状态，或者启动重启停止，使用 `zerotier.sh`

`Usage: zerotier.sh {start|stop|restart|status}`

ZeroTierOne 支持的所有命令行操作：使用 `zerotier-cli / zerotier-idtool`

（`zerotier-one` 并未导出到 `/system/bin`）

## 目录结构

```
/data/adb/zerotier
├── home                                    # zerotier-one home directory
│   ├── authtoken.secret                    # zerotier-one http interface authtoken
│   ├── zerotier-one.pid                    # zerotier-one pid
│   ├── zerotier-one.port                   # zerotier-one port
│   └── ...
├── lib                                     # only in NDK compiled module
│   └── libc++_shared.so                    # NDK dynamic library
├── run
│   ├── daemon.log                          # service.sh log
│   ├── pipe                                # named pipe to interact with service.sh
│   ├── zerotier.log                        # zerotier-one log
│   └── ...
├── zerotier-cli -> zerotier-one            # zerotier-one command line interface
├── zerotier-idtool -> zerotier-one         # zerotier-one id tool
├── zerotier-one                            # zerotier-one executable
└── zerotier.sh
```

ZeroTier 可执行文件和操作的 Shell 脚本放在 `/data/adb/zerotier/` 下，同时复制到 `/system/bin`（PATH 中）以便于直接执行（除了 `zerotier-one`）

`zerotier.sh` 通过命名管道与 `service.sh` 交互，防止 ZeroTier 作为 Shell 的子进程运行

日志存放在 `/data/adb/zerotier/run` 下，`service.sh` 为 `daemon.log`，ZeroTier 为 `zerotier.log`.

## 自行编译

参考 `.github/workflow/build-{gcc|ndk}.yml`

## 注意

1.14.0 后 ZeroTierOne 引入了 `multi-core concurrent packet processing` ，其中使用了 `pthread_setaffinity_np` 实现线程亲和性设置

但 `pthread_setaffinity_np` 在 NDK 的 API level 36, Android 16 才受支持。 (参考 https://android.googlesource.com/platform/bionic/+/master/libc/include/pthread.h)

所以 NDK 中他被替换成了 `<pthread.h>` 中 `pthread_gettid_np` 和 `<sched.h>` 中 `sched_getaffinity` 的组合，来实现相同的功能

## 手机做路由器，想要 LAN to LAN

参考 [ThermalEng/zerotier-magisk](https://github.com/ThermalEng/zerotier-magisk/)
开 issue 统计一下需求，人多就合并再做 UI
