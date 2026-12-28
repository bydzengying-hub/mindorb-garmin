# Garmin Forerunner 255S「生理心力 + AI 随身助手」架构设计与实施蓝图

> **目标设备**：Garmin Forerunner 255S（国行/亚太版标准版，Device ID: `fr255s`）  
> **配对终端**：Android 智能手机（本地伴侣 App + 蓝牙代理桥接）  
> **文档状态**：设计蓝图待确认（确认后进入环境安装与代码脚手架搭建）

---

## 1. 项目定位与可行性结论

### 1.1 为什么不能纯手表独立实现，但双端联动完全可行？

OPPO 心力球（9.8g 领夹式 AI 硬件）与 Meta Muse Charm（独立 5G + 麦克风 + 摄像头 + 触屏 AI 终端）的核心能力依赖于**近场收音、长上下文语音转写和大模型记忆推理**。而 **Garmin Forerunner 255S** 是纯专业运动表架构：

| 维度 | Forerunner 255S (`fr255s`) 硬件与系统规格 | 对方案的约束与优势 |
| :--- | :--- | :--- |
| **屏幕显示** | 1.1 英寸 218×218 像素，64 色半透反射式 MIP 屏（非触控） | 阳光下常亮极省电，但无触控、色彩少，UI 必须高对比度且精简排版 |
| **物理按键** | 5 颗实体键（左三：`LIGHT`/`UP`/`DOWN`，右二：`START`/`BACK`） | **极佳的盲操体验**，适合不动声色地一键启动速记、会议打标 |
| **音频/影像** | 无麦克风、无扬声器、无摄像头（仅蜂鸣器 + 震动马达） | 无法独立录音与语音对话，语音采集必须由配对手机或蓝牙耳机承接 |
| **无线通信** | 蓝牙 BLE（标准版无 Wi-Fi），依赖 Garmin Connect Mobile (GCM) | 可通过 `makeWebRequest` 走蓝牙代理直连手机本机 `127.0.0.1` HTTP 服务 |
| **字库版本** | 国行/亚太版（APAC）原生自带中文字库 | 无需自打包中文字库，可直接渲染中文摘要、待办与复盘，大幅省内存 |
| **内存预算** | Glance 小组件 ~32 KB / 后台服务 ~32 KB / 前台 App ~128 KB | 必须控制单次 JSON 体积（`< 1 KB`），不能在手表端存长文本历史 |
| **生理传感器** | 第 4 代光学心率 + 全天压力 + Body Battery + HRV 状态 | **超越心力球与 Muse Charm 的核心优势**：可将生理心力与工作认知负载联动 |

### 1.2 最终产品定位

**「生理心力（Body Battery / 压力 / 心率）+ AI 随身助手联动」**：
- **FR255S 手表端**：充当随身**生理传感器 + 低打扰盲操遥控器 + 腕上状态显示与主动提醒终端**。
- **Android 手机伴侣端**：充当**语音采集器（混合按需：60 秒灵感速记 + 长会议录音）+ 本地记忆数据库（SQLite）+ AI 记忆串联与主动提醒大脑**。
- **隐私原则**：所有生理轨迹、对话摘要、待办承诺、复盘均**仅存储在手机本地 SQLite**；录音发往可配置云端 API 完成转写后**立即物理删除原音频文件（转完即删原音）**。

---

## 2. 系统总体架构

### 2.1 双端与云端架构图

```mermaid
flowchart LR
    subgraph Watch["Garmin FR255S 手表 (Monkey C)"]
        Glance["Glance 小组件 (32KB)"]
        App["交互主应用 (128KB)"]
        Bg["后台服务 (32KB, 15min)"]
        Sensors["SensorHistory (BodyBattery / Stress / HR)"]
        WatchStore["Application.Storage (<1KB 缓存)"]
        Sensors --> Bg
        Bg --> WatchStore
        Glance --> WatchStore
        App --> WatchStore
    end

    subgraph Bridge["本地蓝牙桥接 (免公网服务器)"]
        GCM["Garmin Connect Mobile BLE 代理"]
        SysNotify["Android 系统通知镜像"]
    end

    subgraph Phone["Android 伴侣 App (Kotlin + Jetpack Compose)"]
        FGS["前台防杀服务 (microphone + dataSync)"]
        HttpSrv["本地 HTTP 服务 (127.0.0.1:18765)"]
        Recorder["混合录音引擎 (手机麦 / 蓝牙耳机麦)"]
        Db["Room SQLite 本地记忆库"]
        ScoreEngine["心力综合评分引擎"]
        AlertEngine["克制型主动提醒引擎"]
        FGS --> HttpSrv
        FGS --> Recorder
        HttpSrv --> Db
        HttpSrv --> Recorder
        Recorder --> Db
        Db --> ScoreEngine
        ScoreEngine --> AlertEngine
        Db --> AlertEngine
    end

    subgraph Cloud["可配置云端 AI 接口 (转完即删原音)"]
        ModeA["模式 A: Gemini 原生多模态音频理解"]
        ModeB["模式 B: Whisper / 通义语音 ASR + OpenAI 兼容 LLM"]
    end

    App -- "makeWebRequest (JSON)" --> GCM
    Bg -- "makeWebRequest (Telemetry)" --> GCM
    GCM -- "http://127.0.0.1:18765/api/v1/*" --> HttpSrv
    AlertEngine -- "高价值时机触发" --> SysNotify
    SysNotify -- "蓝牙通知震动弹出" --> Watch
    Recorder -- "临时音频流 (完成后立刻 delete)" --> Cloud
    Cloud -- "结构化摘要 / 承诺 / 复盘 JSON" --> Db
```

### 2.2 核心业务时序图（按需录音 + 生理告警 + 每日复盘）

```mermaid
sequenceDiagram
    actor User as 用户
    participant Watch as FR255S 手表
    participant GCM as Garmin Connect (BLE代理)
    participant Phone as Android 伴侣 App
    participant Cloud as 云端 AI (ASR / LLM)

    Note over Watch,Phone: 场景 1：按下 START 一键灵感速记（60s 自动停止）
    User->>Watch: 下翻 Glance 按 START 进主屏，再按 START
    Watch->>GCM: POST /api/v1/record/toggle (mode=quick_memo)
    GCM->>Phone: 转发至 http://127.0.0.1:18765
    Phone->>Phone: 震动反馈 + 前台服务启动录音（含最新心力快照）
    Phone-->>Watch: {"ok":true,"recState":"quick_memo","elapsed":0}
    Note over Phone: 60 秒到达或用户再次短按 START 结束录音
    Phone->>Cloud: 上传临时音频，请求转写 + 提取摘要与待办承诺
    Cloud-->>Phone: 返回转写文本、1 句话摘要、提取的 commitments
    Phone->>Phone: 写入 Room SQLite，校验成功后立即删除本地原音频文件
    Phone->>GCM: 发送 Android 系统通知（秒出摘要 + 待确认承诺）
    GCM-->>Watch: 手腕震动弹出通知

    Note over Watch,Phone: 场景 2：后台生理数据同步与克制型心力预警
    Watch->>Phone: 后台每 15 分钟 POST /api/v1/telemetry
    Phone->>Phone: 计算综合心力分，检测是否满足「高压力 + 低身体电量」阈值
    alt 满足预警条件且未在冷却期
        Phone->>GCM: 推送「心力预警」通知（含呼吸/休息建议）
        GCM-->>Watch: 手腕轻微震动提醒
    end
    Phone-->>Watch: 返回精简最新状态（< 1KB）供 Glance 缓存展示
```

---

## 3. 手表端交互与视觉规范（FR255S 5 键盲操 + 218×218 MIP）

### 3.1 颜色与排版规范（针对 64 色 MIP 反射屏）

218×218 屏幕直径较小，必须避免小字号堆砌和多色渐变，统一采用**纯黑底 + 高对比度 4 色状态环**：

| 心力等级 | 综合心分数区间 | MIP 颜色常量 (`Graphics.COLOR_*`) | 视觉语义 |
| :--- | :--- | :--- | :--- |
| **充沛 / 心流** | `75 - 100` | `COLOR_GREEN` (`0x00FF00`) | 精力充足，适合深度创造与重要决策 |
| **平稳 / 可用** | `50 - 74` | `COLOR_BLUE` (`0x00AAFF`) | 正常推进日常事务 |
| **偏低 / 注意** | `25 - 49` | `COLOR_YELLOW` (`0xFFFF00`) | 建议切换轻任务或短暂休息 |
| **预警 / 透支** | `0 - 24` | `COLOR_RED` (`0xFF0000`) | 心力耗竭，避免高风险决策 |

- 字体均使用国行系统原生 `Graphics.FONT_TINY` / `FONT_SMALL` / `FONT_MEDIUM` / `FONT_NUMBER_HOT`（原生支持简体中文，不额外打包自定义字体）。

### 3.2 Glance 小组件设计（内存严格 `< 32 KB`）

- 布局（横条区域）：
  - 左侧：1 个实心彩色圆点/迷你圆环（心力球指示灯）。
  - 第一行：`心力 78 | 压 24`（仅从 `Application.Storage` 读取缓存数字，**Glance 视图本身绝不发起网络请求**）。
  - 第二行（单行状态截断）：待命时显示最新 AI 一句话焦点（如 `焦点: 15:00架构评审`）；录音中显示 `● 速记中 00:24` 或 `● 会议中 12:05`。

### 3.3 主应用 4 页盲操流（`UP`/`DOWN` 翻页，`START` 主操作，`BACK` 退出）

进入 App 后，默认停留在 **Page 1（灵感速记优先）**：

| 页面 | 名称 | 屏幕展示内容 | `START`（右上键）短按行为 | 辅助按键行为 |
| :--- | :--- | :--- | :--- | :--- |
| **Page 1** | **主屏 · 灵感速记** | 居中大号“心力球”圆环（数值+颜色）、身体电量/压力小字、当前录音状态、底部 1 行 AI 焦点 | **立即开始/停止「灵感速记」**（60s 自动停并转写） | 触发即震动 1 次确认；`DOWN` 切 Page 2 |
| **Page 2** | **会议长录音** | `会议录音` 标题、已录时长计时器 `00:00`、最近一次打标时间点 | **开始/停止「持续长录音」**（不限时，适合会议/对谈） | **长录音进行中，按 `LAP/BACK` 或页面内次级确认（按 `MENU/UP` 长按菜单或屏幕确认键）发送「重点时间戳标记」**（注：为了保留 `BACK` 返回表盘能力，推荐在录音中用 `UP`/`DOWN` 切到「打标记」或短按 `START` 弹出 2 项极简菜单：`[继续并打重点标]` / `[结束会议录音]`，防误触且零学习成本） |
| **Page 3** | **AI 焦点与承诺** | 最多展示 3 条来自手机的待确认/待办承诺卡片（如 `[ ] 周五前发方案给李工`），支持 `UP`/`DOWN` 焦点或翻页 | **确认/勾选当前焦点承诺已完成**（调用 `ack` 接口并震动） | 若无待办，显示「今日已清空 / 查看手机复盘」 |
| **Page 4** | **一键状态打标** | 4 个快捷主观状态标签列表：`1.高光心流`、`2.精力消耗`、`3.踩坑复盘`、`4.需要休息` | **记录该标签 + 关联当前时刻生理快照**，写入手机时间线 | `UP`/`DOWN` 切换选中的标签项 |

> **按键防误触优化细节（Page 2 会议录音中）**：长会议期间最怕误按 `BACK` 退出 App 或误按 `START` 提前终止录音。设计上，当处于 `meeting` 录音状态时，短按 `START` 弹出 2 选 1 的原生 `Menu2`（`1. 打重点标记` / `2. 结束并转写`），既能盲操打标，又能彻底防止误触停录。

### 3.4 后台定时服务 (`Background.ServiceDelegate`)

- 使用 `Background.registerForTemporalEvent(new Time.Duration(15 * 60))` 每 **15 分钟**唤醒一次（可在设置中调为 5~30 分钟）。
- **严格安全读取 `Toybox.SensorHistory`**：
  - 每次读取前检查 `Toybox has :SensorHistory` 及 `Toybox.SensorHistory has :getBodyBatteryHistory` / `:getStressHistory` / `:getHeartRateHistory`。
  - 迭代样本时强制判空 `if (sample != null && sample.data != null)`，防止用户摘表、游泳或无数据窗口导致崩溃。
- 采集最近 15 分钟内的 Body Battery 最新值、Stress 均值/峰值、静息/当前心率后，调用 `POST /api/v1/telemetry`，将服务端返回的精简状态 JSON（严格控制在 `< 1 KB`）通过 `Background.exit(data)` 交给主进程写入 `Application.Storage`。

---

## 4. 本地 HTTP 桥接协议规范 (`http://127.0.0.1:18765/api/v1`)

### 4.1 协议设计铁律（针对 Garmin Connect BLE 代理）

1. **明文 `127.0.0.1` 例外规则**：Garmin Connect Android 端默认禁止非 HTTPS 请求（会报 `-1001 SECURE_CONNECTION_REQUIRED`），但对 `http://127.0.0.1:<port>` 与 `http://localhost:<port>` 放行纯 HTTP。服务端必须监听 `127.0.0.1:18765`（不绑定 `0.0.0.0` 避免暴露局域网）。
2. **纯 JSON 载荷与字段精简**：`Content-Type` 固定为 `application/json; charset=utf-8`，响应体尽量 `< 1 KB`，避免 BLE 分包超时和手表内存溢出。
3. **严格回调签名（SDK 4.2+）**：Monkey C 接收回调必须使用严格类型注解：
   ```monkeyc
   function onReceive(responseCode as Number, data as Dictionary or String or Null) as Void
   ```
4. **轻量鉴权**：所有请求头携带 `X-MindOrb-Token: <local_shared_secret>`（在手表 App 设置与手机 App 内核对，防止手机上其他本地进程误调用）。

### 4.2 接口列表与 JSON Schema

#### 1) `GET /api/v1/status` — 拉取当前最新心力状态、录音状态与焦点列表
- **调用时机**：打开手表主 App 时触发一次刷新。
- **Response (`200 OK`)**：
```json
{
  "score": 76,
  "level": "flow",
  "bb": 72,
  "stress": 26,
  "recState": "idle",
  "recSec": 0,
  "focus": "15:00 架构评审前梳理核心风险",
  "todos": [
    { "id": 104, "title": "周五前发接口文档给王总" },
    { "id": 105, "title": "晚间整理今日踩坑复盘" }
  ],
  "ts": 1797234800
}
```
> 说明：`recState` 取值为 `"idle"` | `"quick_memo"` | `"meeting"`。

#### 2) `POST /api/v1/record/toggle` — 切换录音或触发状态打标
- **Request**：
```json
{
  "action": "toggle",
  "mode": "quick_memo",
  "bb": 72,
  "stress": 26,
  "hr": 74
}
```
  - `action`: `"toggle"`（启停录音） | `"tag"`（Page 4 快捷状态打标）
  - `mode`: `"quick_memo"`（60 秒自动停） | `"meeting"`（长录音） | `"flow"` / `"drain"` / `"lesson"` / `"rest"`（当 `action="tag"` 时）
- **Response (`200 OK`)**：
```json
{
  "ok": true,
  "recState": "quick_memo",
  "sessionId": 42,
  "recSec": 0,
  "msg": "速记已开始"
}
```

#### 3) `POST /api/v1/bookmark` — 会议录音期间打重点时间戳标记
- **Request**：
```json
{
  "sessionId": 42,
  "label": "重点标记",
  "bb": 65,
  "stress": 48
}
```
- **Response (`200 OK`)**：
```json
{
  "ok": true,
  "offsetSec": 742,
  "count": 3
}
```

#### 4) `POST /api/v1/commitments/{id}/ack` — 腕上勾选完成某项承诺/待办
- **Request**：`{ "done": true }`
- **Response (`200 OK`)**：
```json
{
  "ok": true,
  "remaining": 1
}
```

#### 5) `POST /api/v1/telemetry` — 后台 15 分钟生理遥测上报
- **Request**：
```json
{
  "bb": 70,
  "stressAvg": 28,
  "stressMax": 45,
  "hr": 71,
  "ts": 1797235700
}
```
- **Response (`200 OK`)**：返回与 `/api/v1/status` 相同的精简状态体（直接覆盖写入手表 `Application.Storage`）。

### 4.3 离线与错误码容错策略

| Connect IQ 错误码 | 含义 | 手表端处理逻辑 |
| :--- | :--- | :--- |
| `-104` | 手机蓝牙未连接 (`BLE_CONNECTION_UNAVAILABLE`) | 顶部显示红色离线图标，保留上次缓存数据展示；若是状态打标，暂存本地队列待下次连接补发 |
| `-2` / `-300` | 请求超时 / GCM 代理无响应（手机端伴侣服务被杀或未启动） | 提示「请打开手机 MindOrb 服务」，不崩溃 |
| `-1001` | 未走允许的明文通道（URL 非 `127.0.0.1`） | 开发期配置校验，确保固定 `http://127.0.0.1:18765` |

---

## 5. 心力评分模型、SQLite 数据表与主动提醒引擎

### 5.1 「生理 + 认知」复合心力评分模型（0–100）

区别于单纯显示 Garmin 身体电量，本项目的“心力值”结合**生理底座**与**当日认知负荷**：

```text
生理基线分 = 0.70 × BodyBattery + 0.30 × (100 - 最近1小时平均Stress)
认知负荷修正 =
  - 当日长会议累计时长惩罚（每满 60 分钟 -4 分，上限 -15 分）
  - 未完成高优先级承诺堆积惩罚（每条超期未处理 -3 分，上限 -10 分）
  - 主观打标修正（最近 2 小时内标记「高光心流」+5，「精力消耗/需要休息」-8）

综合心力分 = clamp(round(生理基线分 + 认知负荷修正), 0, 100)
```

### 5.2 Android 本地 Room SQLite 数据表设计

所有个人认知数据、情绪记录与复盘历史仅落盘在手机本地 SQLite（支持一键导出 Markdown / JSON 备份）：

1. **`telemetry_samples`（生理遥测表）**
   - `id` (PK), `timestamp` (LONG, index), `body_battery` (INT?), `stress_avg` (INT?), `stress_max` (INT?), `heart_rate` (INT?), `composite_score` (INT)
2. **`voice_sessions`（语音记忆会话表）**
   - `id` (PK), `mode` (`quick_memo` / `meeting`), `start_ts` (LONG), `end_ts` (LONG?), `duration_sec` (INT), `audio_deleted` (BOOLEAN, 必须最终为 `true`), `transcript` (TEXT), `summary` (TEXT), `energy_impact` (TEXT: `positive`/`neutral`/`draining`), `start_bb` (INT?), `end_bb` (INT?), `status` (`recording`/`pending_ai`/`done`/`failed_retry`)
3. **`bookmarks`（重点标记与主观状态打标表）**
   - `id` (PK), `session_id` (FK nullable, 会议内打标则关联，独立打标为 null), `tag_type` (`highlight`/`flow`/`drain`/`lesson`/`rest`), `offset_sec` (INT?), `created_ts` (LONG), `bb` (INT?), `stress` (INT?), `note` (TEXT?)
4. **`commitments`（承诺与待办表）**
   - `id` (PK), `session_id` (FK nullable), `title` (TEXT, <= 24字用于手表展示), `detail` (TEXT), `due_ts` (LONG?), `status` (`pending`/`done`/`dismissed`), `created_ts` (LONG), `completed_ts` (LONG?)
5. **`memory_notes`（认知记忆串联节点）**
   - `id` (PK), `topic_tags` (TEXT JSON), `content` (TEXT), `related_session_ids` (TEXT JSON), `created_ts` (LONG)
6. **`daily_reviews`（每日心力与决策复盘表）**
   - `date_key` (PK, `YYYY-MM-DD`), `avg_score` (INT), `min_bb` (INT), `total_voice_min` (INT), `ai_review_md` (TEXT), `key_patterns` (TEXT), `created_ts` (LONG)

### 5.3 AI 接入层与「转完即删原音」隐私状态机

提供统一 `AiProcessor` 接口，用户可在手机 App 设置页自由切换两种云端模式，并支持测试连通性：

- **模式 A（推荐，单次请求最简）：Gemini 原生多模态音频理解**
  - 直接将录音文件（M4A/AAC）+ 提示词（附带当前生理状态与近 7 天关键词记忆摘要）发给 Gemini API，一步输出结构化 JSON：`{ transcript, summary, commitments[], topic_tags[], energy_impact }`。
- **模式 B（任意国内/国际模型自由组合）：ASR + OpenAI 兼容 LLM**
  - 先调 Whisper / 阿里云通义 Paraformer / 豆包 ASR 将音频转成文字；再将文本 + 记忆上下文发给任意 OpenAI 兼容接口（DeepSeek / 通义千问 / OpenAI / 本地 Ollama 等）提炼摘要、承诺与串联记忆。
- **物理删音安全门（Safety Gate）**：
  - 只有当 **AI 返回解析成功且已成功 `COMMIT` 写入 Room SQLite** 后，才执行 `audioFile.delete()` 并把 `voice_sessions.audio_deleted` 置为 `true`。
  - 若当时手机断网或 API 报错，会话标记为 `failed_retry`，保留加密/私有目录下的临时音频并在网络恢复后由 `WorkManager` 自动重传，**重传成功后再删除**，确保不丢灵感也不留原声隐患。

### 5.4 主动提醒引擎（克制型一期默认 + 二期高频搭子预留）

通过 Android `NotificationCompat` 发送至独立通知渠道（确保 Garmin Connect 勾选同步该 App 通知），手腕即可震动并直接看到完整中文卡片：

| 阶段 | 触发规则 | 默认开关 | 冷却与防打扰机制 |
| :--- | :--- | :--- | :--- |
| **一期 · 时机 1** | **录音结束秒出摘要**：速记或会议转写完成时推送 1 句话摘要 + 识别到的承诺数 | **开启** | 仅在用户主动录音结束后触发 1 次 |
| **一期 · 时机 2** | **心力耗竭预警**：连续 2 个遥测窗口（~30 分钟）满足 `Stress >= 65` 且 `BodyBattery <= 25`（且非运动状态） | **开启** | 触发后进入 **3 小时冷却期**；夜间免打扰时段（默认 23:00–07:30）静音 |
| **一期 · 时机 3** | **每日心力复盘**：每天固定时间（默认 `21:30`）汇总全天生理曲线 + 录音记忆 + 未完成承诺，生成 3 句复盘并推送 | **开启** | 每日 1 次定时任务 |
| **二期 · 预留 1** | **承诺到期提醒**：当某条 `commitment` 临近 `due_ts` 且仍为 `pending` 时主动推送 | 预留关闭 | 架构层已建 `ReminderPlugin` 接口，App 设置页一键开启 |
| **二期 · 预留 2** | **会前记忆串联简报**：识别日历会议或连续进入同类话题时，推送上次相关决策的历史教训 | 预留关闭 | 需授权读取日历后在设置页启用 |

---

## 6. 代码仓库目录规划

后续确认启动编码后，将在当前工作区 `c:\Antigravity\project\energy meter` 下采用双端 Monorepo 结构组织代码：

```text
c:\Antigravity\project\energy meter\
├── DESIGN_BLUEPRINT.md              # 本文档（架构与实施蓝图）
├── watch-garmin/                    # Garmin FR255S Connect IQ 工程 (Monkey C)
│   ├── manifest.xml                 # 目标设备 fr255s、权限 (Communications, Background, SensorHistory)
│   ├── monkey.jungle                # 构建配置
│   ├── resources/
│   │   ├── strings/strings.xml
│   │   └── drawables/launcher_icon.png
│   └── source/
│       ├── MindOrbApp.mc            # 入口：区分主进程与后台进程 (getServiceDelegate)
│       ├── MindOrbGlance.mc         # 32KB 极简 Glance 小组件视图
│       ├── MindOrbBgService.mc      # 15min 后台 SensorHistory 采集与上报
│       ├── MindOrbView.mc           # 4 页主屏幕绘制（心力球环 / 会议 / 待办 / 打标）
│       ├── MindOrbDelegate.mc       # 5 键盲操交互与 Menu2 会议防误触菜单
│       └── LocalApiClient.mc        # 127.0.0.1:18765 通信封装与 Storage 缓存
└── phone-android/                   # Android 伴侣 App 工程 (Kotlin + Jetpack Compose)
    ├── build.gradle.kts
    ├── app/src/main/
    │   ├── AndroidManifest.xml      # 权限：RECORD_AUDIO, FOREGROUND_SERVICE_MICROPHONE, INTERNET, POST_NOTIFICATIONS
    │   └── java/com/mindorb/companion/
    │       ├── service/
    │       │   ├── MindOrbForegroundService.kt  # 常驻前台服务（含嵌入式 Ktor/NanoHTTPD 本地服务器）
    │       │   └── AudioRecorderManager.kt      # M4A 录音 + 60s 速记定时 + 蓝牙耳机路由
    │       ├── data/
    │       │   ├── db/                          # Room 数据库、Entity 与 DAO
    │       │   └── prefs/                       # API Key / 模型端点 / Token 安全存储
    │       ├── ai/
    │       │   ├── AiProcessor.kt               # 统一 AI 处理接口
    │       │   ├── GeminiAudioProcessor.kt      # 模式 A：Gemini 原生音频理解
    │       │   └── OpenAiCompatProcessor.kt     # 模式 B：ASR + OpenAI 兼容文本大模型
    │       ├── engine/
    │       │   ├── EnergyScoreEngine.kt         # 生理 + 认知复合心力计算
    │       │   └── ProactiveAlertEngine.kt      # 3 大克制提醒 + 二期插件插槽
    │       └── ui/                              # Compose 界面：心力时间线、记忆检索、每日复盘、API 与协议配置
```

---

## 7. Windows 本地环境搭建与真机侧载全指南

经检查，当前这台 Windows 电脑尚未安装 Java JDK、VS Code、Garmin Connect IQ SDK 与 Android SDK。由于本项目**自用无需上架 Garmin Connect IQ 商店**，整套编译与真机安装均可完全在本地完成。

### 7.1 Garmin Connect IQ 开发与 USB 侧载步骤（FR255S）

1. **安装 JDK 17（或 JDK 11+）**
   - 下载安装 Eclipse Temurin JDK 17（Windows x64 MSI），确保环境变量 `JAVA_HOME` 生效、终端可执行 `java -version`。
2. **安装 Visual Studio Code 与 Monkey C 插件**
   - 安装 VS Code，在扩展商店搜索并安装 Garmin 官方的 **`Monkey C`** 扩展。
3. **安装 Connect IQ SDK Manager 与 FR255S 设备包**
   - 前往 Garmin Connect IQ 开发者官网下载 Windows 版 **SDK Manager**（需免费注册一个 Garmin 开发者账号登录）。
   - 在 SDK Manager 中：
     - **SDKs 标签页**：下载最新的稳定版 Connect IQ SDK（如 `7.x` 或 `8.x`）并设为 `Active`。
     - **Devices 标签页**：勾选并下载 **`Forerunner 255S`**（务必确认下载的是 `fr255s`，若要同时测试可选 `fr255sm`）。
4. **生成本地开发者签名密钥（一次生成终身使用）**
   - 在 VS Code 中按 `Ctrl+Shift+P`，运行 `Monkey C: Generate a Developer Key`，保存为 `developer_key.der`（勿泄露或删除，后续重新编译覆盖安装需用同一把密钥）。
5. **编译并在模拟器 / 真机运行**
   - **模拟器调试**：按 `F5` 选择 `fr255s` 即可在电脑屏幕上模拟 5 颗实体键与 `SensorHistory` / `127.0.0.1` 请求。
   - **USB 真机侧载（免商店审核）**：
     1. VS Code 执行 `Monkey C: Build for Device`，选择 `fr255s`，输出 `MindOrb.prg`。
     2. 用 Garmin 原装充电数据线将 FR255S 连接到电脑（电脑上会识别为便携设备/U 盘，路径类似 `Forerunner 255S\Internal Storage\GARMIN\APPS\`）。
     3. 将 `MindOrb.prg` 复制进 `GARMIN\APPS\` 目录，安全弹出并拔掉数据线。
     4. 手表端等待几秒重新加载后，长按表盘 `DOWN` 进入小组件列表，按 `UP` 找到「编辑」即可将 `心力球` 添加进 Glance。

### 7.2 Android 开发环境与手机防杀配置步骤

1. **安装 Android Studio（自带 Android SDK 与 ADB）**
   - 安装最新版 Android Studio，在 SDK Manager 中勾选 Android 14/15 SDK（API 34/35）及 `Android SDK Platform-Tools`（提供 `adb` 命令）。
2. **手机开启 USB 调试并安装 APK**
   - 手机进入 `设置 → 关于手机` 连续点击版本号打开「开发者模式」，开启 `USB 调试`。
   - 数据线连电脑，在工程目录执行 `./gradlew installDebug`（或用 Android Studio 直接点击 Run），即可安装伴侣 App。
3. **Android 端必须完成的 3 项稳定性设置（极重要）**
   - **电池优化白名单（两个 App 都要加）**：在手机电池设置中，同时将 **`MindOrb 伴侣`** 和 **`Garmin Connect`** 设为**「不受限制 / 允许后台高耗电 / 锁定后台」**，否则国内手机系统息屏 10 分钟后会断开 BLE 代理导致 `127.0.0.1` 请求超时。
   - **Garmin Connect 智能通知授权**：打开 Garmin Connect App → `设置 → 通知 → 应用通知`，确保开启了 **`MindOrb 伴侣`** 的通知转发权限，手表才能收到 AI 摘要、心力预警和每日复盘推送。
   - **麦克风与通知权限**：首次启动 `MindOrb 伴侣` 时授予 `麦克风`、`蓝牙连接`（用于路由蓝牙耳机麦）与 `发送通知` 权限。

---

## 8. 关键技术坑位与分阶段实施路线图

### 8.1 实操中最容易踩的 4 个坑及规避方案

1. **国内 Android 厂商后台杀进程导致 `makeWebRequest` 失败（错误码 `-2` 或 `-104`）**
   - *规避*：伴侣 App 必须启用带常驻通知栏的前台服务（`foregroundServiceType="microphone|dataSync"`），显示实时心力摘要；同时手机无网时部分旧版 GCM 的 `127.0.0.1` 本地回环路由偶发异常，需提示保持网络或做手表端容错重试。
2. **FR255S Glance 与后台服务内存只有 32 KB**
   - *规避*：`MindOrbGlance.mc` 和 `MindOrbBgService.mc` 绝不加载大数组、不存历史记录、不放复杂图片；后台接口返回包控制在 500 字节以内。
3. **按需录音期间蓝牙耳机切换失败**
   - *规避*：Android 录音模块默认优先检测当前是否有已连接的 `SCO / BLE` 语音耳机，支持在设置中一键切换「优先蓝牙耳机收音」或「强制使用手机麦克风」。
4. **网络异常导致原音频误删**
   - *规避*：严格采用「转写 + SQLite 事务提交成功后才 `delete()`」策略，并加上 `WorkManager` 离线补传队列。

### 8.2 分阶段实施路线图

| 阶段 | 里程碑目标 | 交付验证标准 |
| :--- | :--- | :--- |
| **Phase 1: MVP 链路闭环** | 跑通「手表按键 ↔ Android 本地服务 ↔ AI 速记摘要回传手腕」 | 1. 手表 Glance 展示模拟/真实 Body Battery<br>2. 手表按 `START` 成功拉起手机 60s 速记<br>3. 转写完成自动删原音，手表震动弹出 AI 摘要通知 |
| **Phase 2: 完整四页交互与心力引擎** | 完成后台 15 分钟遥测上报、复合心力计算、会议长录音打标、4 项状态打标、待办勾选、每日 `21:30` 自动复盘与心力耗竭预警 | 1. 手表脱离 IDE 独立运行 24 小时无内存溢出<br>2. 手机 App 可查看完整心力时间线、记忆列表与每日复盘报告<br>3. 冷却与夜间免打扰机制生效 |
| **Phase 3: 体验打磨与二期扩展（按需开启）** | 开启可选的「高频工作搭子」插件（承诺到期提醒、会前历史记忆简报）、数据 Markdown 导出与多模型快捷切换 | 设置页可一键在「克制型」与「高频工作搭子」之间切换 |

---

## 下一步行动

请确认以上蓝图是否符合你的预期（如有任何需要增删的功能或调整的按键/提醒逻辑请直接告诉我）。确认后，我将引导你完成本地环境安装，并正式开始创建 `watch-garmin` 和 `phone-android` 双端工程代码。
