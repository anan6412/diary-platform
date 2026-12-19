# 日迹 Diary Platform

> 面向个人记录与轻社区分享的日记平台：写作、公开审核、举报治理、实时通知、AI 辅助写作与 RBAC 权限体系。

个人日记 + 轻社区分享。用户记录日常并决定是否公开；公开内容经审核员审核后进入社区流，读者可以对公开日记发表评论、点赞与收藏，审核与举报的结论通过 WebSocket 实时推到作者/举报人端，不刷新页面就能看到；违规内容可被举报，判定成立时联动下架并留痕；四种角色用 29 个细粒度权限码分工，所有写操作进审计日志。

> AI 摘要 / 标签推荐 / 情绪分析已接入通义千问真实 API（DashScope OpenAI 兼容模式，默认 `qwen3.7-plus`）：仅处理本人日记，调用前后都落 `ai_call_log` 审计，未配置 Key 时明确返回 503、不用本地规则伪装结果。三者的接口与调用链见「已实现接口」，附加分申请见第 7 项。自然语言搜索本期未做，已在「未做项如实说明」中标注。

## 目标用户

- **个人记录者**：需要一个纯粹的、数据归属于自己的日记本
- **愿意分享的写作者**：希望把部分日记公开，但不想自己暴露在无审核的公开流里
- **平台运营方**：需要内容审核、举报治理与内容运营能力

## 团队与分工

| 姓名 | 学号 | 负责模块 | 主要文件/目录 | 贡献比例 |
|---|---|---|---|---|
| 安文绮 | 23219143114 | 认证与 RBAC、日记领域模型与审核状态机、举报流程、标签库、站内通知、运营统计、操作审计、WebSocket 实时推送、Redis 缓存与限流、后端整体架构与数据库设计、CI / Docker 与项目文档 | `domain/`、`application/`、`infrastructure/`（security / websocket / redis 等）、`interfaces/controller/{Auth,User,Role,Diary,Review,Report,Tag,Stats,Notification}Controller`、`backend/src/main/resources/db/`、`docs/`、`.github/workflows/`、`Dockerfile`、`docker-compose.yml` | 65% |
| 徐麟 | 24219111139 | 公告模块（后端全流程）、AI 能力（真实 API 接入与调用审计）、评论模块、点赞收藏模块、前端全部页面（日记 / 审核台 / 举报 / 公告 / 标签 / 改密 / 统计 / RBAC）、前后端联调，以及上述模块的单元与接口测试 | `interfaces/controller/{Announcement,Ai,Comment,AdminComment,Reaction}Controller`、`application/service/{Announcement,Ai,Comment,Reaction}ApplicationService`、`domain/model/{Announcement,Comment,Reaction}`、`infrastructure/persistence/**/{Announcement,Comment,Reaction}*`、`src/test/java/**/{Announcement,Ai,Comment,Reaction}*Test`、`frontend/src/` | 35% |

> 姓名与学号由两位成员本人填写（任务书 5.3 第 2 项）。比例按各自负责模块的完整度划分，合计 100%；两人均有后端业务代码与单元测试提交。

## 技术栈

| 层 | 选型 | 版本 |
|---|---|---|
| JDK | Temurin | 21 |
| 后端 | Spring Boot | 3.2.12 |
| 安全 | Spring Security | 6.2.x |
| 令牌 | jjwt | 0.12.6 |
| ORM | MyBatis-Plus | 3.5.7 |
| 数据库 | MySQL | 8.0 |
| 缓存 | Redis | 7.x |
| 接口文档 | SpringDoc OpenAPI | 2.3.0 |
| 测试 | JUnit 5 + Mockito + JaCoCo | 0.8.11 |
| 前端 | Vue 3 + Vite + Element Plus | — |
| AI | 通义千问 `qwen3.7-plus`（DashScope OpenAI 兼容模式） | — |

## 系统架构

### 系统架构图

```mermaid
flowchart LR
    subgraph Client["浏览器（桌面 Web）"]
        V["Vue 3 SPA<br/>Vite 5 + Pinia + Axios"]
    end

    subgraph Backend["Spring Boot 3.2 应用（8080）"]
        direction TB
        SEC["Spring Security 过滤器链<br/>JWT 验签 · 黑名单 · 版本号"]
        API["interfaces 接口层<br/>Controller + DTO + 全局异常处理"]
        APP["application 应用层<br/>用例编排 · 事务边界 · 端口定义"]
        DOM["domain 领域层<br/>聚合根 · 状态机 · 领域服务"]
        INFRA["infrastructure 基础设施层<br/>MyBatis-Plus · Redis · AOP 审计 · 事件监听"]
        SEC --> API --> APP --> DOM
        INFRA -.->|"实现端口"| APP
        INFRA -.->|"实现仓储接口"| DOM
    end

    DB[("MySQL 8.0<br/>diary_platform · 16 张表")]
    REDIS[("Redis<br/>令牌黑名单 · 令牌版本 · 详情缓存<br/>滑动窗口限流")]
    AI["通义千问 API<br/>DashScope OpenAI 兼容模式"]

    V -->|"HTTP / JSON<br/>Authorization: Bearer ..."| SEC
    V <-->|"WebSocket /ws/notify<br/>?token=... 握手鉴权<br/>审核 · 举报结果推送"| INFRA
    INFRA --> DB
    INFRA --> REDIS
    APP -.->|"AI 调用：摘要 / 标签 / 情绪"| AI
```

### 后端分层图（DDD 四层 + 依赖倒置）

```mermaid
flowchart TB
    subgraph I["interfaces 接口层"]
        direction LR
        C1["Controller<br/>只做参数接收与返回<br/>不含业务判断"]
        D1["Request / DTO<br/>Bean Validation 注解"]
        A1["@AuditLog 注解<br/>GlobalExceptionHandler"]
    end

    subgraph A["application 应用层"]
        direction LR
        S1["ApplicationService<br/>用例编排 · 事务边界"]
        Q1["Query / Command<br/>读模型与入参对象"]
        P1["Port 接口<br/>TokenIssuer · SessionInvalidator<br/>StatsQueryPort · OperationLogAppender"]
    end

    subgraph D["domain 领域层（不依赖任何框架）"]
        direction LR
        M1["聚合根<br/>Diary · User · Report<br/>Announcement · Notification · Tag"]
        SM1["状态机<br/>DiaryStateMachine<br/>6 态 × 6 态转移表"]
        R1["Repository 接口<br/>领域服务 PasswordHasher"]
    end

    subgraph F["infrastructure 基础设施层"]
        direction LR
        R2["RepositoryImpl / QueryAdapter<br/>MyBatis-Plus + PO"]
        SEC1["Spring Security · JWT<br/>Redis 令牌仓库"]
        AUD["AOP 审计切面<br/>事务后事件监听"]
    end

    I --> A
    A --> D
    F -.->|"实现仓储接口（依赖倒置）"| D
    F -.->|"实现端口"| A
```

依赖方向是单向的：**接口层 → 应用层 → 领域层**，领域层不 import 任何框架类（`domain` 包里没有一行 Spring / MyBatis 代码），基础设施层反向实现领域与应用层定义的接口。这样换掉 MyBatis 或换掉 Redis，业务代码一行都不用改。

### 一次请求的鉴权时序

```mermaid
sequenceDiagram
    autonumber
    participant U as 浏览器
    participant F as Security 过滤器链
    participant C as Controller
    participant S as ApplicationService
    participant R as MySQL / Redis

    U->>F: POST /api/auth/login {username, password}
    F->>S: 白名单路径，直接放行
    S->>R: 查用户、判断锁定与禁用
    S->>S: BCrypt 恒定时间比对
    S-->>U: accessToken(2h) + refreshToken(7d)

    Note over U,F: 此后每个业务请求
    U->>F: GET /api/diaries  Authorization: Bearer xxx
    F->>F: 验签 + 校验过期时间
    F->>R: 查 jti 是否已被拉黑
    F->>R: 比对 tokenVersion（缓存未命中回源）
    F->>C: 构造 LoginUser 放入 SecurityContext
    C->>C: @PreAuthorize hasPermission(null, 'diary:read:own')
    alt 权限不足
        C-->>U: 403 / 40300，并留下一条 success=0 的审计记录
    else 通过
        C->>S: 调用用例
        S->>S: 资源级归属校验（防水平越权）
        S->>R: 读写数据（事务提交后发事件）
        S-->>U: R{code, message, data}
    end
```

两道防线是刻意重复的：`@PreAuthorize` 拦"有没有这个能力"，Service 内的归属校验拦"这条数据是不是你的"。只有前者时，把 URL 里的 ID 改成别人的就能越权。

## RBAC 设计

### 角色列表

| 角色 | 编码 | 演示账号 | 定位 |
|---|---|---|---|
| 普通用户 | `USER` | `alice` / `bob` | 写日记、申请公开、举报、看公告与通知 |
| 内容审核员 | `REVIEWER` | `reviewer` | 审核公开申请、处理举报、下架违规内容 |
| 运营 | `OPERATOR` | `operator` | 标签库、公告、平台数据看板 |
| 超级管理员 | `ADMIN` | `admin` | 用户与角色权限管理、操作审计、全量数据 |

四个角色都是内置角色（`built_in = 1`）：可以改中文名与权限，但不能删除 —— 代码里到处引用 `REVIEWER` 这类编码，删掉角色后这些判断会永远为假。

### 角色 × 权限矩阵

权限码共 29 个，细分到**操作级**（如 `diary:takedown` 与 `diary:audit` 是两条独立权限，而不是笼统的"审核"）。

| 权限码 | 说明 | USER | REVIEWER | OPERATOR | ADMIN |
|---|---|:--:|:--:|:--:|:--:|
| `diary:create` | 创建日记 | ✓ | ✓ | ✓ | ✓ |
| `diary:read:own` | 查看自己的日记 | ✓ | ✓ | ✓ | ✓ |
| `diary:update:own` | 修改自己的日记 | ✓ | ✓ | ✓ | ✓ |
| `diary:delete:own` | 删除自己的日记 | ✓ | ✓ | ✓ | ✓ |
| `diary:read:public` | 浏览公开日记流 | ✓ | ✓ | ✓ | ✓ |
| `diary:submit` | 提交/撤回审核 | ✓ | ✓ | ✓ | ✓ |
| `diary:audit` | 审核公开申请 | | ✓ | | ✓ |
| `diary:takedown` | 强制下架 | | ✓ | | ✓ |
| `diary:read:all` | 跨用户查看（含待审队列） | | ✓ | ✓ | ✓ |
| `tag:manage` | 标签库增删改 | | | ✓ | ✓ |
| `report:create` | 提交举报 | ✓ | ✓ | ✓ | ✓ |
| `report:read:own` | 查看自己的举报 | ✓ | ✓ | ✓ | ✓ |
| `report:read:all` | 审核端举报队列 | | ✓ | | ✓ |
| `report:handle` | 判定举报成立/驳回 | | ✓ | | ✓ |
| `announcement:read` | 阅读公告 | ✓ | ✓ | ✓ | ✓ |
| `announcement:manage` | 公告全流程管理 | | | ✓ | ✓ |
| `notification:read` | 站内通知 | ✓ | ✓ | ✓ | ✓ |
| `stats:view` | 运营数据看板 | | | ✓ | ✓ |
| `ai:summary` | AI 能力：摘要 / 标签推荐 / 情绪分析 | ✓ | ✓ | ✓ | ✓ |
| `comment:create` | 发表评论 | ✓ | ✓ | ✓ | ✓ |
| `comment:delete:own` | 删除自己的评论或自己日记下的评论 | ✓ | ✓ | ✓ | ✓ |
| `comment:manage` | 隐藏违规评论、查看含隐藏的评论列表 | | ✓ | ✓ | ✓ |
| `reaction:create` | 点赞与收藏（toggle） | ✓ | ✓ | ✓ | ✓ |
| `reaction:read:own` | 查看自己的点赞/收藏 | ✓ | ✓ | ✓ | ✓ |
| `user:list` | 用户列表 | | | | ✓ |
| `user:manage` | 用户增删改、禁用、分配角色 | | | | ✓ |
| `role:manage` | 角色增删改、授权 | | | | ✓ |
| `permission:list` | 权限点清单 | | | | ✓ |
| `audit:log:view` | 操作审计日志 | | | | ✓ |

`ADMIN` 的权限集由种子脚本按"全部权限"写入，且**运行期不允许修改**（`RoleManagementService` 直接拒绝）—— 一旦误删 `role:manage`，就再也没人能改回来了，只能进库手写 SQL。

### 校验在代码里的位置

| 层次 | 位置 | 拦什么 |
|---|---|---|
| URL 层 | `SecurityConfig` | 白名单（登录/注册/公开流）与其余请求必须认证 |
| 方法层 | `@PreAuthorize("hasPermission(null, 'diary:audit')")` | 有没有这个能力；失败由 `GlobalExceptionHandler` 转 403 JSON |
| 资源层 | `@PreAuthorize("hasPermission(#id, 'diary', 'update:own')")` | 这条数据是不是你的，由自定义 `DaytracePermissionEvaluator` 判定 |
| 服务层 | `DiaryApplicationService#assertOwnedBy(...)` | 第二道归属校验：绕过接口直接调用 Service 也拦得住 |
| 数据层 | 读模型强制带 `author_id = ?` | 列表类查询不给越权留缝 |

权限**不写死在代码里**：登录时从 `sys_user_role → sys_role_permission → sys_permission` 三表聚合出权限码写进令牌；管理员改完某角色的权限后，该角色下所有用户的 `tokenVersion + 1` 并清缓存，旧令牌立刻 401，重新登录即按新权限生效。

## 数据库设计

### ER 图

```mermaid
erDiagram
    sys_user ||--o{ sys_user_role : "拥有"
    sys_role ||--o{ sys_user_role : "被分配"
    sys_role ||--o{ sys_role_permission : "授予"
    sys_permission ||--o{ sys_role_permission : "被授予"

    sys_user ||--o{ diary : "写作"
    diary ||--o{ diary_tag : "打标"
    tag ||--o{ diary_tag : "被引用"
    diary ||--o{ diary_audit_record : "状态留痕"
    sys_user ||--o{ diary_audit_record : "操作"

    diary ||--o{ report : "被举报"
    sys_user ||--o{ report : "提交"

    sys_user ||--o{ announcement : "发布"
    sys_user ||--o{ notification : "接收"
    sys_user ||--o{ ai_call_log : "触发"
    diary ||--o{ comment : "被评论"
    sys_user ||--o{ comment : "发表"
    diary ||--o{ reaction : "被互动"
    sys_user ||--o{ reaction : "点赞/收藏"
    sys_user ||--o{ sys_operation_log : "操作"
```

### 16 张表

**RBAC 5 张**

| 表 | 用途 |
|---|---|
| `sys_user` | 账号本体：BCrypt 密码哈希、状态、失败计数与锁定截止时间、`token_version`、逻辑删除 |
| `sys_role` | 角色：编码（权限判断依据）、展示名、`built_in` 内置标记 |
| `sys_permission` | 权限点：`code`（如 `diary:takedown`）、模块、说明 |
| `sys_user_role` | 用户 × 角色，多对多 |
| `sys_role_permission` | 角色 × 权限，多对多 |

**业务 6 张**

| 表 | 用途 |
|---|---|
| `diary` | 日记：正文、天气/心情、`visibility`、6 态 `status`、字数、发布时间、逻辑删除 |
| `diary_tag` | 日记 × 标签，多对多（任务书要求的实体间关联） |
| `diary_audit_record` | 审核流水：每次状态流转的 from/to、动作、操作人与角色快照、意见、时间 |
| `report` | 举报单：目标日记、举报人、理由、`PENDING/ACCEPTED/REJECTED`、处理人与处理说明 |
| `announcement` | 公告：标题、正文、发布人、`status`、`pinned`、逻辑删除 |
| `tag` | 标签：名称（唯一）、展示色、创建人、逻辑删除 |

**审计与支撑 3 张**

| 表 | 用途 |
|---|---|
| `notification` | 站内通知：接收者、类型、标题、正文、跳转路径、关联业务、`read_flag` |
| `sys_operation_log` | 操作审计：操作人快照、模块/动作、HTTP 方法/路径、IP、成败、耗时、脱敏后的参数摘要 |
| `ai_call_log` | AI 调用记录：场景、模型、token 数、耗时、成败（每次调用含失败均写入） |

### 关键索引

| 索引 | 表 | 支撑的查询 |
|---|---|---|
| `uk_user_username` / `uk_user_email` | `sys_user` | 注册查重；**逻辑删除的账号仍占用唯一索引**，所以查重要查全集 |
| `uk_report_diary_reporter` | `report` | 同一人对同一篇只能举报一次，并发下由唯一索引兜底 |
| `idx_diary_author_status` | `diary` | "我的日记 + 按状态筛选"的分页 |
| `idx_diary_status_published` | `diary` | 公开流按发布时间倒序 |
| `idx_notif_user_read_created` | `notification` | "我的未读通知"列表与未读数（覆盖索引） |
| `idx_oplog_user_created` / `idx_oplog_module` | `sys_operation_log` | 审计按人、按模块 + 时间范围筛选 |
| `uk_tag_name` | `tag` | 标签重名；同样不含 `deleted` 列 |

## 功能清单

按角色列出**当前代码里真的能用**的能力（对外接口为证，不含规划项）：

| 角色 | 已实现 |
|---|---|
| 访客 | 注册、登录、用户名/邮箱占用检查、公开日记流、标签库 |
| 普通用户 `USER` | 日记增删改查（含标签）、提交/撤回公开申请、已发布转私密、评论他人公开日记（可删自己的评论或自己日记下的评论）、给他人公开日记点赞/收藏（toggle，含"我的互动"列表）、举报他人已公开日记、查看自己的举报进度、阅读已发布公告、查看站内通知（审核与举报结果）、对自己的日记用 AI 生成摘要 / 推荐标签 / 分析情绪 |
| 审核员 `REVIEWER` | 待审队列（先提交先审）、通过/驳回/强制下架、审核流水时间线、举报队列与判定、判定成立时联动下架、隐藏违规评论（含管理端评论列表） |
| 运营 `OPERATOR` | 公告全流程（发布/编辑/置顶/下线/重新发布/软删除）、标签库增删改、平台数据看板（`stats:view`） |
| 管理员 `ADMIN` | 用户管理（增删改查、禁用/解锁、分配角色）、角色管理（增删改查、授权，改权限即时踢下线）、全量日记与举报查看、公告管理、操作审计日志查询（按模块/人/成败/时间筛选） |

**已落地但清单里不显眼的四条**：禁用账号或改角色会立刻让该用户所有令牌失效（`tokenVersion` + Redis 黑名单）；举报处理与日记下架都会留下操作人角色快照，事后可追；所有写操作都有审计记录，**被拒的越权尝试也记**，密码与令牌在入库前已完成脱敏；公告的「置顶 ⇒ 前台可见」由领域对象自己维护——下线时自动收回置顶位，已下线公告不允许置顶。

**另有两条是"看不见但一直在跑"的**：审核与举报的结论通过 `/ws/notify` 实时推到当事人（作者开着页面就不必轮询）；登录、新建日记、提交举报都挂了 Redis 滑动窗口限流，超限返回 `429 / 42901`。

## 接口文档

启动后访问 `http://localhost:8080/swagger-ui.html`。
点右上角 **Authorize** 填入登录返回的 `accessToken` 即可调试需鉴权的接口。
注意**不要**自己加 `Bearer ` 前缀，Swagger 会自动补，多写一次会变成 `Bearer Bearer xxx`。

### 已实现接口

| 方法 | 路径 | 说明 | 鉴权 |
|---|---|---|---|
| POST | `/api/auth/register` | 注册，成功后自动绑定 USER 角色 | 否 |
| POST | `/api/auth/login` | 登录，返回 access + refresh 双令牌 | 否 |
| POST | `/api/auth/refresh` | 用刷新令牌换新令牌（旧刷新令牌一次性作废） | 否 |
| POST | `/api/auth/logout` | 登出，当前令牌加入 Redis 黑名单 | 是 |
| GET | `/api/auth/me` | 当前用户信息（含角色与权限码） | 是 |
| GET | `/api/auth/me/permissions` | 当前用户的角色与权限码（供路由守卫刷新） | 是 |
| GET | `/api/auth/username-available` | 用户名是否可用 | 否 |
| GET | `/api/auth/email-available` | 邮箱是否可用 | 否 |
| PUT | `/api/auth/profile` | 自助改昵称与邮箱，返回最新用户信息；不影响已签发令牌 | 是 |
| PUT | `/api/auth/password` | 自助修改密码，需原密码；改完当前令牌立即失效 | 是 |
| WS | `/ws/notify?token={accessToken}` | 站内通知实时推送。握手时校验签名 + 黑名单 + `tokenVersion`，不通过则 401 且不建连接；客户端可发 `ping`，服务端回 `pong` | 令牌在查询串 |

后台管理（细粒度权限，注解写在方法上）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/admin/users` | 用户分页，支持关键词/状态/角色过滤 | `user:list` |
| GET | `/api/admin/users/{id}` | 用户详情 | `user:list` |
| POST | `/api/admin/users` | 新建用户；未指定角色时默认 USER | `user:manage` |
| PUT | `/api/admin/users/{id}` | 改昵称与邮箱（用户名不可改） | `user:manage` |
| DELETE | `/api/admin/users/{id}` | 逻辑删除；不能删自己或最后一个管理员 | `user:manage` |
| PATCH | `/api/admin/users/{id}/status` | 启用/禁用（禁用后令牌立即失效） | `user:manage` |
| POST | `/api/admin/users/{id}/unlock` | 手动解锁并清零失败计数 | `user:manage` |
| PUT | `/api/admin/users/{id}/roles` | 覆盖式分配角色 | `user:manage` |
| GET | `/api/admin/roles` | 角色列表，含已授权限 ID | `role:manage` 或 `user:list` |
| POST | `/api/admin/roles` | 新建角色；编码自动转大写，新角色不带权限 | `role:manage` |
| PUT | `/api/admin/roles/{id}` | 改角色名称（编码与内置标记不变） | `role:manage` |
| DELETE | `/api/admin/roles/{id}` | 删自定义角色；内置/ADMIN/仍被占用一律拒绝 | `role:manage` |
| GET | `/api/admin/permissions` | 全部权限点 | `permission:list` 或 `role:manage` |
| PUT | `/api/admin/roles/{id}/permissions` | 重设角色权限（ADMIN 锁定） | `role:manage` |

日记（作者视角，归属校验与权限码双重把关）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| POST | `/api/diaries` | 新建日记，无论是否勾选公开都落草稿 | `diary:create` |
| GET | `/api/diaries` | 我的日记分页，支持状态 / 标签 / 关键词 | `diary:read:own` |
| GET | `/api/diaries/public` | 公开流，只含已发布且作者未收回的内容 | `diary:read:public` |
| GET | `/api/diaries/{id}` | 详情（作者 / 有 `diary:read:all` / 公开内容可读） | 登录即可 |
| PUT | `/api/diaries/{id}` | 编辑，仅草稿 / 驳回 / 私密可改 | `diary:update:own` + 归属校验 |
| DELETE | `/api/diaries/{id}` | 逻辑删除 | `diary:delete:own` + 归属校验 |
| POST | `/api/diaries/{id}/submit` | 提交公开申请 | `diary:submit` |
| POST | `/api/diaries/{id}/withdraw` | 撤回申请 | `diary:submit` |
| POST | `/api/diaries/{id}/unpublish` | 已发布内容转为私密 | `diary:submit` |

审核台：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/admin/diaries/pending` | 待审队列，先提交先审 | `diary:read:all` |
| GET | `/api/admin/diaries/{id}` | 审核台详情，含当前可执行动作 | `diary:read:all` |
| POST | `/api/admin/diaries/{id}/approve` | 审核通过 | `diary:audit` |
| POST | `/api/admin/diaries/{id}/reject` | 审核驳回，理由必填 | `diary:audit` |
| POST | `/api/admin/diaries/{id}/takedown` | 强制下架 | `diary:takedown` |
| GET | `/api/admin/diaries/{id}/audit-records` | 审核流水时间线 | `diary:read:all` |

举报（单向行为：提交后不可撤回、不可修改，避免举报被当成谈判筹码）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| POST | `/api/reports` | 举报他人已公开日记；同一篇只能举报一次（重复返回 40906） | `report:create` |
| GET | `/api/reports/mine` | 我的举报，含处理状态与处理说明 | `report:read:own` |
| GET | `/api/reports/{id}` | 举报详情，只能看自己提交的 | `report:read:own` |
| GET | `/api/admin/reports` | 举报队列，默认只看待处理，先举报先办 | `report:read:all` |
| GET | `/api/admin/reports/{id}` | 队列内单条详情，带同篇待处理数量 | `report:read:all` |
| POST | `/api/admin/reports/{id}/accept` | 判定成立，处理说明必填；`takedown=true` 联动下架（需 `diary:takedown`） | `report:handle` |
| POST | `/api/admin/reports/{id}/reject` | 判定驳回，处理说明必填，不改动被举报日记 | `report:handle` |

举报处理的三条约束：不能处理自己提交的举报；要联动下架必须另有 `diary:takedown`（"会判违规" ≠ "有权删内容"）；日记已不在"已发布"状态时只下结论、不再流转状态机，否则整笔处理会被回滚。

审计日志（只读；写入由切面自动完成，没有修改或删除接口——可编辑的审计日志等于没有审计）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/admin/operation-logs` | 分页查询，按模块/操作人/成败/关键词/时间筛选，按发生时间倒序 | `audit:log:view` |
| GET | `/api/admin/operation-logs/modules` | 已出现过的模块名，供筛选下拉 | `audit:log:view` |

公告（前台只读已发布；管理端读写都要求 `announcement:manage`）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/announcements` | 前台列表，置顶优先、同组按发布时间倒序，只含已发布 | `announcement:read` |
| GET | `/api/announcements/pinned` | 置顶区，供首页公告条 | `announcement:read` |
| GET | `/api/announcements/{id}` | 前台详情；已下线公告按不存在处理（40409） | `announcement:read` |
| GET | `/api/admin/announcements` | 管理端列表，可按状态/置顶/标题关键字筛选，含已下线 | `announcement:manage` |
| GET | `/api/admin/announcements/{id}` | 管理端详情，可查看已下线公告全文 | `announcement:manage` |
| POST | `/api/admin/announcements` | 发布，发布人取登录态，默认不置顶 | `announcement:manage` |
| PUT | `/api/admin/announcements/{id}` | 改标题与正文，不动状态和置顶位 | `announcement:manage` |
| POST | `/api/admin/announcements/{id}/pin` | 置顶；已下线的公告不能置顶（40909） | `announcement:manage` |
| POST | `/api/admin/announcements/{id}/unpin` | 取消置顶 | `announcement:manage` |
| POST | `/api/admin/announcements/{id}/offline` | 下线，同时自动收回置顶位 | `announcement:manage` |
| POST | `/api/admin/announcements/{id}/republish` | 重新发布，不自动恢复置顶 | `announcement:manage` |
| DELETE | `/api/admin/announcements/{id}` | 软删除，记录留库可追溯 | `announcement:manage` |

公告的两条不变量写在领域对象里，不靠调用方自觉：**已下线的公告不能置顶**；**下线时自动取消置顶**。管理端的读也收在 `announcement:manage` 上——`announcement:read` 已授予 `USER`（前台看公告要用），若用它守管理端，任何登录用户都能筛出已下线公告。

标签（读接口登录即可用，写接口收在 `tag:manage`）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/tags` | 标签库，供标签选择器与公开流筛选使用 | 登录即可 |
| GET | `/api/admin/tags` | 管理端标签列表（维护视角） | `tag:manage` |
| POST | `/api/admin/tags` | 新建；名字 trim 后 1~30 字，重名返回 40910 | `tag:manage` |
| PUT | `/api/admin/tags/{id}` | 改名 / 改色；ID 不变，已引用它的日记自动跟随 | `tag:manage` |
| DELETE | `/api/admin/tags/{id}` | 软删除，同时清理 `diary_tag` 关联 | `tag:manage` |

标签有两个坑写进了实现，而不是留给调用方注意：**重名判断查的是"含已删除"的全集** —— `uk_tag_name` 唯一索引不带 `deleted` 列，软删除的标签仍占着名字，只查未删除的会让"删掉『日常』再建『日常』"穿过应用层校验、最后撞索引变成 500；**删除时必须先清 `diary_tag`** —— 标签走逻辑删除，外键的 `ON DELETE CASCADE` 不会触发，不清就会留下指向已删除标签的孤儿行，污染按标签统计。

运营统计：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/admin/stats/overview` | 日记 / 用户 / 举报 / 公告的存量计数 + 近 N 天每日新增趋势（`days` 1~30，默认 7） | `stats:view` |

趋势按天补 0 后再返回：SQL 的 `GROUP BY` 只返回有数据的日期，中间空一天前端折线就少一个点、横轴被压缩。补 0 属于数据口径，统一放在适配器里做。

AI 能力（作用于本人日记，权限码 `ai:summary` 四个角色都有；真正的边界是数据归属——改 `diaryId` 指向他人日记会被拒绝）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| POST | `/api/ai/summary/{diaryId}` | 调用通义千问生成日记摘要 | `ai:summary` + 归属校验 |
| POST | `/api/ai/tags/{diaryId}` | 根据正文推荐 3~5 个中文标签 | `ai:summary` + 归属校验 |
| POST | `/api/ai/mood/{diaryId}` | 判断主要情绪并给出依据 | `ai:summary` + 归属校验 |

三个接口都走真实 API，未配置 `DASHSCOPE_API_KEY` 返回 `503 AI 服务暂时不可用`；每次调用（含失败）都写 `ai_call_log`，并按用户限流 60 次/小时。返回体含 `content / provider / model / promptTokens / completionTokens / durationMs / tags`。

评论（只能评论他人已公开且未收回的日记；发表后发 `CommentCreatedEvent`，由通知监听器在事务提交后通知日记作者，自评自跳过）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| POST | `/api/comments` | 发表评论，body `{diaryId, content}`；按用户限流 30 次/小时 | `comment:create` |
| GET | `/api/comments?diaryId=&page=&size=` | 某篇日记的可见评论，按时间倒序分页 | `diary:read:public` |
| DELETE | `/api/comments/{id}` | 删除评论：评论人或日记作者本人可删，其余 403 | `comment:delete:own` |
| GET | `/api/admin/comments` | 管理端评论列表（含已隐藏），可按 `diaryId`、`status`（VISIBLE / HIDDEN）筛选 | `comment:manage` |
| POST | `/api/admin/comments/{id}/hide` | 隐藏违规评论；隐藏是终态不可恢复，重复隐藏返回 409 | `comment:manage` |

审核员/管理员不提供"直接删除他人评论"的入口：处置违规评论走隐藏接口并留审计痕迹。发表评论时先判日记是否存在（不存在 404，不泄露"存在但你看不到"），再判是否可评论（私密 / 待审 / 下架都拒绝）。

点赞与收藏（对他人已公开日记；同一人同类互动只有一条，再点一次即取消）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| POST | `/api/reactions` | 点赞/收藏（toggle），body `{diaryId, type}`，type 为 `LIKE`/`FAVORITE`；返回操作后状态与最新统计 | `reaction:create` |
| GET | `/api/reactions/stats/{diaryId}` | 点赞数、收藏数，以及当前用户是否已互动 | `diary:read:public` |
| GET | `/api/reactions/mine` | 我的点赞/收藏分页列表，`?type=LIKE\|FAVORITE&page=1&size=20` | `reaction:read:own` |

不能给自己的日记互动（40310），不能对未公开/未发布的日记互动（40917）；取消走物理删除，再点赞是新插入，唯一索引 `uk_reaction(diary_id, user_id, type)` 防并发重复。

站内通知（四个角色都持有 `notification:read`）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/notifications` | 我的通知，按时间倒序；`unreadOnly=true` 只看未读 | `notification:read` |
| GET | `/api/notifications/unread-count` | 未读数，供顶部红点角标 | `notification:read` |
| PUT | `/api/notifications/{id}/read` | 标记单条已读，重复调用不报错 | `notification:read` |
| PUT | `/api/notifications/read-all` | 全部标已读，返回本次标记条数 | `notification:read` |

通知**没有 POST**：它只能由系统生成，前端无法伪造一条"你中奖了"。"审核通过/驳回/下架"由日记服务发出 `DiaryStatusChangedEvent`，"举报成立/驳回"由举报服务发出 `ReportHandledEvent`，`NotificationEventListener` 以 `@TransactionalEventListener(AFTER_COMMIT)` 订阅 —— 事务回滚了就不会有通知，通知写失败也不会让已经成功的审核变成 500。

三个刻意的取舍：**标他人的通知与标不存在的通知返回同一个 40410**（否则拿 ID 递增就能试探出平台今天产生了多少条通知）；**标已读不写操作审计**（不改任何业务数据、量又大，记进去只会淹没真正的写操作）；**通知不随业务对象删除**（日记被作者删了通知仍在，点进去 404 —— 它记录的是"当时发生过这件事"）。

### 日记状态流转

状态机集中定义在 `DiaryStateMachine` 一张转移表里，Service 不写 `if` 判断：

```
DRAFT     --submit-->    PENDING
REJECTED  --submit-->    PENDING      （驳回后修改重提）
PRIVATE   --submit-->    PENDING      （私密内容重新申请公开）
PENDING   --approve-->   PUBLISHED
PENDING   --reject-->    REJECTED
PENDING   --withdraw-->  DRAFT
PUBLISHED --unpublish--> PRIVATE
PUBLISHED --takedown-->  TAKEN_DOWN   （终态）
```

两条边界规则：**审核中与已发布的内容不能直接编辑**（否则「先过审再换稿」可绕过审核）；
**TAKEN_DOWN 是终态**（强制下架不允许作者自己刷新恢复）。

### 统一响应体

```json
{ "code": 200, "message": "OK", "data": {}, "timestamp": "2026-11-29 22:30:00" }
```

`code` 为业务码（200 成功、4xx 客户端问题、5xx 服务端异常），HTTP 状态行同时保持语义一致，
便于用浏览器或网关排查时不看 body 也能判断结果。

## 本地运行

### 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 17 | 必须，Spring Boot 3.2 官方支持上限为 21 |
| Maven | 3.9+ | 或使用 `mvnw` |
| MySQL | 8.0+ | 默认端口 3306 |
| Redis | 7.x | 默认端口 6379 |
| Node.js | 18+ | 仅前端需要 |

### 步骤

**1. 建库与导入种子数据**

```bash
cd backend/src/main/resources/db
mysql -u root -p < schema.sql
mysql -u root -p diary_platform < data.sql
```

**2. 配置本地连接**

```bash
cd backend/src/main/resources
cp application-local.yml.example application-local.yml
# 填入 MySQL 密码、JWT 密钥、AI API Key
```

`application-local.yml` 已在 `.gitignore` 中，不会被提交。

AI 能力额外需要环境变量（不要写进仓库里的配置文件）：

```bash
# macOS / Linux
export DASHSCOPE_API_KEY=你的阿里云百炼APIKey
# Windows PowerShell
$env:DASHSCOPE_API_KEY="你的阿里云百炼APIKey"
```

未配置 Key 时，AI 接口明确返回 `503 AI 服务暂时不可用`，不会用本地规则伪装成大模型结果。

默认模型 `qwen3.7-plus` 属于百炼新人免费额度覆盖模型（华北2北京地域，100 万 Token / 90 天）；`qwen-plus` 目前已无新人免费额度，不建议改回。

**3. 启动 Redis**

```bash
redis-server
# 验证
redis-cli ping   # 期望返回 PONG
```

Windows 可直接双击 `scripts\start-redis.bat`。

**4. 启动后端**

```bash
cd backend
mvn spring-boot:run
```

Windows 可直接双击 `scripts\start-backend.bat`（脚本内已固定 JDK 17 与端口 8080）。

启动成功后：
- 接口文档 http://localhost:8080/swagger-ui.html
- OpenAPI JSON http://localhost:8080/v3/api-docs

**5. 前端（可选，仅演示用）**

```bash
cd frontend
npm install
npm run dev
```

### 一键启动（Docker Compose）

```bash
cp .env.example .env    # 填入真实值
docker compose up -d --build
```

包含 MySQL + Redis + 后端 + 前端四个服务，MySQL 首次启动自动执行建表与种子脚本。

启动后：前端 http://localhost:5173（nginx 反代 `/api` 与 `/ws` 到后端）、后端 http://localhost:8080/swagger-ui.html。

**宿主机端口可改**，本机已有 MySQL 占着 3306 时不必停它：

```bash
DTP_MYSQL_PORT=13306 DTP_REDIS_PORT=16379 \
DTP_BACKEND_PORT=18080 DTP_FRONTEND_PORT=15173 \
docker compose up -d --build
```

| 变量 | 默认 | 说明 |
|---|---|---|
| `DTP_MYSQL_PORT` | 3306 | MySQL 映射到宿主机的端口 |
| `DTP_REDIS_PORT` | 6379 | Redis 映射端口 |
| `DTP_BACKEND_PORT` | 8080 | 后端映射端口 |
| `DTP_FRONTEND_PORT` | 5173 | 前端（nginx 80）映射端口 |

**实测结果（2026-12-13，四个容器全部启动）**

| 验证项 | 结果 |
|---|---|
| `docker compose up -d --build` | 退出码 0，四个容器 running；MySQL / Redis 健康检查 passed |
| 后端启动 | `Started DiaryApplication in 9.983 seconds`，容器内 Tomcat 8080 |
| MySQL 自动初始化 | **16 张表 / 6 用户 / 4 角色 / 29 权限码 / 5 条通知**，种子脚本一次执行成功 |
| 后端接口（映射 18080） | 登录、`/auth/me`、日记分页、通知未读数、运营统计、用户列表、无令牌 401 —— **7 项全过** |
| 前端（映射 15173） | 首页 200、SPA 深链接 `/diaries` 回落到 `index.html`（200）、`/api` 反代登录拿到 860 字符令牌 |
| 审核链路（经 nginx） | 审核员登录 → `/api/admin/diaries/pending` 返回 2 条待审记录 |
| Redis 连通 | 容器内 `PING` 返回 `PONG` |

> 本机验证用的是上面那组非默认端口（13306 / 16379 / 18080 / 15173），因为宿主上已有 MySQL（3306）、
> 后端（8080）与 Redis（6379）在跑。干净机器上按默认端口 `docker compose up -d --build` 即可。
>
> 前端为 `feat/frontend` 分支合并后的完整实现（PR #2，7ba3fe0），12 个页面全部在镜像内（含 PR #3 新增的标签管理与运营看板）：
>
> ![docker compose 启动后的登录页](docs/images/docker-compose.png)


## 演示账号

种子数据中每个角色至少一个账号，密码统一为 BCrypt 加盐哈希存储。

| 角色 | 用户名 | 密码 | 说明 |
|---|---|---|---|
| 超级管理员 ADMIN | `admin` | `Admin@123` | 用户管理、角色权限管理、操作审计 |
| 内容审核员 REVIEWER | `reviewer` | `Review@123` | 审核公开申请、处理举报、下架内容 |
| 运营 OPERATOR | `operator` | `Operator@123` | 标签库、公告、平台数据看板 |
| 普通用户 USER | `alice` | `User@123` | 写日记、申请公开、举报他人内容 |
| 普通用户 USER | `bob` | `User@123` | 用于演示越权拦截（与 alice 交叉操作） |
| 普通用户 USER（已禁用） | `carol` | `User@123` | 用于演示「禁用账号后旧 Token 立即失效」 |

## 测试

```bash
cd backend
mvn test
```

也可以在仓库根目录双击 / 执行 `scripts/ci-local.bat`，它会把 JDK 锁到 17 再跑
`mvn -B -ntp test jacoco:report`，与 `.github/workflows/backend-ci.yml` 完全一致
（本机默认 `JAVA_HOME` 可能已经是 21 或 26，Mockito 在 26 上会直接报
`Could not modify all classes`，脚本替你绕开这个坑）。

当前 **500 个用例**，全部不启动完整 Spring 上下文、不连数据库，跑完约 18 秒：

| 测试类 | 用例数 | 覆盖内容 |
|---|---|---|
| `AuthApplicationServiceTest` | 37 | 注册查重/默认角色缺失/空用户名；登录成功与失败、锁定在验密码之前判断、禁用账号；刷新令牌的空值/误用访问令牌/已拉黑/账号不存在/已禁用/版本落后六种拒绝；登出按剩余 TTL 拉黑；`/me` 与权限快照回源数据库 |
| `DiaryApplicationServiceTest` | 22 | 新建一律落草稿、标签不存在 404、审核中不可编辑、跨作者改/删 403、提交/撤回/收回三种流转、可见性三选一、`allowedActions` 按身份过滤、列表强制带作者 |
| `DiaryAuditServiceTest` | 14 | 待审队列只查 PENDING、通过/驳回/下架留痕、驳回理由必填、非法流转 409、不能审自己的日记、流水时间线映射、动作按权限过滤 |
| `ReportApplicationServiceTest` | 9 | 举报落库、不能举报自己、草稿与私密不可举报、重复举报 409、目标不存在 404、我的举报只含本人 |
| `ReportHandleServiceTest` | 10 | 判定成立/驳回、联动下架、无 `diary:takedown` 拒绝下架、日记已转私密/已删时跳过下架、不能处理自己的举报、重复处理 409 |
| `UserManagementServiceTest` | 20 | 禁用自己、最后一个管理员保护、重复操作幂等、角色分配后令牌版本递增与缓存清理 |
| `RoleManagementServiceTest` | 14 | ADMIN 权限集锁定、覆盖式授权、批量令牌失效、未知权限 ID 拒绝 |
| `LoginAttemptRecorderTest` | 3 | 失败计数落库、到达阈值锁定并清零、阈值以下不锁 |
| `OperatorSnapshotTest` | 4 | 顶级角色优先取（ADMIN > REVIEWER > OPERATOR > USER）、无角色记 UNKNOWN |
| `TagApplicationServiceTest` | 14 | 标签列表映射、空库返回空列表而非 null |
| `OperationLogServiceTest` | 6 | 分页越界收敛（page<1→1、size≤0→20）、size 上限 100、时间范围传反自动对调、空白归一为 null、查询条件原样透传、模块下拉 |
| `DiaryControllerTest` | 9 | HTTP 契约：创建返回草稿、空标题/未来日期 400、详情与动作、分页透传、删除 data 为 null、409 与 403 的错误码映射 |
| `AdminDiaryControllerTest` | 7 | 队列、通过时意见透传、省略请求体不报错、驳回缺理由 400、下架、审核流水、日记不存在 404 |
| `AuthControllerTest` | 7 | 登录返回双令牌、失败统一 401/40101、空用户名 400、重名 409、弱密码被注解拦下、注册响应不含密码字段、登出透传身份 |
| `AdminOperationLogControllerTest` | 5 | 默认分页参数、全部筛选条件绑定、size 超限由构造器收敛、时间范围传反自动对调、模块下拉 |
| `UserTest` | 14 | 注册校验（用户名/邮箱/密码哈希）、登录失败计数、阈值触发锁定、锁定按时间自动过期、禁用账号、令牌版本递增 |
| `JwtTokenProviderTest` | 8 | 双令牌签发互异、access 与 refresh 的 jti 不同、载荷完整还原、篡改签名、已过期、签发者不匹配、空串与非法格式 |
| `PasswordStrengthValidatorTest` | 12 | 合法密码、纯数字、纯字母、过短、过长、含空格、含中文、null 交给 `@NotBlank`、8 位与 20 位边界 |
| `DaytracePermissionEvaluatorTest` | 12 | 能力级与资源级两种用法、`:own` 后缀必过归属校验、未注册资源默认拒绝、匿名与无权限码拒绝 |
| `OperationLogAspectTest` | 7 | 成功留痕（操作人/路径/IP/耗时）、失败原样抛出且记 success=false、密码遮成 `***` 且正文无明文、未认证从请求体补用户名、无 HTTP 上下文不报错、摘要截断到 1000、写日志失败不影响业务返回值 |
| `SensitiveDataMaskerTest` | 6 | password 字段脱敏、`new_password`/`refreshToken`/`apiKey`/`authorization`/`pwd` 等衍生写法命中、username/title/content 不误伤、嵌套对象与数组逐项脱敏、不改动调用方原对象 |
| `DiaryTest` | 20 | 新建校验、字数按码点计（emoji 算 1 个）、可编辑状态边界、状态流转时可见性的连带变化、归属校验 |
| `DiaryStateMachineTest` | 40 | 8 条合法转移 × 结果校验、28 条非法转移 × 抛 409、终态无可用动作、动作清单与转移表一致 |
| `ReportTest` | 14 | 举报理由必填与长度、目标/举报人非空、判定成立与驳回、处理是终态、处理说明必填、状态解析 |
| `AnnouncementServiceTest` | 10 | 发布人取登录态、置顶落库、下线连带清置顶、删除先校验存在、前台详情隐藏下线公告、前台两个列表强制已发布 |
| `AnnouncementTest` | 13 | 标题/正文必填与长度上限（按码点）、发布默认不置顶、编辑不动状态与置顶、下线自动清置顶、下线态禁止置顶、重新发布不恢复置顶 |
| `AnnouncementSearchQueryTest` | 8 | 前台两个工厂方法的强制约束、管理端状态大小写不敏感、**状态写错抛业务异常而非 500**、分页与关键字规范化 |
| `NotificationTest` | 13 | 超长正文截断而非抛异常（通知是副作用，不能反噬已提交的业务）、必填项缺失拒绝、未知类型回落 SYSTEM、标记已读幂等 |
| `NotificationApplicationServiceTest` | 9 | 查询条件只能来自登录态、空结果短路不多查一次、未读过滤下推到仓储、标他人通知与标不存在统一 40410 |
| `NotificationEventListenerTest` | 17 | 审核通过/驳回/下架三种事件映射、提交与撤回不通知、操作人即作者时跳过、举报成立/驳回两类事件、仓储异常与推送异常只记日志不外抛 |
| `NotificationControllerTest` | 7 | HTTP 契约：分页结构含 typeLabel、unreadOnly 透传、未读数返回裸数字、40410 映射、全部已读返回条数 |
| `RoleTest` | 5 | 编码统一大写与格式校验、改名保留 code 与内置标记、isAdmin 判定 |
| `StatsServiceTest` | 3 | 趋势按天补 0、天数越界收敛、四类存量计数原样透传 |
| `AiApplicationServiceTest` | 7 | 摘要成功、拒绝他人日记、日记不存在、空内容拒绝、Provider 失败仍写审计、未配 Key 返回 503、标签推荐解析去重 |
| `OpenAiCompatibleAiProviderTest` | 2 | 本地 HTTP 桩真发请求并解析响应；未配 Key 快速失败 |
| `AiControllerTest` | 3 | 摘要 / 标签推荐 / 情绪分析三个端点各自返回对应结果 |
| `CommentApplicationServiceTest` | 10 | 发表评论发事件；日记不存在 / 非公开 / 待审三种拒绝；删自己评论、删自己日记下的他人评论、删他人评论 403、删不存在 404；隐藏评论与重复隐藏 |
| `CommentTest` | 10 | 内容去空白、空内容 / 超长 / 上限边界、隐藏状态转换、重复隐藏拒绝、无操作人拒绝隐藏、归属判定 |
| `CommentControllerTest` | 4 | 创建返回 VO、空内容 400、按日记查询、删除透传 |
| `ReactionApplicationServiceTest` | 9 | 点赞 toggle 创建与取消、收藏走独立类型、日记不存在 / 不可互动、不能互动自己的日记、非法类型、我的互动列表（单类型 / 全部） |
| `ReactionTest` | 7 | 点赞 / 收藏创建、不能给自己的日记点赞或收藏、日记 ID 与用户 ID 必填、归属判定 |
| `ReactionControllerTest` | 4 | 点赞 toggle、缺日记 ID 拒绝、互动统计、我的互动列表 |

覆盖率报告在 `target/site/jacoco/index.html`（JaCoCo 已绑定 test 阶段，`mvn test` 后直接打开即可）。

![JaCoCo 覆盖率总览](docs/images/coverage.png)

实测数字（2026-12-19，500 个用例）：

| 范围 | 行覆盖 | 说明 |
|---|---|---|
| **Application Service 层** | **95.0%**（690/726） | 任务书要求 ≥60%；17 个服务类里 7 个 100%，最低的 `AnnouncementService` 70.7%（未覆盖的是下线/重新发布时的置顶回收分支） |
| **Domain 层** | **96.9%**（532/549） | 聚合根、状态机、值对象 |
| Application 其余（DTO / query / command / port） | 87.1%（189/217） | 查询对象的参数解析与规范化 |
| 审计切面与脱敏 | 89.2%（99/111） | 未覆盖的全部是异常降级分支 |
| Interfaces 层 | 39.8%（74/186） | 各 Controller 的 HTTP 契约已测；限流注解走 AOP，standalone MockMvc 不加载切面，所以靠接口实测覆盖 |
| Infrastructure 其余 | 22.9%（357/1562） | 主要是 PO 的 Lombok 读写方法与 Mapper 声明，需要集成测试才能覆盖；WebSocket 的会话注册表与缓存、限流、AI Provider 已单测覆盖 |
| **整体** | **57.9%**（1941/3354） | 被 infra 样板代码拉低；真正写业务的两层（Service + Domain）都在 95% 以上 |

新增测试类（本轮补 WebSocket / 缓存 / 限流）：

| 测试类 | 用例数 | 覆盖内容 |
|---|---|---|
| `WsSessionRegistryTest` | 12 | 一人多连接、推送给该用户全部连接且不串到别人、关闭连接懒清理、单条发送失败不影响其他连接、重复关闭幂等 |
| `WsHandshakeInterceptorTest` | 8 | 合法令牌放行、缺令牌/格式错/刷新令牌/黑名单/版本落后/用户已删六种拒绝、`Authorization` 头兜底 |
| `WebSocketNotificationPusherTest` | 4 | `event` 信封格式、离线不推、空参数不抛、序列化失败不外抛 |
| `RedisDiaryDetailCacheTest` | 10 | JSON 往返（含 `LocalDate`/标签）、TTL、坏数据自愈删除、读写故障降级、失效幂等 |
| `RateLimitServiceTest` | 11 | 额度内放行/到额拒绝、先裁剪再计数、维度隔离、`limit<=0` 关闭、Redis 故障 fail-open、同毫秒成员不冲突 |

![Service 层覆盖率明细](docs/images/coverage-service.png)

> 未覆盖的 Service 代码主要是 `switch` 的 `default` 防御分支（作者侧收到审核动作、审核侧收到作者动作），从公开接口不可达。

### 端到端验证（真实端口 + 真实 MySQL + 真实 Redis）

WebSocket、限流、缓存这三样单元测试覆盖不到"装配起来能不能跑"，所以另有两个脚本对着 8080 真跑一遍：

| 脚本 | 验的东西 | 结果 |
|---|---|---|
| `scripts/e2e-ws.mjs` | 作者连 WS → 审核员审核通过 → 作者端收到推送；顺手验 `ping/pong` 与伪造令牌被拒 | **10 项全过**：握手通过、pong 正常、收到 `{"event":"notification","data":{"title":"你的日记已通过审核"}}`、`token=garbage` 无法建连 |
| `scripts/e2e-limit.mjs` | 连续建日记直到触发限流；读详情后检查缓存键与 TTL；编辑后确认缓存被清 | **6 项全过**：第 21 次返回 `429 / 42901`，`diary:detail:<id>` TTL=120，编辑后键被删除，测试数据已回滚 |

跑法（需要后端 8080 + MySQL + Redis 都在）：

```bash
node scripts/e2e-ws.mjs
node scripts/e2e-limit.mjs
```

## 附加分申请

对照任务书第六节，以下七项按"做完整"的标准申请。图形验证码、对接外部系统、无障碍访问未做，原因写在最后的「未做项如实说明」里。

### 1. 架构升级：DDD 分层 + 六边形（端口与适配器）— 申请 +2

- **做了什么**：后端按 `interfaces / application / domain / infrastructure` 四层组织，领域层零框架依赖；跨层通过 `application/port` 下的接口反转依赖（`TokenIssuer`、`SessionInvalidator`、`OperationLogAppender`、`StatsQueryPort`、`UserQueryPort` 等），基础设施层提供实现。
- **代码位置**：`backend/src/main/java/com/daytrace/{domain,application,infrastructure,interfaces}`；端口在 `application/port/`，实现在 `infrastructure/`。
- **如何验证**：`domain` 包里搜不到任何 `org.springframework` 或 `com.baomidou` 的 import；`DiaryStateMachineTest`、`DiaryTest` 等 100+ 用例不启动 Spring、不连数据库即可跑完。
- **架构图**：见上文「系统架构」两张图。

### 2. WebSocket 实时更新 — 申请 +2

审核通过 / 驳回 / 下架、举报成立 / 不成立，五类结果都会在事务提交后推给当事人，前端不刷新页面即可看到。

- **做了什么**：原生 `WebSocketHandler`（不引 STOMP），端点 `/ws/notify`；握手阶段做完令牌三道校验；一个用户多标签页/多设备各占一条连接，事件线程推送时逐条发送。
- **代码位置**：`infrastructure/websocket/`（`WebSocketConfig`、`WsHandshakeInterceptor`、`NotificationWebSocketHandler`、`WsSessionRegistry`、`WebSocketNotificationPusher`）+ `application/port/NotificationPusher` 端口；触发点在 `infrastructure/notification/NotificationEventListener`——**先落库、再推送**，前端收到推送后点进详情一定能查到这条通知。
- **如何验证**：作者连 `ws://localhost:8080/ws/notify?token=<accessToken>`，审核员审核通过，作者端 100ms 内收到
  `{"event":"notification","data":{"type":"DIARY_APPROVED","title":"你的日记已通过审核",...}}`。
  实测脚本见「测试」章节的端到端说明（10 项全过，含伪造令牌被拒）。
- **几个刻意的取舍**：
  - **令牌只能走查询串**。浏览器的 `WebSocket` 构造器不允许自定义请求头，`Authorization` 头带不上去；因此 `SecurityConfig` 里 `/ws/**` 是 permitAll——放行到握手，真正的拒绝在 `WsHandshakeInterceptor` 里，且与 HTTP 侧同样校验黑名单与 `tokenVersion`，不会出现"HTTP 401 但连接还活着"的漏洞。
  - **不做订阅协议**。推送目标由握手令牌决定，客户端发任何消息都不能改变自己收谁的通知，少一个越权面。
  - **`ConcurrentWebSocketSessionDecorator` 包一层**。推送来自事件线程，同一会话可能并发写，原生 `WebSocketSession` 不保证线程安全，并发写会把帧写坏。

### 3. 高级中间件（Redis）— 申请 +0.5

Redis 在项目里承担四个职责中的三个，第四个（图形验证码）未做，如实标注：

| # | 用途 | 实现位置 | 说明 |
|---|---|---|---|
| ① | 令牌黑名单 | `infrastructure/security/TokenBlacklist` | 登出把 `jti` 写入，TTL = 令牌剩余有效期；命中即 401 |
| ② | 日记详情缓存 + 失效策略 | `infrastructure/cache/RedisDiaryDetailCache` | 缓存 `DiaryDetail` 读模型（不是 HTTP 响应，避免按用户串味），TTL 2 分钟；**所有失效统一挂在 `DiaryRepositoryImpl` 的 `save`/`softDelete`**，新增状态流转时不会漏删 |
| ③ | 滑动窗口限流 | `infrastructure/cache/RateLimitService` + `RateLimitAspect` + `@RateLimit` | ZSET 按时间戳裁剪计数，比"INCR+EXPIRE"的固定窗口准（后者在窗口交界处会放过两倍流量）；已用于登录（10 次/分/IP）、新建日记（20 次/天/人）、提交举报（10 次/天/人） |
| ④ | 图形验证码 | — | **未做**。登录失败锁定已能挡住在线爆破，验证码的边际收益低，本期没排期 |

另有一处用法不算附加分但同样走 Redis：`TokenVersionCache`，把"令牌版本号"缓存 5 分钟，鉴权路径上省一次主键查询，写操作后主动 evict。

- **如何验证**：`RedisDiaryDetailCacheTest`、`RateLimitServiceTest`（21 个用例）；接口层面用 `redis-cli keys 'daytrace:rate:*'` 能看到计数键、`ttl diary:detail:<id>` 返回 120。
- **降级取舍**：四个用途在 Redis 故障时**全部 fail-open**（黑名单按未拉黑、缓存按未命中、限流按放行），理由是缓存型依赖挂掉应该表现为"变慢/失去防护"，而不是"全站写不了"。答辩若问"Redis 挂了怎么办"，答案就在这三个类的 catch 分支里。

### 4. 安全增强 — 申请 +1

五项全落地，不是只做一项：

| 能力 | 实现位置 | 验证方式 |
|---|---|---|
| Access / Refresh 双令牌轮换 | `JwtTokenProvider`、`AuthApplicationService#refresh` | 用访问令牌去刷新、用已作废的 jti 刷新、用旧版本号刷新，三者均被拒绝（`AuthApplicationServiceTest`） |
| 登录失败锁定 | `User#onLoginFailure`、`LoginAttemptRecorder` | 连续失败达阈值后锁定 15 分钟，锁定判断发生在验密码之前，避免响应时间泄露密码正确性 |
| 操作审计日志 | `@AuditLog` + `OperationLogAspect`（AOP，`HIGHEST_PRECEDENCE + 100`） | **失败的越权尝试也会留痕**；密码与令牌入库前已脱敏；审计写入失败不影响业务返回值 |
| 数据级权限 | `DaytracePermissionEvaluator` + Service 内 `assertOwnedBy` | alice 改 bob 的日记返回 403；把 URL 里的 ID 换成别人的同样被拦 |
| 接口限流 | `@RateLimit` + Redis 滑动窗口 | 连续建第 21 篇日记返回 `429 / 42901`，提示语由注解给出 |

另有：登出把 jti 加入 Redis 黑名单（旧令牌立即 401）、改密/禁用/改角色递增 `tokenVersion` 让全部会话失效、参数化查询（无 SQL 拼接）。

### 5. 自动化测试进阶：CI 自动运行测试 — 申请 +0.5

- **做了什么**：`.github/workflows/backend-ci.yml`，push 与 PR 到 `main` 时自动跑 `mvn test jacoco:report`，并把覆盖率与 surefire 报告作为 artifact 上传。
- **如何验证**：GitHub 仓库 Actions 页签下的 `backend-ci` 运行记录（已跑通，两次 success）。
- **附带说明**：测试全部是纯单元测试（Mockito + MockMvc），不依赖 MySQL/Redis，所以 CI 里不需要起任何服务容器。本地等价命令是 `scripts/ci-local.bat`。

### 6. 容器化一键部署（Docker Compose）— 申请 +0.5

- **做了什么**：`docker-compose.yml` 编排 MySQL、Redis、后端、前端四个服务；两个多阶段 Dockerfile（后端 `maven → temurin-jre`，前端 `node → nginx`）；`frontend/nginx.conf` 负责 SPA 回落与 `/api`、`/ws` 反代（WebSocket 的 `proxy_read_timeout` 放大到 3600s，否则长连接每分钟被掐一次）；MySQL 首次启动自动执行 `schema.sql` + `data.sql`。
- **零配置可跑**：宿主机端口参数化（`DTP_MYSQL_PORT` / `DTP_REDIS_PORT` / `DTP_BACKEND_PORT` / `DTP_FRONTEND_PORT`），本地已有 MySQL 占着 3306 也不冲突。
- **如何验证**：本机实跑 `docker compose up -d --build`，四容器全部 running，MySQL 自动初始化 16 表 / 6 用户 / 4 角色 / 29 权限码，后端 10 秒内启动，接口 7 项冒烟全过，前端与 `/api` 反代均返回 200。逐项结果见上面「一键启动（Docker Compose）」章节的实测表。

### 7. AI 集成：通义千问真实 API — 申请 +1

- **做了什么**：接入阿里云百炼的通义千问（DashScope OpenAI 兼容端点），提供日记摘要、标签推荐、情绪分析三个接口。按 DDD 四层落地：`application/port` 定义 `AiProvider` 端口，`infrastructure/ai/OpenAiCompatibleAiProvider` 用 Spring `RestClient` 实现真实 HTTP 调用（零新增依赖），`AiApplicationService` 做归属校验→调用→审计。
- **不做假**：没有本地规则降级，没配 Key 直接返回 `503 AI 服务暂时不可用`，绝不把规则拼出来的文本伪装成大模型结果。默认模型 `qwen3.7-plus`（百炼新人免费额度覆盖），Key 只走环境变量 `DASHSCOPE_API_KEY`，不写进任何仓库文件。
- **边界与成本**：能力级 `ai:summary` 四个角色都有（每个用户都能对自己的日记用），数据级强制校验只有作者本人能处理；`ai_call_log` 记录每次调用的 token / 耗时 / 成败，失败也留痕；`@AuditLog` + `@RateLimit`（60 次/小时/用户）双保险防止刷接口烧配额。
- **代码位置**：`application/service/AiApplicationService`、`application/port/Ai*`、`infrastructure/ai/AiProperties` + `OpenAiCompatibleAiProvider`、`infrastructure/persistence/AiCallLog*`、`interfaces/controller/AiController`。
- **如何验证**：`OpenAiCompatibleAiProviderTest` 用本地 HTTP 桩真发请求，断言请求体、`Authorization` 头与响应解析；`AiApplicationServiceTest`（7 例）覆盖归属校验与成功/失败审计；`AiControllerTest`（3 例）验证权限与返回。全量 `mvn test` **500 个用例全过**。配好 Key 后 `POST /api/ai/summary/{自己的日记ID}` 返回真实摘要与 token 用量。

### 未做项如实说明

| 附加项 | 状态 |
|---|---|
| 自然语言搜索 | **未做**。AI 摘要 / 标签推荐 / 情绪分析三项已实现（见附加分第 7 项），自然语言搜索本期未排期 |
| 图形验证码 | **未做**（见上表 ④） |
| 对接外部系统 | **未做**（无二维码、邮件、支付、对象存储） |
| 无障碍访问 | **未做**（前端由组员负责，未做专项适配） |


## 第三方代码声明

本项目未使用任何现成后台脚手架（RuoYi / JeecgBoot / Pig 等）作为基础，认证、权限与业务代码均为自行实现。

第三方依赖：Spring Boot、Spring Security、MyBatis-Plus、jjwt、SpringDoc、Hutool（如有）等，均为通过 Maven 引入的开源库。

## AI 使用说明

| 维度 | 说明 |
|---|---|
| 工具 | WorkBuddy（Claude / DeepSeek 驱动） |
| 用在 | 架构方案对比、建表脚本初稿、单元测试用例补全、错误信息与注释措辞、README 排版 |
| 不用在 | 不做"一句话生成整个模块后直接提交"；涉及安全的代码（BCrypt / JWT / 权限拦截 / 防水平越权）先自己写，再让 AI 对照审查 |
| 记录方式 | 每条都写清「prompt 原文 → AI 产出 → 我改了什么、为什么」，见 [docs/prompts.md](docs/prompts.md) |

核心 prompt 共 6 条，覆盖认证、RBAC、日记状态机、举报流、操作审计、站内通知。其中最值得看的是在 `docs/prompts.md` 第 4 条：AI 给的"举报成立时联动下架"方案把下架和改状态放在同一个事务里，一旦被举报日记已不是 `PUBLISHED`，`takedown()` 抛 409 会让整笔事务回滚 —— 举报永远停在待处理，且每次重试都是同样结果。改法是举报只下结论，下架交给日记模块自己判断。

## 文档

- [项目计划与框架设计](docs/项目计划.md)
- [AI 使用说明与核心 prompt](docs/prompts.md)
