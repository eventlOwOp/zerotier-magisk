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

无需 root 授权，使用原生 Kotlin + Jetpack Compose 控制器。

| 功能 | 支持状态 |
| :--- | :--- |
| 查看状态、节点地址与版本 | ✅ |
| 启动 / 停止 / 重启 | ✅ |
| 加入 / 离开网络，查看已分配地址与授权状态 | ✅ |
| 查看节点详情、延迟、中继和首选路径 | ✅ |
| 搜索、浅色 / 深色 / 跟随系统主题、中英文界面 | ✅ |
| 加入 / 离开 planet | ❎ |
| 实验性热点 ↔ ZeroTier 网对网（IPv4，需手动开启） | ✅ |

[![原生控制器：四个主页面](images/app-overview-zh.png)](images/app-overview-zh.png)

[网对网各状态](images/app-lan-zh.png) · [原始尺寸截图](images/)
截图来自 Android 15 模拟器，使用本地模拟 API 和虚拟接口，不是真实 ZeroTier 网络。

> 从旧控制器升级？旧签名已丢失，新版本使用新签名，Android 要求先卸载旧 App 再安装新版。旧 App 的本地偏好设置会被清除，不影响 ZeroTier 网络或模块配置。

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

`zerotier.sh` 通过命令管道与 `service.sh` 交互，防止 ZeroTier 作为 Shell 的子进程运行

日志存放在 `/data/adb/zerotier/run` 下，`service.sh` 为 `daemon.log`，ZeroTier 为 `zerotier.log`.

## 自行编译

参考 `.github/workflows/build-modules.yml`（模块）与 `.github/workflows/build-app.yml`（App）

## 注意

1.14.0 后 ZeroTierOne 引入了 `multi-core concurrent packet processing` ，其中使用了 `pthread_setaffinity_np` 实现线程亲和性设置

但 `pthread_setaffinity_np` 在 NDK 的 API level 36, Android 16 才受支持。 (参考 https://android.googlesource.com/platform/bionic/+/master/libc/include/pthread.h)

所以 NDK 中他被替换成了 `<pthread.h>` 中 `pthread_gettid_np` 和 `<sched.h>` 中 `sched_getaffinity` 的组合，来实现相同的功能

## 手机做路由器，想要 LAN to LAN

实验性“网对网”页面现已提供手动开启流程，思路来自
[ThermalEng 的原始 PR #17](https://github.com/eventlOwOp/zerotier-magisk/pull/17)。感谢贡献，也感谢最初在三星热点上的测试！原补丁没有直接合并：新实现会校验所选接口，只管理本功能的防火墙链，并报告失败和等待状态。具体说明见上方的[实验性：热点 ↔ ZeroTier 网对网](#实验性热点--zerotier-网对网默认关闭)。

## 源码通道与构建

在 **Actions → build modules → Run workflow** 中，可以一次构建 `both`，也可以只构建 `stable` 或 `nightly`：

- **stable** 只取 GitHub 上**最新的正式 Release（非预发布）** ZeroTierOne：工作流先读取其 tag 和提交，再下载该提交的源码归档，不 clone 默认开发分支。产物名类似 `zerotier-magisk-v1.16.2-aarch64-ndk.zip`。
- **nightly** 跟踪 ZeroTierOne 的 GitHub 默认分支（目前是 `dev`）。产物名和模块内版本都带 UTC 构建日期和上游短提交号，例如 `zerotier-magisk-nightly-20261230-899352e-aarch64-ndk.zip` / `v1.16.2-nightly.20261230.899352e`。它是手动触发的快照，不是定时任务。

每个通道都会构建 AArch64 / ARM 的 NDK、AArch64 / ARM 的 GCC，以及 AArch64 GCC SSO 模块。汇总包中的每个 zip 都带 `source.txt`（通道、上游提交、源码链接、模块提交），并附 `SHA256SUMS.txt`。上游源码变化或模块补丁失败会使相应任务失败；不要认为名称为“build”的工作流能保证未来每个 nightly 都兼容。

控制器 App 仍由 **build app** 单独构建。两个工作流都不会自动创建 Release 或 tag。stable 构建的是运行时最新上游 Release；如需重建某个旧版本，请使用当时固定解析版本的仓库提交或分支触发。stable 使用 Release 源码归档，不是最新的 `dev` 源码。
