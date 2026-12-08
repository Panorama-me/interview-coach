# 面试练习室

面向计算机专业学生的 AI 模拟面试与能力提升系统，按第十七届服创大赛 A05 赛题设计。系统覆盖 **Java 后端**和 **Web 前端**两个岗位，各有 20 道题，涵盖技术知识、项目深挖、场景分析和行为面试。学生可以用文字或语音作答，查看带原话和知识库引用的报告，再按短板进行专项复练。

**技术栈**　Vue 3 · Vite · Java 21 · Spring Boot · PostgreSQL 17 · pgvector · Flyway · 阿里云百炼

[快速启动](#快速启动) · [代码架构](#代码架构) · [数据流](#数据流) · [数据库与会话状态](#数据库与会话状态) · [API 接口](#api-接口) · [开发和验证](#开发和验证) · [答辩讲解顺序](#答辩讲解顺序)

## 快速启动

需要 JDK 21、Maven 3.8+ 和 Node.js 20.19+ 或 22.12+。模型调用需要联网访问百炼。

1. 将 `.env.example` 复制为 `.env.local`。使用华北 2（北京）的普通百炼 API Key 时，仅需填写 `DASHSCOPE_API_KEY`。需要业务空间专属域名时填写 `DASHSCOPE_WORKSPACE_ID`，也可填写只含协议和域名的 `DASHSCOPE_BASE_URL`。
2. 双击 [start.cmd](start.cmd)。脚本会准备 PostgreSQL 和 pgvector、构建前后端并打开浏览器。默认访问 [本地工作台](http://127.0.0.1:8090/)。
3. 选择岗位或在知识库进入专项练习，完成作答后查看报告。修改本机模型配置后，在项目根目录执行 `.\start.cmd -SkipBuild -Restart` 重新加载。

重复启动会复用正在运行的本项目实例。首选端口被其他程序占用时，脚本会尝试随后的 10 个端口。启动日志在 `.runtime/backend-<端口>.log` 和对应的 `.error.log` 中。

| 配置项 | 默认值或用途 |
| --- | --- |
| `DASHSCOPE_API_KEY` | 百炼普通 API Key。由 Spring Boot 读取 |
| `DASHSCOPE_WORKSPACE_ID` | 可选，选择北京业务空间专属网关 |
| `DASHSCOPE_BASE_URL` | 可选，指定与 Key 对应的地域网关。优先于业务空间 ID |
| `INTERVIEW_PORT` | `8090` |
| `INTERVIEW_DB_URL` | `jdbc:postgresql://127.0.0.1:55432/interview_coach` |
| `INTERVIEW_DB_USER` / `INTERVIEW_DB_PASSWORD` | 连接自有 PostgreSQL 时按实际账号设置 |

Windows 便携数据库数据位于 `%LOCALAPPDATA%\InterviewCoach\pgdata`。使用 Docker 时，可在项目根目录运行 `docker compose up -d`，并在 `.env.local` 明确指定该容器映射后的 `INTERVIEW_DB_URL`，再启动应用。

## 代码架构

```mermaid
flowchart LR
    Browser["Vue 浏览器界面"] -->|"/api · JSON 或 WAV 上传"| Api["Spring Boot REST"]
    Api --> Service["会话、检索、语音与异步报告"]
    Service -->|"JDBC / SQL"| Postgres[("PostgreSQL + pgvector")]
    Service -->|"HTTPS"| Bailian["阿里云百炼模型"]
    Markdown["Markdown 岗位知识库"] -->|"启动时导入"| Service
```

源码按 `frontend/` 和 `backend/` 分开。发布时，Maven 将 Vue 的构建产物打包进 Spring Boot JAR，由一个本地端口同时提供页面与 REST 接口。开发时可分别启动 Vite 和 Spring Boot，Vite 将 `/api` 转发给后端。

```text
interview-coach/
├─ frontend/
│  ├─ src/App.vue                    # 主导航、页面切换、应用初始化
│  ├─ src/views/                     # 首页、面试会话、报告、历史、知识库
│  ├─ src/api.js                     # 同源 REST 请求与错误处理
│  ├─ src/useInterviewAudio.js       # 录音、转写和麦克风资源释放
│  ├─ src/useQuestionSpeech.js       # 当前题自动播报、播放状态和浏览器回退
│  ├─ src/InterviewerPanel.vue       # 虚拟面试官及播报、倾听动效
│  ├─ src/audio.js                   # 重采样并编码成单声道 WAV
│  ├─ src/GrowthChart.vue            # 同岗位历次评分折线图
│  └─ vite.config.js                 # 开发服务器与 API 代理
├─ backend/
│  ├─ pom.xml                        # Maven 依赖与 JAR 打包
│  ├─ src/main/java/cn/interview/coach/
│  │  ├─ InterviewApplication.java  # Spring Boot 入口与调度启用
│  │  ├─ InterviewApi.java          # REST 接口、参数校验、浏览器身份
│  │  ├─ Interviews.java            # 会话状态、作答事务、语音入口和历史
│  │  ├─ Catalog.java               # 岗位量表、题库导入、向量索引和混合检索
│  │  ├─ ReportJobs.java            # 任务领取、评分校验、报告与复练计划
│  │  ├─ Bailian.java               # 百炼五种模型的 HTTP 适配
│  │  └─ AudioMetrics.java          # WAV 校验、语速、停顿和录音质量指标
│  ├─ src/main/resources/           # 应用配置与 Flyway 迁移
│  └─ src/test/                     # 音频测试和端到端接口测试
├─ knowledge-base/                   # Java 后端与 Web 前端题库、评分要点和范例
├─ docs/                             # 项目概要、详细方案与答辩材料
├─ compose.yml                       # 可选的 PostgreSQL 容器配置
└─ start.cmd                         # Windows 一键启动入口
```

| 前端页面 | 数据与组件职责 |
| --- | --- |
| [HomeView](frontend/src/views/HomeView.vue) | 显示岗位和最近练习，通过 `App.vue` 创建面试 |
| [SessionView](frontend/src/views/SessionView.vue) | 按会话 ID 读取进度，根据会话状态切换答题表单和报告，并在等待报告时轮询 |
| [InterviewForm](frontend/src/views/InterviewForm.vue) | 管理当前回答和请求号，提交文字或已校对的录音转写 |
| [ReportView](frontend/src/views/ReportView.vue) | 展示评分、原话、知识库依据、语音指标和专项复练入口 |
| [HistoryView](frontend/src/views/HistoryView.vue) | 按岗位与评分维度查看成长趋势，通过历史记录恢复会话 |
| [KnowledgeView](frontend/src/views/KnowledgeView.vue) | 读取岗位知识条目、浏览参考资料、更新向量索引 |

后端可以从 [InterviewApi.java](backend/src/main/java/cn/interview/coach/InterviewApi.java) 开始读。控制器验证输入，将会话和知识库请求分别交给 [Interviews.java](backend/src/main/java/cn/interview/coach/Interviews.java) 与 [Catalog.java](backend/src/main/java/cn/interview/coach/Catalog.java)。面试结束后，[ReportJobs.java](backend/src/main/java/cn/interview/coach/ReportJobs.java) 从数据库领取待评估任务。业务模块用 Spring JDBC 访问 PostgreSQL，统一通过 `Bailian.java` 调用模型。

## 数据流

### 1. 初始化、开始面试与恢复进度

1. `App.vue` 读取 `GET /api/status` 和 `GET /api/roles`。第一次访问状态接口时，服务端为当前浏览器设置 HttpOnly 的 `interview_owner` Cookie，用于查询本机匿名练习记录。
2. 选择岗位时，前端发送 `POST /api/sessions`，包含 `role` 和可选的 `topic`。正式面试从该岗位的题库生成四道主问题，涵盖四种题型。专项面试只选指定考点。
3. 后端将题目顺序、当前题、轮次和版本号写入 `interview_session`，前端使用返回的 ID 进入 `#session/{id}`。刷新后，`SessionView.vue` 调用 `GET /api/sessions/{id}`，用数据库里的状态恢复页面。

### 2. 文字作答与动态追问

```mermaid
sequenceDiagram
    participant Vue as InterviewForm
    participant Boot as Spring Boot
    participant DB as PostgreSQL
    participant Model as 百炼对话模型
    Vue->>Boot: 提交 text、requestId、version
    Boot->>DB: 查询会话和已提交请求
    opt 当前主问题可追问
        Boot->>Boot: 检索同岗位知识和评分要点
        Boot->>Model: 题干、答案、知识和最近作答
        Model-->>Boot: FOLLOW_UP 或 NEXT
    end
    Boot->>DB: 锁定会话行并复核版本与请求号
    Boot->>DB: 写本轮作答并推进状态
    Boot-->>Vue: 最新会话及题干或评估状态
```

`requestId` 为每次作答生成，重试保留原请求号。数据库对 `(session_id, request_id)` 设置唯一约束，重复提交会返回最新会话。`version` 用来防止旧页面重复推进。同一道主问题最多追问一次。对话模型先在事务外提出下一步，后端再短暂锁定会话写入作答，避免在等待模型期间长时间持锁。最后一题结束后自动进入评估。

### 3. 录音转写、表达指标与题目播报

- **录音转写**　`useInterviewAudio.js` 使用浏览器麦克风获取录音，`audio.js` 转成 16 kHz、16 位单声道 PCM WAV，以表单字段 `audio` 上传到 `POST /api/sessions/{id}/transcribe`。`AudioMetrics.java` 检查 WAV 格式和时长，并计算长停顿与录音质量。百炼返回转写文本及情感标签，后端结合字符数和音频时长估算语速。
- **校对并提交**　后端把转写和指标写入 `speech_transcript`，向前端返回转写 ID。学生校对后，前端提交最终文字及 `transcriptId`。后端校验该转写属于当前会话且尚未使用，在同一事务内记录使用时间，并把语音指标关联到这轮回答。应用的数据库保存转写及指标，原始音频只用于转写请求。
- **题目播报**　进入首题、下一题或追问时，前端按会话 ID 和 `version` 请求播报。后端从会话读取当前题，调用百炼语音合成并返回播放地址。页面复用同一轮已取得的地址，播放状态驱动虚拟面试官动效。浏览器限制自动播放时，点击「开启语音播报」即可播放当前题。开始录音、提交或离开答题时，页面停止当前播报。

### 4. 本地知识库导入与混合检索

- **写入**　应用启动时，`Catalog.java` 读取 `knowledge-base/java.md` 和 `knowledge-base/web.md`。每条记录按题目 ID 更新 `question` 与 `knowledge`，保存评分要点、参考回答和资料来源。内容变化会清除旧向量。
- **建立索引**　应用启动后尝试为缺失向量或向量模型 ID 变化的条目重新向量化。知识库页面也可手动执行 `POST /api/knowledge/index`。后端将条目标题和正文交给百炼，向量写入 `knowledge.embedding`，维度为 **1024**。
- **读取**　追问或评分时，以当前考点、题干和学生回答构造查询。岗位过滤后，分别用关键词重合度和 pgvector 余弦距离取候选，每路最多 8 条。通过倒数排名融合排序，保留题目自带的知识条目，再补最多 2 条相关条目。向量接口异常时，仍可通过关键词取得参考资料。
- **返回证据**　系统把检索片段提供给对话与评分模型。写入报告前，后端只保留本题候选中实际存在的引用 ID，页面可展示知识点和来源。

### 5. 异步评分与报告生成

1. 学生完成最后一题，或在作答后主动结束面试，会话变为 `QUEUED`。面试接口返回会话状态，评分由后台任务执行。`ReportJobs.java` 定时使用 `FOR UPDATE SKIP LOCKED` 从数据库领取任务，将状态变为 `RUNNING`。
2. 任务按主问题聚合回答和检索证据，使用 JSON Schema 向百炼请求逐轮评分、亮点、待补充项和改进建议。
3. 后端校验作答编号和 0–100 的分数区间，验证引文与来源。如模型给出的原话无法匹配回答，后端截取真实回答作为展示片段。每项能力先对同一主问题的主答与追问评分取均值，再对各主问题取均值，最后按岗位权重汇总。
4. 报告写入 `interview_report`，并在同一事务内将会话标记为 `COMPLETE`。页面轮询会话详情，在报告就绪后切换到报告页面。失败时返回 `FAILED` 和错误原因，可重试。任务超过 15 分钟仍在运行时可重新领取，写结果时校验领取版本。

| 评分维度 | Java 后端 | Web 前端 |
| --- | ---: | ---: |
| 技术正确性 | 35% | 28% |
| 知识深度 | 25% | 20% |
| 逻辑严谨性 | 15% | 17% |
| 沟通表达 | 10% | 15% |
| 岗位匹配度 | 15% | 20% |

语音报告单独展示平均语速、长停顿、自信表达训练指数和模型返回的情感标签。自信表达训练指数结合语音作答的沟通得分和停顿连续性。使用纯文字作答时，报告将语音维度标为未测。

### 6. 历史、成长曲线与专项复练

- `GET /api/sessions` 从会话与报告中返回当前浏览器最近 100 条记录，包含岗位、状态、综合得分与维度得分。前端按所选岗位从已完成记录中绘制最近 10 场的趋势，可切换总分或单项维度。
- 生成报告时，后端根据当前场次和最近 5 份同岗位报告，按考点统计各场均分。低分考点优先进入计划，最多推荐 3 项，并关联本地学习资料。点击「专项复练」会带着岗位和考点创建单题会话，再走同样的作答与评估流程。

### 百炼调用分工

| 环节 | 默认模型 | 主要输入与输出 |
| --- | --- | --- |
| 动态追问 | `qwen3.8-flash` | 题干、评分要点、回答与最近上下文 → 追问或换题指令 |
| 评分报告 | `qwen3.7-plus` | 逐轮回答、岗位标准、检索证据 → 结构化评分与建议 |
| 向量化 | `qwen3.7-text-embedding-flash` | 知识条目或查询文本 → 1024 维向量 |
| 语音识别 | `qwen3-asr-flash` | WAV 音频 → 转写文字和情感标签 |
| 语音合成 | `qwen3-tts-flash` | 当前题干 → 音频播放 URL |

## 数据库与会话状态

Flyway 在启动时应用 [数据库迁移](backend/src/main/resources/db/migration)，表关系以 SQL 为准。

| 数据表 | 保存的内容和关联 |
| --- | --- |
| `question` | 岗位、题型、考点、难度、题干和评分要点 |
| `knowledge` | 以题目 ID 关联 `question`，保存知识条目、来源、向量和向量模型 |
| `interview_session` | 浏览器身份、岗位、题序、当前题、追问次数、版本、报告状态和失败原因 |
| `interview_turn` | 关联会话与题目，保存本轮题干、回答、请求号和语音指标 |
| `speech_transcript` | 关联会话，保存原始转写文本、指标及使用时间 |
| `interview_report` | 以会话 ID 为主键，一场一份报告，保存总分、结构化报告、复练计划及使用的模型 |

```mermaid
stateDiagram-v2
    [*] --> ACTIVE
    ACTIVE --> ACTIVE: 恢复会话或继续答题
    ACTIVE --> QUEUED: 完成最后一题或主动结束
    QUEUED --> RUNNING: 后台领取任务
    RUNNING --> COMPLETE: 保存报告
    RUNNING --> FAILED: 评估失败
    RUNNING --> RUNNING: 超时后重新领取
    FAILED --> QUEUED: 用户重试
```

## API 接口

下表的路径均含 `/api` 前缀，`{id}` 是会话 UUID。会话、作答和报告查询沿用当前浏览器的 Cookie。

| 方法与路径 | 输入或用途 |
| --- | --- |
| `GET /api/status` | 本地服务、模型配置和知识库索引状态 |
| `GET /api/roles` | 岗位说明、技术栈、评分权重 |
| `GET /api/knowledge/{role}` | 读取指定岗位的知识条目 |
| `POST /api/knowledge/index` | 更新缺失或向量模型 ID 变化的条目 |
| `GET /api/sessions` | 查询当前浏览器的练习历史 |
| `POST /api/sessions` | `role`、可选 `topic`，创建正式面试或专项练习 |
| `GET /api/sessions/{id}` | 当前问题、作答记录、会话版本、状态及已完成报告 |
| `POST /api/sessions/{id}/answers` | `requestId`、`version`、`text`、可选 `transcriptId` |
| `POST /api/sessions/{id}/transcribe` | 表单字段 `audio`，上传 WAV 并返回转写 ID |
| `POST /api/sessions/{id}/speech?version=...` | 根据当前题生成语音播放地址 |
| `POST /api/sessions/{id}/finish` | 结束作答并提交异步评估 |
| `POST /api/sessions/{id}/retry` | 重新排队失败的报告任务 |

## 开发和验证

调试前端时，可先通过 `start.cmd` 启动后端，再执行：

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

只调试后端时，先启动数据库并在终端配置所需环境变量，然后在 `backend/` 执行 `mvn.cmd spring-boot:run`。一键启动脚本会读取根目录 `.env.local`。如果另外启动一个开发后端，可在 Maven 和 Vite 的终端中将 `INTERVIEW_PORT` 同时设为 `8091`。

| 检查项 | 命令或用例 |
| --- | --- |
| 前端构建 | 在 `frontend/` 执行 `npm.cmd run build` |
| 后端单元测试 | 在 `backend/` 执行 `mvn.cmd test`，覆盖 WAV 校验、静音检测、语速和停顿指标 |
| 后端集成测试 | 指定独立的 `INTERVIEW_TEST_DB_URL` 后执行 `mvn.cmd test`，使用 PostgreSQL/pgvector 和百炼模拟服务，验证双岗位、追问、幂等、语音转写、报告失败重试及专项练习 |

## 答辩讲解顺序

1. 从 Java 后端的慢接口题开始，提交一条文字回答，展示依据回答生成的追问。对应讲解 `InterviewApi`、会话版本、`requestId` 和数据库事务。
2. 用语音补充回答并校对转写，结束面试后打开逐题反馈。对应讲解 WAV 上传、混合检索、后台任务和报告引用校验。
3. 点击专项复练，完成后进入练习记录查看曲线。打开 Web 前端岗位，比较其题目和评分权重。

## 课程材料

- [八份项目分工说明 PDF](docs/分工说明/)包含前端与后端数据流、百炼模型选型、语音实现、题库检索、追问与复练规则、架构选型及部署验收。
- [项目技术说明 PDF](docs/项目技术说明.pdf)涵盖代码分工、面试数据流、Docker 部署和 Spring Boot 源码示例。
- [项目概要](docs/project-overview.md) · [详细方案](docs/architecture.md) · [现场演示脚本](docs/demo.md)
- [项目简介 PPT](docs/项目简介.pptx)和[演示视频](docs/项目演示.mp4)展示初版界面，视频使用百炼测试响应。
- [Java 后端知识库](knowledge-base/java.md) · [Web 前端知识库](knowledge-base/web.md)
