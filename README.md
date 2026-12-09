# 日迹 Diary Platform

> 面向个人记录与轻社区分享的日记平台，支持 AI 辅助整理、公开内容审核与举报治理。

个人日记 + 轻社区分享。用户记录日常并决定是否公开；公开内容经审核员审核后进入社区流，违规内容可被举报并能被及时下架；平台借助国产大模型为日记自动生成摘要、情绪标签与标签推荐。

## 目标用户

- **个人记录者**：需要一个纯粹的、数据归属于自己的日记本
- **愿意分享的写作者**：希望把部分日记公开，但不想自己暴露在无审核的公开流里
- **平台运营方**：需要内容审核、举报治理与内容运营能力

## 团队与分工

| 姓名 | 学号 | 负责模块 | 主要文件/目录 | 贡献比例 |
|---|---|---|---|---|
| 待填 | 待填 | 认证与 RBAC、日记与状态机、AI 与 WebSocket、架构与文档 | `domain/`、`application/`、`interfaces/controller/{Auth,User,Role,Diary,Review,Ai}*`、`infrastructure/{security,ai,websocket}` | 70% |
| 待填 | 待填 | 公告模块、标签模块、单元测试与接口测试 | `AnnouncementController`、`TagController`、`src/test/java/**` | 30% |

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
| AI | DeepSeek `deepseek-chat`（OpenAI 兼容） | — |

## 系统架构

（待补充：系统架构图、后端分层图、鉴权时序图）

## RBAC 设计

（待补充：角色列表、角色×权限矩阵、校验实现位置）

## 数据库设计

（待补充：ER 图 + 14 张表用途说明）

## 功能清单

按角色列出**当前代码里真的能用**的能力（对外接口为证，不含规划项）：

| 角色 | 已实现 |
|---|---|
| 访客 | 注册、登录、用户名/邮箱占用检查、公开日记流、标签库 |
| 普通用户 `USER` | 日记增删改查（含标签）、提交/撤回公开申请、已发布转私密、举报他人已公开日记、查看自己的举报进度、阅读已发布公告、查看站内通知（审核与举报结果） |
| 审核员 `REVIEWER` | 待审队列（先提交先审）、通过/驳回/强制下架、审核流水时间线、举报队列与判定、判定成立时联动下架 |
| 运营 `OPERATOR` | 公告全流程（发布/编辑/置顶/下线/重新发布/软删除）、标签库增删改、平台数据看板（`stats:view`） |
| 管理员 `ADMIN` | 用户管理（增删改查、禁用/解锁、分配角色）、角色管理（增删改查、授权，改权限即时踢下线）、全量日记与举报查看、公告管理、操作审计日志查询（按模块/人/成败/时间筛选） |

**已落地但清单里不显眼的四条**：禁用账号或改角色会立刻让该用户所有令牌失效（`tokenVersion` + Redis 黑名单）；举报处理与日记下架都会留下操作人角色快照，事后可追；所有写操作都有审计记录，**被拒的越权尝试也记**，密码与令牌在入库前已完成脱敏；公告的「置顶 ⇒ 前台可见」由领域对象自己维护——下线时自动收回置顶位，已下线公告不允许置顶。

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

其余业务接口（举报、公告、统计、AI）随迭代补充。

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

当前 **301 个用例**，全部不启动完整 Spring 上下文、不连数据库，跑完约 15 秒：

| 测试类 | 用例数 | 覆盖内容 |
|---|---|---|
| `AuthApplicationServiceTest` | 27 | 注册查重/默认角色缺失/空用户名；登录成功与失败、锁定在验密码之前判断、禁用账号；刷新令牌的空值/误用访问令牌/已拉黑/账号不存在/已禁用/版本落后六种拒绝；登出按剩余 TTL 拉黑；`/me` 与权限快照回源数据库 |
| `DiaryApplicationServiceTest` | 22 | 新建一律落草稿、标签不存在 404、审核中不可编辑、跨作者改/删 403、提交/撤回/收回三种流转、可见性三选一、`allowedActions` 按身份过滤、列表强制带作者 |
| `DiaryAuditServiceTest` | 14 | 待审队列只查 PENDING、通过/驳回/下架留痕、驳回理由必填、非法流转 409、不能审自己的日记、流水时间线映射、动作按权限过滤 |
| `ReportApplicationServiceTest` | 9 | 举报落库、不能举报自己、草稿与私密不可举报、重复举报 409、目标不存在 404、我的举报只含本人 |
| `ReportHandleServiceTest` | 10 | 判定成立/驳回、联动下架、无 `diary:takedown` 拒绝下架、日记已转私密/已删时跳过下架、不能处理自己的举报、重复处理 409 |
| `UserManagementServiceTest` | 11 | 禁用自己、最后一个管理员保护、重复操作幂等、角色分配后令牌版本递增与缓存清理 |
| `RoleManagementServiceTest` | 6 | ADMIN 权限集锁定、覆盖式授权、批量令牌失效、未知权限 ID 拒绝 |
| `LoginAttemptRecorderTest` | 3 | 失败计数落库、到达阈值锁定并清零、阈值以下不锁 |
| `OperatorSnapshotTest` | 4 | 顶级角色优先取（ADMIN > REVIEWER > OPERATOR > USER）、无角色记 UNKNOWN |
| `TagApplicationServiceTest` | 2 | 标签列表映射、空库返回空列表而非 null |
| `OperationLogServiceTest` | 6 | 分页越界收敛（page<1→1、size≤0→20）、size 上限 100、时间范围传反自动对调、空白归一为 null、查询条件原样透传、模块下拉 |
| `DiaryControllerTest` | 8 | HTTP 契约：创建返回草稿、空标题/未来日期 400、详情与动作、分页透传、删除 data 为 null、409 与 403 的错误码映射 |
| `AdminDiaryControllerTest` | 7 | 队列、通过时意见透传、省略请求体不报错、驳回缺理由 400、下架、审核流水、日记不存在 404 |
| `AuthControllerTest` | 7 | 登录返回双令牌、失败统一 401/40101、空用户名 400、重名 409、弱密码被注解拦下、注册响应不含密码字段、登出透传身份 |
| `AdminOperationLogControllerTest` | 5 | 默认分页参数、全部筛选条件绑定、size 超限由构造器收敛、时间范围传反自动对调、模块下拉 |
| `UserTest` | 10 | 注册校验（用户名/邮箱/密码哈希）、登录失败计数、阈值触发锁定、锁定按时间自动过期、禁用账号、令牌版本递增 |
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

覆盖率报告在 `target/site/jacoco/index.html`（JaCoCo 已绑定 test 阶段，`mvn test` 后直接打开即可）。

实测数字（2026-12-07，301 个用例）：

| 范围 | 行覆盖 | 说明 |
|---|---|---|
| **Application Service 层** | **96.1%**（468/487） | 任务书要求 ≥60%，共 12 个服务；`AnnouncementService` 70.7%，其余多为 100% |
| **Domain 层** | **97.5%**（347/356） | 聚合根、状态机、值对象 |
| 审计切面与脱敏 | 89.2%（99/111） | 切面 85.9%、脱敏器 100%；未覆盖的全部是异常降级分支 |
| Interfaces 层 | 38.7%（53/137） | 五个 Controller 的 HTTP 契约已测；公告两个 Controller 只有端到端冒烟覆盖 |
| Infrastructure 层 | 19.5%（199/1022） | 主要是 PO 的 Lombok 读写方法与 MyBatis Mapper 声明，需要集成测试才能覆盖 |
| 整体 | 55.9%（1210/2164） | 被 PO/Mapper 的样板代码拉低，不代表业务逻辑质量 |

> 未覆盖的 Service 代码主要是 `switch` 的 `default` 防御分支（作者侧收到审核动作、审核侧收到作者动作），从公开接口不可达。

覆盖率报告截图：

<!-- 待补：打开 backend/target/site/jacoco/index.html，截取页面顶部含 98.4% 的表格，
     存为 docs/images/coverage.png，然后把下面这行取消注释 -->
<!-- ![JaCoCo 覆盖率报告](docs/images/coverage.png) -->

> 截图需人工补一张（本机无头浏览器不可用，无法自动生成）。位置：`docs/images/coverage.png`。

## 附加分申请

（待补充：每一项做了什么、代码位置、如何验证）

## 第三方代码声明

本项目未使用任何现成后台脚手架（RuoYi / JeecgBoot / Pig 等）作为基础，认证、权限与业务代码均为自行实现。

第三方依赖：Spring Boot、Spring Security、MyBatis-Plus、jjwt、SpringDoc、Hutool（如有）等，均为通过 Maven 引入的开源库。

## AI 使用说明

核心 prompt 见 [docs/prompts.md](docs/prompts.md)。

## 文档

- [项目计划与框架设计](docs/项目计划.md)
- [AI 使用说明与核心 prompt](docs/prompts.md)
