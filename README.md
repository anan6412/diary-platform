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

（待补充：ER 图 + 13 张表用途说明）

## 功能清单

（待补充：按角色列出已实现功能）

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

后台管理（细粒度权限，注解写在方法上）：

| 方法 | 路径 | 说明 | 所需权限 |
|---|---|---|---|
| GET | `/api/admin/users` | 用户分页，支持关键词/状态/角色过滤 | `user:list` |
| GET | `/api/admin/users/{id}` | 用户详情 | `user:list` |
| PATCH | `/api/admin/users/{id}/status` | 启用/禁用（禁用后令牌立即失效） | `user:manage` |
| POST | `/api/admin/users/{id}/unlock` | 手动解锁并清零失败计数 | `user:manage` |
| PUT | `/api/admin/users/{id}/roles` | 覆盖式分配角色 | `user:manage` |
| GET | `/api/admin/roles` | 角色列表，含已授权限 ID | `role:manage` 或 `user:list` |
| GET | `/api/admin/permissions` | 全部权限点 | `permission:list` 或 `role:manage` |
| PUT | `/api/admin/roles/{id}/permissions` | 重设角色权限（ADMIN 锁定） | `role:manage` |

其余业务接口（日记、标签、审核、举报、公告、统计、AI）随迭代补充。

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
| 超级管理员 ADMIN | `admin` | `Admin@123` | 用户管理、角色权限管理、系统配置 |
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

当前 30 个用例，全部是纯单元测试——不启动 Spring 上下文、不连数据库，跑完约 2 秒：

| 测试类 | 用例数 | 覆盖内容 |
|---|---|---|
| `UserTest` | 10 | 注册校验（用户名/邮箱/密码哈希）、登录失败计数、阈值触发锁定、锁定按时间自动过期、禁用账号、令牌版本递增 |
| `JwtTokenProviderTest` | 8 | 双令牌签发互异、access 与 refresh 的 jti 不同、载荷完整还原、篡改签名、已过期、签发者不匹配、空串与非法格式 |
| `PasswordStrengthValidatorTest` | 12 | 合法密码、纯数字、纯字母、过短、过长、含空格、含中文、null 交给 `@NotBlank`、8 位与 20 位边界 |

覆盖率报告在 `target/site/jacoco/index.html`（JaCoCo 已绑定 test 阶段）。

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
