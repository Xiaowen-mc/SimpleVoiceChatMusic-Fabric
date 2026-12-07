# SimpleVoiceChatMusic (Fabric) 4.0.0

Minecraft 26.3 / Fabric 移植版，对齐 Paper 插件版 SimpleVoiceChatMusic 的主要功能。

## 播放

- 音源：酷狗、酷狗概念版、网易云、B 站（视频 / 番剧 / BV / av / b23.tv）、YouTube、SoundCloud、HTTP 直链
- `/music play`：链接直播；关键词按玩家默认音源解析；`netease:`、`bilibili:`、`kugou:`、`ytsearch:`、`scsearch:` 前缀
- 队列 / 跳过 / 暂停 / 继续 / 停止，语音组内共享正在播放的会话与队列
- 音量 0-100、低音增强 0-200（15 段 EQ），按语音组共享
- 循环：顺序 / 单曲 / 列表，按语音组共享
- 直链预检：读取前 1 KiB，识别 403/404/网页/0 字节，失败缓存 60 秒
- `/music play`、`/music search` 每人 1 秒冷却

## 搜索与收藏

- `/music search` 按玩家音源搜索，结果带 `[播放]`、`[收藏]`
- 收藏目录：默认「我的喜欢」，可自建多个歌单
- `/music collect`、`/music like`、`/music favourites`
- `/music catalogue create|delete|play|add|list|remove`

## 账号

- `/music login` 查看状态
- `/music login netease|bilibili|kugou|kugouconcept` 扫码登录（网页二维码）
- `/music login <平台> status|logout`、`/music login logout`
- `/music login <平台> cookie <值>` Cookie 兜底
- 凭证持久化到 `config/simplevoicechatmusic/logins.json`，重启自动加载

## 界面

- `/music menu`：装了客户端模组 → 客户端 GUI；原版客户端 → Dialog 菜单
- 客户端 GUI：M 键打开，歌曲 / 进度 / 队列 / 音量 / 低音 / 循环 / 音源，输入框可直接播放
- Dialog 菜单：暂停 / 继续 / 跳过 / 停止 / 音量 / 低音 / 循环 / 音源 / 收藏 / 队列 / 网页 / 刷新
- 网页播放器：实时状态、16 段频谱、音频流代理（支持 Range）、二维码端点、`/api/rooms` `/api/now` `/api/spectra` `/api/queue` `/api/default`

## 其它

- Boss 栏进度、ActionBar 歌词（颜色 / 偏移 / 加粗可配）
- 每玩家偏好：音源、隐藏歌词、隐藏 Boss 栏、语言
- `/music lang auto|zh_cn|en_us`，聊天提示与客户端 GUI 中英双语
- 自动建组：名称 / 密码 / 持久化可配
- 管理员：`/music kill`（两次确认）、`/music register`
- `/svcmusic` 别名、完整 Tab 补全
- Gradle Wrapper，JDK 25 构建

## 已知限制

- 音频通道绑定发起播放的玩家，发起者退出后播放会停止
- 客户端 GUI 暂无独立的「收藏目录」子页，仍可用 `/music catalogue`
- 语音组音量 / 低音 / 循环共享，歌词与 Boss 栏隐藏仍是每玩家设置
- 未在真实 26.3 + Simple Voice Chat 双客户端环境做完整联调
