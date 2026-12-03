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

- **音源**：酷狗、网易云、B 站（视频 / 番剧 / b23.tv 短链 / BV 号 / av 号）、HTTP 直链
- **关键词播放**：按 `music.default-source` 依次尝试酷狗 → 网易云 → B 站
- **队列**：入队、跳过、暂停、继续、停止，队列上限可配置
- **循环**：顺序 / 单曲循环 / 列表循环
- **Boss 栏**：显示歌名、作者、进度条
- **歌词**：优先按酷狗曲目 ID 获取 LRC，其次按「歌名 + 作者」匹配网易云歌词，显示在 ActionBar
- **收藏**：`/music collect` 收藏当前歌曲，`/music favourites` 查看并点击播放
- **Dialog 菜单**：`/music menu` 打开服务端下发的图形菜单（暂停 / 继续 / 跳过 / 停止 / 音量 / 收藏 / 队列 / 网页收听 / 刷新）
- **管理员登录**：`/music login` 设置酷狗 / 网易云 Cookie（仅本次运行有效），解锁会员曲库
- **自动建组**：玩家进服自动加入 `music.default-group` 语音组
- **网页收听**：内置 HTTP 状态页和音频流代理，浏览器里也能听（见下文）
- **配置与提示文本**：YAML 配置 + 可编辑的中文 / 英文 lang 文件

## 安装

1. 下载 Release 里的 jar，或按「从源码构建」自行编译；
2. 放进服务端 `mods/` 目录（客户端只需要 Simple Voice Chat，不需要装本模组）；
3. 启动服务器，生成 `config/simplevoicechatmusic.yml`；
4. 玩家进入语音组后执行 `/music play <歌名或链接>`。

## 命令

| 命令 | 说明 |
| --- | --- |
| `/music play <链接 \| 关键词>` | 播放链接或搜索关键词后播放 |
| `/music search <关键词>` | 按配置的音源搜索，结果可点击播放 |
| `/music queue` / `/music now-playing` | 查看当前歌曲和队列 |
| `/music skip` | 跳过当前歌曲 |
| `/music pause` / `/music resume` | 暂停 / 继续 |
| `/music stop` | 停止播放并清空队列 |
| `/music volume [0-100 \| up \| down]` | 查看 / 设置音量，`up` / `down` 每次加减 10 |
| `/music loop <off \| one \| all>` | 设置循环模式 |
| `/music collect` | 收藏当前歌曲 |
| `/music favourites`（别名 `/music catalogue list`） | 查看收藏 |
| `/music listen` | 获取网页收听地址 |
| `/music login <kugou \| kugouconcept \| netease> <cookie>` | 管理员：设置音源登录凭证 |
| `/music menu` | 打开 Dialog 图形菜单 |

`play` 支持的写法：

- `https://www.bilibili.com/video/BV1xx411c7mD`、`BV1xx411c7mD`、`av170001`、`b23.tv/xxxx`
- `netease://<歌曲 ID>`
- `kugou://<hash>/<albumId>/<audioId>`、`kugouconcept://...`
- 任意 `http(s)://` 音频直链
- 普通文本（歌名 / 歌手 + 歌名）

## 配置

`config/simplevoicechatmusic.yml`：

```yaml
music:
  max-queue-size: 1000      # 队列上限（1-5000）
  default-volume: 100       # 新会话默认音量（0-100）
  default-source: all       # all / kugou / netease / bilibili
  per-source-limit: 5       # /music search 每个音源的结果数（1-30）
  default-group: 音乐        # 自动加入的语音组名
  auto-join-group: true     # 进服自动加入上面的组
  admins: []                # 允许执行 /music login 的玩家（UUID 或名字）

sources:
  kugou:
    cookie: ""              # 可选：酷狗 Cookie，格式 token=...; userid=...
  kugouconcept:
    cookie: ""
  netease:
    cookie: ""              # 可选：网易云 Cookie（MUSIC_U=...）
  bilibili:
    enabled: true

lyrics:
  enabled: true             # 是否显示歌词

web:
  enabled: false            # 是否开启网页收听
  port: 14514
  token: ""                 # 访问口令，留空表示不校验
  public-url: ""            # 对外地址，如 https://music.example.com
```

提示文本在 `config/simplevoicechatmusic/lang/zh_cn.yml` 和 `en_us.yml` 里，可以直接改。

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

页面会实时刷新所有正在播放的玩家，点卡片即可收听。音频不是 302 跳转，而是由服务端带上
正确的 `Referer` / `User-Agent` 拉流后转发给浏览器，并转发 `Range` 请求，所以 B 站、酷狗、
网易云的直链在浏览器里也能播放和拖动进度。

> 如果需要公网访问，建议放在 Nginx / Caddy 反向代理后面并启用 HTTPS；token 会出现在
> URL 查询串里，注意不要随意分享。

## 从源码构建

需要 **JDK 25** 和 **Gradle 9**（项目没有附带 wrapper）：

```bash
gradle build
```

产物在 `build/libs/simplevoicechatmusic-fabric-<version>.jar`。

`libs/svc.jar` 是 Simple Voice Chat 的 API jar，仅编译期使用（`compileOnly`），
运行时要由服务端自己安装 Simple Voice Chat。

## 已知限制

- Dialog 菜单需要客户端为 26.3（原版即可，不需要额外模组），低版本客户端只能使用命令；
- YouTube / SoundCloud 的依赖已在 `build.gradle` 里，但还没有注册成 lavaplayer 音源；
- `/music login` 设置的 Cookie 只在本次运行内有效，重启后需要重新设置或写进配置文件；
- 歌词是按曲目信息匹配的，纯音乐或冷门歌曲可能没有歌词。

## 许可

本项目使用 **GPL-3.0** 许可，见 [LICENSE](LICENSE)。

原始模组 [simplevoicechat-music](https://github.com/ItzDerock/simplevoicechat-music) 版权归 ItzDerock 所有；
Simple Voice Chat 版权归 henkelmax 所有。
