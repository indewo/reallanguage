# RealLanguage“连接不可用”排障清单

本文是本项目本机局域网 API 的固定排障顺序。以后出现“连接不可用”时，先运行：

```bash
bash tooling/check-local-api-connection.sh
```

不要先重装、重置账号、清除学习数据或重新生成内容。

## 固定判断顺序

| 顺序 | 已出现或可能出现的原因 | 识别方式 | 解决方案 |
|---|---|---|---|
| 1 | API 登录自启动服务未运行或反复退出 | `launchctl` 无 `com.reallanguage.local-api`，或没有进程监听 3000 | 重新加载/启动该 LaunchAgent；查看标准错误日志，不删除数据库 |
| 2 | 服务只监听本机回环地址 | `127.0.0.1` 健康，但 Wi‑Fi IP 健康失败；端口不是 `*:3000` | API 必须监听 `0.0.0.0:3000` |
| 3 | 健康检查路径写错 | `/health` 返回 404，但 `/api/v1/health` 返回 200 | 固定使用 `/api/v1/health`；404 不等于服务宕机 |
| 4 | Wi-Fi 重新分配了电脑 IP | 旧包内是固定 `192.168.*`，电脑已变为 `10.*` 等 | 新客户端不再写入临时 IP；优先稳定 `.local`，失败后用 DNS-SD `_reallanguage._tcp.` 实时发现当前地址 |
| 5 | 真机不解析 Bonjour `.local` | 电脑和模拟器可用，物理手机提示域名不存在或超时 | 客户端健康检查失败后启动 Android NSD 发现，解析服务广播中的当前地址；不能只凭模拟器认定真机可用 |
| 6 | `.local` 或私网地址误走 VPN/系统代理 | 服务与地址都正常，但应用请求失败；浏览器/代理行为不一致 | 所有 `.local`、`10/8`、`172.16/12`、`192.168/16` 地址使用直连 `Proxy.NO_PROXY` |
| 7 | 手机 VPN、代理、私人 DNS或加速器干扰 | 关闭 Wi‑Fi 后路径变化；系统仍保留代理；浏览器也无法打开健康地址 | 关闭手机 VPN/代理/私人 DNS后重连 Wi‑Fi；客户端私网请求仍强制直连 |
| 8 | Android 局域网/附近设备权限未允许 | Android 13+ 首次启动权限被拒，应用未获得附近设备权限 | 在系统设置中允许 RealLanguage 的“附近设备”；应用对 `.local` 也必须触发权限流程 |
| 9 | Mac 防火墙或“阻止所有传入连接” | 回环健康，LAN 健康失败；防火墙开启 | 允许 RealLanguage/Node 接收入站；不得通过关闭安全功能长期规避 |
| 10 | 手机与电脑不在同一网络或子网 | 手机使用移动数据、访客 Wi‑Fi，或两端地址不属于同一可互访网络 | 两端连接同一普通 Wi‑Fi；关闭移动数据自动切换 |
| 11 | 路由器开启 AP/客户端隔离 | Mac 自测 LAN 地址正常，手机浏览器也打不开 `http://电脑IP:3000/api/v1/health` | 关闭访客网络/客户端隔离，或换个人热点/可互访路由器；应用代码无法绕过路由器隔离 |
| 12 | APK 仍是旧版本或内置占位地址 | 版本号不符，或生成的 `BuildConfig` 是 `https://api.invalid` | 核对版本号与两个 API 地址后再交付；覆盖安装仍需确认实际版本 |
| 13 | 工作区已修复，但登录服务仍运行旧副本 | API 进程工作目录在 `Application Support/RealLanguage/runtime` | 将受影响后端源码安全同步到 runtime，并重启 LaunchAgent，再做 LAN 健康检查 |
| 14 | 端口被别的程序占用 | 3000 端口进程不是 RealLanguage，或健康正文不是 `status=ok, service=api` | 不向错误服务发送账号凭证；先停止冲突程序或调整服务端口 |
| 15 | 账号、响应解析或本地恢复错误被笼统显示为“连接不可用” | 健康检查通过但账号恢复仍失败 | 保留原始错误分类；分别显示网络、认证过期、账号状态、数据恢复错误，不应全部归为网络失败 |
| 16 | Mac 休眠、关机或切换用户 | 自启动服务不再可达 | 唤醒并登录承载 API 的 Mac；本机服务方案天然依赖这台电脑在线 |
| 17 | 无连接参数的普通 Gradle 构建覆盖了已验收 APK | Mac 三路健康均通过，但 `BuildConfig` 回到 `https://api.invalid`/空发现类型 | `apps/android/gradle.properties` 保留 `.local` 主地址和 `_reallanguage._tcp.` 发现类型；每次交付前运行检查器，占位地址或丢失发现配置必须直接判定失败 |
| 18 | 换网络后普通打包仍携带上次的 Wi-Fi 备用地址 | 服务三路健康，但旧版检查器报告 `STALE_OR_MISSING_WIFI_FALLBACK` | code105 起取消静态 IP 备用，改为运行时 DNS-SD 发现；`preDebugBuild` 必须验证发现配置或当前 IP 二者至少有一个有效 |
| 19 | 登录服务运行副本缺少根级 TypeScript 配置 | `launchctl` 中服务消失、3000 未监听，错误日志出现 `File '../../tsconfig.base.json' not found`，检查器报告 `RUNTIME_TSCONFIG_BASE=FAILED` | 从工作区安全同步 `tsconfig.base.json` 到 `Application Support/RealLanguage/runtime/`，重新加载 LaunchAgent；不得删除数据库，随后复查回环、LAN 和 `.local` 健康路径 |
| 20 | 同一天内 Wi-Fi 多次切换，每换一次静态备用 IP 就失效 | `.local` 仍健康，当前 IPv4 从 `10.124.167.36` 变为 `192.168.3.122`，但 APK 内还是 `192.168.1.2` | Mac API 广播 `_reallanguage._tcp.`，Android 请求时解析广播的当前地址；不再为 DHCP 变化重新打包 |

## 2026-11-04：改为运行时局域网服务发现

- 本次先恢复了未加载的 `com.reallanguage.local-api`，随后 Mac 回环、当前 LAN 和 `.local` 三条健康路径均通过。
- 同一处理期间 Wi-Fi IPv4 再次改变为 `192.168.3.122`，v104 仍内置 `192.168.1.2`。这证明“每次把当前 IP 写进 APK”不能解决频繁换网。
- code105 保留 `EricdeMacBook-Pro.local` 主路由，取消固定 IP 备用，新增 `_reallanguage._tcp.` DNS-SD 广播与 Android NSD 运行时解析。发现后仍须通过 RealLanguage 健康正文校验，才能发送账号请求。
- 这只解决同一可互访局域网中的 DHCP 地址变化。Mac 休眠/关机、跨公网、访客 Wi-Fi 隔离仍不能由局域网发现解决；这些情况的默认长期方案是稳定公网 HTTPS API。

## 2026-11-02：现有启动服务再次未加载

- 在可读取真实本机网络的环境复查，当前 Wi-Fi 地址为 `10.184.222.36`；检查器报告 `LAUNCH_AGENT=FAILED VALID_PLIST_NOT_LOADED`，3000 无监听，回环、LAN、`.local` 健康检查均失败。保存配置和已生成 APK 的备用地址已与当前 Wi-Fi 一致，本次未证实地址过期。
- `plutil -lint` 确认已有 plist 有效。重新 `launchctl bootstrap gui/<uid> <plist>` 并 `launchctl kickstart gui/<uid>/com.reallanguage.local-api` 后，服务恢复 `running`，三条健康路径和完整检查器均 PASS；未清除账号、数据库或学习进度。服务为何退出 GUI 注册域尚无证据，不归因于业务代码。
- 当前源码已到 code78，早于本批的 APK 文件名不能作为实际版本依据。新交付递增至 code79，必须从当前源码重新构建并读取 APK 元数据、证书和包内地址；不能把 `outputs/` 中旧日期文件当作最新代码。
- 未连接物理手机时，Mac 检查和模拟器验证均不能代替真机验收。手机最小网络核验为 `http://10.184.222.36:3000/api/v1/health`；最终 App 操作仍需从安装后的真实入口验证。
- 用户随后在物理手机浏览器实际打开上述地址，反馈“能打开，显示 ok / api”，手机到 Mac 的健康检查路径已确认连通。新 APK 的真机安装、账号恢复及 App 内登录仍待验证，不能由浏览器健康检查推定通过。
- code79 单元检查 1627 项零失败，Lint 0 errors，构建成功；APK 元数据和 DEX 内双地址、同签名核验通过。模拟器以 `adb install -r` 覆盖成功，但内置地址真实健康探测超时，未计为联网通过；不使用模拟器专用地址替换面向物理手机的交付地址。

## 2026-10-11：运行副本根配置缺失

- 当前 Wi-Fi 地址为 `10.110.170.36`。首次检查同时发现 `com.reallanguage.local-api` 未加载、3000 无监听、三条健康路径失败，以及 APK 备用地址仍为旧 `192.168.1.51`。
- 服务错误日志明确为运行目录缺少 `tsconfig.base.json`；补齐单个根配置并重新加载 LaunchAgent 后，服务、全接口监听、回环、LAN 与 `.local` 健康检查全部恢复。
- 检查脚本新增 `RUNTIME_TSCONFIG_BASE`，以后在服务重启前即可识别这个运行副本不完整问题；修复不清除账号、数据库或学习进度。
- APK 备用地址同步更新为当前 Wi-Fi 地址，重新构建后须再次运行完整检查器，并在物理手机打开脚本输出的 `LAN_HEALTH_URL` 才能确认端到端可用。

## 2026-10-21：有效 LaunchAgent 未加载与再次换网

- 当前 Wi-Fi 地址变为 `192.168.77.18`，已发布 APK 的备用地址仍为 `10.110.170.36`。
- `com.reallanguage.local-api` 的 plist 存在、语法有效、未禁用且与项目模板完全一致，但当前 GUI 域中没有注册该作业；3000 端口和三条健康路径因此全部失败。
- 使用 `launchctl bootstrap gui/<uid> <plist>` 重新注册后，服务保持 `running`，端口恢复为全接口监听，回环、LAN 和 `.local` 均返回 RealLanguage API 身份。
- 检查器将此情形分型为 `LAUNCH_AGENT=FAILED VALID_PLIST_NOT_LOADED`，与 plist 缺失或损坏区分。未清除数据库、账号或学习进度。
- APK 备用地址更新为 `192.168.77.18` 并重新构建。Mac 侧完整检查通过；物理手机端仍以打开 `LAN_HEALTH_URL` 和真实 APP 操作为最终验收，不以 Mac 检查代替。

## 2026-09-18：v70 交付后的过期备用地址

- 实测当前 Wi-Fi 地址为 `10.34.113.36`，v70 生成配置与保存配置仍为 `192.168.1.51`；登录服务、全接口监听、本机、LAN 和 `.local` 健康检查均正常。确认的缺陷为过期备用地址，手机 `.local` 是否成功不能由 Mac 检查推定。
- v71 将备用地址更新为当前 Wi-Fi 地址，保留 `.local` 主地址。新增每次 debug 构建必经的当前 Wi-Fi 地址比对；即使编译缓存命中也执行。检测不到 Wi-Fi 的离线构建不伪称连接已通过，发布仍须完整检查器与真机健康地址复核。
- 检查器同时验证保存配置和生成配置，避免临时构建参数修好一次后，下次普通打包又恢复旧地址；健康检查显式直连，以匹配客户端 LAN 请求策略。
- 受限工具环境可能同时报告缺失 Wi-Fi、登录服务不存在、回环失败；应在获准的本机网络环境重跑后再判断，不能据此误重启正常服务。
- 修正后完整 Mac 检查器 PASS；用户在手机健康地址复核请求后反馈“能用”。旧地址构建的负向验证被 `verifyLocalApiBuildConfig` 正确拦截；正常 v71 构建与签名验证通过。API36 模拟器到 `10.34.113.36:3000` 本次连接超时，未计为 Android 设备联通测试通过，也未以该超时覆盖用户实际反馈。
- v71 APK SHA-256：`e2204f254cf1a13db32b8b24a98ea6c38f3a8e1c055319d8aaf7a49171028c07`；本批保留账号与学习进度，未清除数据、未重启健康的常驻服务。

## 当前客户端保护

- 先对候选地址调用 `/api/v1/health`。
- 只有正文明确属于 RealLanguage API，才发送账号请求。
- `.local` 不可解析时通过 DNS-SD 发现当前 IPv4/IPv6，不依赖 APK 内的临时 IP。
- 记住本进程已验证可用的地址；该地址失效后，下次重试重新选择。
- 不因业务错误或读取超时自动重放写请求。

## 真机最小闭环

脚本全部通过后，仍必须在物理手机完成以下一项：用手机浏览器打开脚本输出的
`LAN_HEALTH_URL`。如果浏览器打不开而 Mac 自测能打开，结论是手机到 Mac 的网络
路径被权限、VPN/代理或路由器隔离阻断，不应继续改业务代码或清除用户数据。

## 能否“一次实现以后永远可用”

不能对“Mac 本机 + 任意 Wi‑Fi”作绝对保证。Mac 休眠、IP 变化、物理手机不支持
mDNS/DNS-SD、公共网络客户端隔离都在应用控制范围之外。当前固定主机名、运行时发现与健康选路可以覆盖大多数
家庭/办公局域网变化。

若要求换网络后也无需排障，最终方案应是稳定域名的公网 HTTPS API，或完整实现服务
发现与用户可见的网络诊断；不能继续依赖每次打包写入某个临时 IP。

### 401身份验证与网络故障分型
当前Windows公网联调环境，Mac专用bash检查器不适用，当前PowerShell未找到bash；公网健康正文实测status=ok/service=api。代码确认带Authorization请求返回401时被统一连接遮罩处理。新增incident身份验证原因，401显示需要验证登录状态及凭证失效/需验证说明；真实IOException仍显示连接不可用。未重放原业务请求，仍由用户显式验证账号后重试。回归验证401仅执行一次请求、后续networkLost不覆盖原认证原因；构建和ConnectionGuardedHttpTransport测试通过。真机新版认证提示尚待覆盖安装验证，不宣称反复中断已修复。

### 2026-12-14 Windows USB 联调与耗时讲解

独立测试包使用 USB 反向映射。先用 `adb reverse --list` 核对端口，PowerShell 中将 `$env:ADB` 设为本机 adb.exe 的完整路径，运行 `& 'C:/Program Files/Git/bin/bash.exe' tooling/check-local-api-connection.sh --adb-reverse 3197`。该模式只读取已建立的映射，分别从电脑、手机经 127.0.0.1 读取健康正文并核对服务身份。无参数时仍执行原有 macOS 局域网检查。不要把 macOS 的 Bonjour、launchd 检查结果套到 Windows。

本轮在 OPPO 上点开语法讲解出现连接不可用。手机和电脑到 API 都正常，普通翻译成功，讲解仍有超过 8 秒的响应。Android 将 POST /api/v1/knowledge/translation-insight 当成普通请求，提前超时。现按 AI 请求使用 180 秒的读取时限，其他普通请求保持 8 秒，连接时限保持 3 秒。未引入自动重发。

修正后 USB_HOST 和 USB_DEVICE 均为 OK。独立环境从翻译结果点开单词、搭配、语法，再返回选择目标成功。公网覆盖安装也在手机端打开三类讲解，并核对语法例句和两种回复。若再次遇到类似问题，分别核查健康正文、接口耗时、错误码及最后呈现的内容。独立环境未配置发音时音频路由会返回 404，需要单独核实语音服务。
