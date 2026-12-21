# AzSSH

面向 Android 平板的 SSH 客户端，深色科技风界面，单 Activity + Jetpack Compose 构建，终端基于 xterm.js。

## 功能

- **主机管理**：名称、地址、端口、用户名、标签，密码 / 私钥认证，支持多级跳板机（ProxyJump）
- **多标签终端**：xterm.js 渲染，256 色，断线重连，切换标签回放历史输出（512 KB 环形缓冲）
- **键盘适配**：软键盘自动弹出，扩展按键栏（Esc / Tab / Ctrl 组合 / 方向键 / Home / End / PgUp / PgDn），支持硬件键盘 Ctrl+C 等组合键
- **长连接**：SSH keepalive 保活，连接意外中断后自动重连（2–10 秒退避，最多 5 次，认证/密钥错误不重试），重连后保留终端历史
- **快捷命令**：终端工具栏一键打开命令面板，点击即发送常用命令到当前会话（可设置自动回车），支持新增、编辑、删除，随配置加密保存
- **SFTP 文件管理**：目录浏览、面包屑、多选上传、下载、新建目录、重命名、删除、传输进度
- **本地端口转发**：`ssh -L` 规则管理，监听 127.0.0.1，启停与运行状态显示
- **密钥管理**：生成 ED25519 / RSA 3072 / ECDSA P-521，导入 OpenSSH / PEM 私钥（支持口令），一键复制公钥
- **配置安全**：主机、密钥元数据、转发规则整体使用 Android Keystore AES-256-GCM 加密后落盘，私钥存放于应用私有目录
- **外观设置**：终端字号 10–22、三套配色（赛博青 / 深海蓝 / 极简灰）、SSH 保活间隔、自动重连开关

## 环境要求

- JDK 17
- Android SDK Platform 34（compileSdk 34，minSdk 26，targetSdk 34）
- Gradle 8.9（仓库自带 wrapper）

## 构建

```bash
# local.properties 中配置 SDK 路径
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

依赖仓库使用阿里云镜像（见 `settings.gradle.kts`），如需访问 Google Maven 可自行替换。

## 安装

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

或将 APK 拷贝到平板后直接安装（需允许安装未知来源应用）。

## 使用

1. 「主机」页新建主机，填写地址、端口、用户名，选择密码或已有密钥认证；需要跳板时在「跳板机」中选择另一台主机（支持链式跳转）
2. 点击「连接」进入终端；顶部标签栏可并行打开多个会话，「+」新建会话
3. 「文件」页选择主机后浏览 SFTP 目录，可上传下载文件
4. 「转发」页新建本地转发规则（本地端口 → 目标主机:端口），启动后通过 `127.0.0.1:本地端口` 访问
5. 「密钥」页生成或导入密钥，复制公钥添加到服务器 `~/.ssh/authorized_keys`
6. 终端工具栏的闪电图标打开「快捷命令」，把常用命令存下来，之后点击即可发送到当前会话

## 技术栈

| 组成 | 说明 |
| --- | --- |
| 语言 / UI | Kotlin 2.0.21、Jetpack Compose（Material3）、单 Activity |
| SSH | [JSch 2.28.9](https://github.com/mwiede/jsch)，BouncyCastle 提供 ED25519 支持 |
| 终端 | xterm.js 5.3.0 + fit / web-links 插件，WebView 与 Kotlin 通过 Base64 桥接 |
| 持久化 | kotlinx.serialization + Android Keystore（AES-256-GCM）加密文件 |

## 安全说明

- 配置文件加密密钥由 Android Keystore 保管，配置文件无法在其它设备直接解密
- **未实现主机公钥指纹校验**：首次连接直接信任目标主机，建议仅在可信网络中使用
- 端口转发默认只监听 `127.0.0.1`，不会暴露到局域网

## 已知限制

- 应用进程被系统回收后，会话与转发状态不会自动恢复
- 端口转发在 SSH 连接中断后不会自动重连，需要手动重启规则
- SFTP 暂不支持目录级上传、断点续传
- 未做主机指纹校验（见上）

## 目录结构

```
app/src/main/java/com/azssh/
├── data/       # 配置模型、加密存储、密钥仓库
├── ssh/        # 连接引擎、终端会话、SFTP、端口转发、密钥工具
└── ui/         # Compose 界面：主机 / 终端 / 文件 / 转发 / 密钥 / 设置
app/src/main/assets/terminal/   # xterm.js 与样式
```
