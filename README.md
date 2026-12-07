# SimpleVoiceChatMusic (Fabric)

在 [Simple Voice Chat](https://modrinth.com/mod/simple-voice-chat) 语音组里一起听歌的 Fabric 服务端模组，
是 [ItzDerock/simplevoicechat-music](https://github.com/ItzDerock/simplevoicechat-music) 的 Minecraft **26.3** 移植版。

> 玩家加入语音组后执行 `/music play <歌名或链接>`，整组人就能一起听。
> 音频由服务端实时解码成 Opus 帧，通过 SVC 的静态音频通道推送，服务器上不会保存音频文件。

## 环境要求

| 组件 | 版本 |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | ≥ 0.20.1 |
| Fabric API | 对应 26.3 的版本 |
| Simple Voice Chat | ≥ 2.6.27（服务端和客户端都要装） |
| Java | 25 |

## 功能

- **音源**：酷狗、酷狗概念版、网易云、B 站（视频 / 番剧 / b23.tv 短链 / BV 号 / av 号）、YouTube、SoundCloud、HTTP 直链
- **每玩家音源偏好**：`/music source` 切换自己的默认音源，持久化到 `player-preferences.json`
- **关键词播放**：按玩家选择的音源搜索；`all` 依次尝试酷狗 → 网易云 → B 站 → YouTube / SoundCloud
- **队列**：入队、跳过、暂停、继续、停止，队列上限可配置；同组共用正在播放的那个队列
- **音量 / 低音**：`/music volume`、`/music bassboost`（0-200 的 EQ 低音增强），按语音组共享
- **循环**：顺序 / 单曲循环 / 列表循环，按语音组共享；同组只会有一个播放器在放，避免叠音
- **Boss 栏**：显示歌名、作者、进度条，颜色 / 样式可配置
- **歌词**：优先按酷狗曲目 ID 获取 LRC，其次按「歌名 + 作者」匹配网易云歌词，显示在 ActionBar，可配颜色 / 偏移
- **收藏歌单**：默认「我的喜欢」，可自建多个目录；`/music catalogue` 管理，支持整单播放
- **图形菜单**：`/music menu` 打开菜单；装了客户端模组时是完整的客户端 GUI，否则是原版 Dialog 菜单
- **账号登录**：管理员 `/music login` 扫码（网易云 / B 站 / 酷狗），凭证持久化并在重启后自动加载；也可用浏览器 Cookie 登录
- **自动建组**：玩家进服自动加入 `music.default-group` 语音组
- **网页收听**：内置 HTTP 状态页和音频流代理，浏览器里也能听（见下文）
- **直链预检**：播放 `http(s)` 直链前只读 1 KiB，提前发现 403/404、网页、0 字节 CDN，坏链接缓存 60 秒
- **配置与提示文本**：YAML 配置 + 可编辑的中文 / 英文 lang 文件

## 安装

1. 下载 Release 里的 jar，或按「从源码构建」自行编译；
2. 放进服务端 `mods/` 目录（客户端只需要 Simple Voice Chat；想用客户端 GUI 菜单就把同一个 jar 也装到客户端）；
3. 启动服务器，生成 `config/simplevoicechatmusic.yml`；
4. 玩家进入语音组后执行 `/music play <歌名或链接>`。

## 命令

| 命令 | 说明 |
| --- | --- |
| `/music play <链接 \| 关键词>` | 播放链接或搜索关键词后播放 |
| `/music play netease:歌名` / `bilibili:BV号` / `kugou:歌名` | 强制指定音源 |
| `/music search <关键词>` | 按你的默认音源搜索，结果可点击播放 |
| `/music queue` | 查看当前歌曲与队列 |
| `/music now-playing`（别名 `/music playing`） | 查看当前播放、进度、音量、低音、循环 |
| `/music skip` | 跳过当前歌曲 |
| `/music pause` / `/music resume` | 暂停 / 继续 |
| `/music stop` | 停止播放并清空队列 |
| `/music volume [0-100 \| up \| down]` | 查看 / 设置音量，`up` / `down` 每次加减 10 |
| `/music bassboost [0-200]` | 查看 / 设置低音增强 |
| `/music loop [off \| one \| all]` | 查看 / 设置循环模式 |
| `/music source [bilibili \| netease \| kugou \| youtube \| soundcloud \| all \| reset]` | 查看 / 切换自己的默认音源 |
| `/music lang [auto \| zh_cn \| en_us]` | 查看 / 切换提示语言（`auto` 跟随客户端） |
| `/music collect` / `/music like` | 收藏当前歌曲到「我的喜欢」 |
| `/music collect <链接或标识>` | 收藏指定歌曲 |
| `/music favourites` | 查看「我的喜欢」 |
| `/music catalogue` | 查看所有目录 |
| `/music catalogue create/delete/play/add/list/remove ...` | 管理收藏目录（歌单） |
| `/music listen` / `/music web` | 获取网页收听地址 |
| `/music login` | 管理员：查看所有平台登录状态 |
| `/music login <平台>` | 管理员：扫码登录（网易云 / B 站 / 酷狗 / 酷狗概念版） |
| `/music login <平台> status` / `logout` | 管理员：查看 / 退出某个平台 |
| `/music login <平台> cookie <值>` | 管理员：用浏览器 Cookie 登录 |
| `/music login logout` | 管理员：退出全部平台 |
| `/music menu` | 打开图形菜单（客户端模组 → GUI，原版 → Dialog：暂停/继续/跳过/停止/音量/低音/循环/音源/收藏/队列/网页/刷新） |
| `/music kill` | 管理员：重置播放器（连续执行两次确认） |
| `/music register` | 管理员：检查语音服务是否就绪 |

`/svcmusic` 是 `/music` 的别名。

`play` 支持的写法：

- `https://www.bilibili.com/video/BV1xx411c7mD`、`BV1xx411c7mD`、`av170001`、`b23.tv/xxxx`、`bilibili://BV...`
- `netease://<歌曲 ID>`、`netease:歌名`
- `kugou://<hash>/<albumId>/<audioId>`、`kugouconcept://...`、`kugou:歌名`
- `ytsearch:歌名`、`scsearch:歌名`、YouTube / SoundCloud 链接
- 任意 `http(s)://` 音频直链
- 普通文本（歌名 / 歌手 + 歌名）

## 配置

`config/simplevoicechatmusic.yml`：

```yaml
music:
  max-queue-size: 1000      # 队列上限（1-5000）
  max-search-results: 5     # 每个音源的搜索结果数（1-50）
  default-volume: 100       # 新会话默认音量（0-100）
  default-bassboost: 0      # 默认低音增强（0-200）
  default-source: all       # all / bilibili / netease / kugou / kugouconcept / youtube / soundcloud
  per-source-limit: 5       # 旧键，max-search-results 缺失时使用
  default-group: 音乐        # 自动加入的语音组名
  auto-join-group: true     # 旧键，auto-group.enabled 缺失时使用
  auto-group:
    enabled: true           # 进服自动加入下面的语音组
    name: 音乐
    password: ""            # 留空 = 无密码
    persistent: true        # SVC 保存，重启后仍存在
  admins: []                # 允许执行 /music login、/music kill 的玩家（UUID 或名字）
  all-sources:
    youtube: true           # all 音源模式是否查 YouTube
    soundcloud: true        # all 音源模式是否查 SoundCloud
  command-cooldown-ms: 1000 # /music play、/music search 的每人冷却
  http:
    preflight: true         # 直链先读 1 KiB 预检（403/404/网页/0 字节）
    preflight-timeout-ms: 4000
    failure-cache-seconds: 60  # 坏链接缓存时间，0 = 不缓存

language:
  default: zh_cn            # 控制台 / 未匹配客户端语言时使用
  use-client-locale: true   # 尽量按玩家客户端语言选择

sources:
  kugou:
    cookie: ""              # 可选：酷狗 Cookie，格式 token=...; userid=...
  kugouconcept:
    cookie: ""
  netease:
    cookie: ""              # 可选：网易云 Cookie（MUSIC_U=...）
  bilibili:
    enabled: true

bossbar:
  enabled: true
  update-interval-ticks: 20 # 20 tick = 1 秒
  color: BLUE               # PINK/BLUE/RED/GREEN/YELLOW/PURPLE/WHITE
  overlay: PROGRESS         # PROGRESS/NOTCHED_10/NOTCHED_12/NOTCHED_20

lyrics:
  enabled: true             # 是否显示歌词
  offset-ms: 0              # 负数=提前显示
  color: blue               # 颜色名或 #rrggbb
  bold: true

web:
  enabled: false            # 是否开启网页收听
  port: 14514
  token: ""                 # 访问口令，留空表示不校验
  public-url: ""            # 对外地址，如 https://music.example.com
```

提示文本在 `config/simplevoicechatmusic/lang/zh_cn.yml` 和 `en_us.yml` 里，可以直接改。

## 每玩家偏好

每个玩家可以有自己的默认音源，以及隐藏歌词 / 隐藏 Boss 栏的开关，保存在
`config/simplevoicechatmusic/player-preferences.json`。音源可以直接用命令切换：

```bash
/music source              # 查看
/music source netease      # 网易云
/music source bilibili     # B 站
/music source youtube      # YouTube
/music source soundcloud   # SoundCloud
/music source all          # 全部音源
/music source reset        # 恢复服务器默认
```

## 语言

`/music lang` 查看当前语言，`/music lang zh_cn` / `en_us` 手动切换，`/music lang auto` 跟随客户端。
选择顺序：玩家设置 → 客户端语言（`language.use-client-locale: true` 时）→ `language.default`。

## 我的音乐（收藏目录）

每位玩家默认有一个「我的喜欢」，还可以自建多个目录；数据保存在
`config/simplevoicechatmusic/catalogue/<UUID>.json`，旧版单列表会自动迁移。

```bash
/music like                          # 收藏当前歌曲到「我的喜欢」
/music collect <标识>                 # 收藏指定歌曲
/music catalogue                     # 查看所有目录
/music catalogue create 我的歌单       # 新建目录
/music catalogue add 我的歌单          # 把当前歌曲加入该目录
/music catalogue list 我的歌单         # 查看目录内容
/music catalogue play 我的歌单         # 按顺序播放整个目录
/music catalogue remove 我的歌单 2     # 移除第 2 首
/music catalogue delete 我的歌单       # 删除目录（「我的喜欢」不可删）
```

## 账号登录

管理员执行 `/music login <平台>` 会生成二维码链接（内置网页 `/qr/<id>.png`），
用对应 App 扫码并在手机上确认后，凭证写入 `config/simplevoicechatmusic/logins.json`，
下次启动自动加载。

```bash
/music login                       # 查看所有平台状态
/music login netease               # 网易云扫码
/music login bilibili              # B 站扫码
/music login kugou                 # 酷狗扫码（kugouconcept 为概念版）
/music login netease status        # 查看单个平台
/music login netease logout        # 退出单个平台
/music login logout                # 退出全部平台
/music login netease cookie MUSIC_U=...   # Cookie 兜底
```

> 二维码依赖网页服务，需要 `web.enabled: true`；未开启时 PNG 会保存到
> `config/simplevoicechatmusic/qr/`，可自行打开。`logins.json` 等同于账号密码，不要分享。

## 客户端 GUI（可选）

把同一个 jar 也放进客户端 `mods/` 后：

- 按 **M** 或执行 `/music menu` 打开客户端播放器；
- 界面包含当前歌曲、进度、队列、音量、低音、循环、音源，以及暂停 / 跳过 / 停止 / 刷新按钮；
- 底部输入框可以输入歌名、BV 号或链接，点「播放输入」直接播放（走当前音源解析）；
- 界面文本跟随客户端语言（中文 / 英文），`/music lang` 只影响聊天栏提示；
- 服务端通过自定义 payload 推送状态，按钮最终执行对应的 `/music ...` 命令，行为与手打完全一致；
- 只装服务端时，`/music menu` 会自动退回原版 Dialog 菜单，不影响原版客户端。

## 网页收听

在配置里打开：

```yaml
web:
  enabled: true
  port: 14514
  token: "换成随机字符串"
  public-url: "https://music.example.com"   # 可选
```

玩家执行 `/music listen` 会拿到可点击的地址（没配 `public-url` 时是 `http://localhost:14514/`，
把 `localhost` 换成服务器地址即可）。带 token 的地址形如：

```
https://music.example.com/?token=<web.token>
```

页面会实时刷新所有正在播放的玩家，点卡片即可收听。每张卡片带 **16 段实时频谱**
（服务端从 PCM 帧计算，`/api/spectra`），另有 `/api/rooms`、`/api/now`、`/api/default`、
`/api/queue` 等 JSON 接口。音频不是 302 跳转，而是由服务端带上
正确的 `Referer` / `User-Agent` 拉流后转发给浏览器，并转发 `Range` 请求，所以 B 站、酷狗、
网易云的直链在浏览器里也能播放和拖动进度。

> 如果需要公网访问，建议放在 Nginx / Caddy 反向代理后面并启用 HTTPS；token 会出现在
> URL 查询串里，注意不要随意分享。

## 从源码构建

需要 **JDK 25**。项目自带 Gradle Wrapper：

```bash
./gradlew build        # Windows: gradlew.bat build
```

产物在 `build/libs/simplevoicechatmusic-fabric-<version>.jar`。

`libs/svc.jar` 是 Simple Voice Chat 的 API jar，仅编译期使用（`compileOnly`），
运行时要由服务端自己安装 Simple Voice Chat。

## 已知限制

- Dialog 菜单需要客户端为 26.3（原版即可，不需要额外模组），低版本客户端只能使用命令；
- 语言目前覆盖播放 / 队列 / 音量 / 低音 / 循环等主要提示，收藏、登录等旧提示仍在逐步迁移；
- 语音组共用正在播放的会话（队列 / 控制命令互通），但音频通道仍绑定发起播放的玩家，发起者退出后播放会停止；
- 歌词是按曲目信息匹配的，纯音乐或冷门歌曲可能没有歌词。

## 许可

本项目使用 **GPL-3.0** 许可，见 [LICENSE](LICENSE)。

原始模组 [simplevoicechat-music](https://github.com/ItzDerock/simplevoicechat-music) 版权归 ItzDerock 所有；
Simple Voice Chat 版权归 henkelmax 所有。
