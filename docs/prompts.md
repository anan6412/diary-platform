# AI 使用说明与核心 Prompt

> 任务书 5.3 第 13 项要求：列出使用的 AI 工具、用在哪些模块，并给出生成核心代码的 prompt 原文（至少覆盖认证、RBAC 权限校验、核心业务流程），每条注明对应代码文件和自己做了哪些修改。

## 使用的 AI 工具

- **WorkBuddy（Claude / DeepSeek 驱动）**：架构方案对比、建表脚本初稿、单元测试用例补全、错误信息与注释的措辞打磨、README 排版。
- 用于**讨论与初稿**，不用于"一句话生成整个模块后直接提交"。

## 使用边界

- AI 产出的代码逐行读过，能解释每一行为什么这么写；不能解释的不合并。
- 涉及安全的代码（BCrypt、JWT 签发与校验、权限拦截、防水平越权）先自己写，再让 AI 做对照审查；它的建议要能说服我才会改。
- 下文每条都记录了"AI 给的东西哪里不对、我怎么改的"——这些修改本身就是最值得写的部分。

---

### 1. 认证：双令牌 + 登出立即失效 + 登录失败锁定

**对应文件**：`application/service/AuthApplicationService.java`、`infrastructure/security/JwtTokenProvider.java`、`domain/model/User.java`

**Prompt 原文**

```
给 Spring Boot 3 + Spring Security 6 设计一套无状态认证，要求：
1. 访问令牌 2 小时、刷新令牌 7 天，刷新时轮换；
2. 退出登录必须让当前令牌立刻失效（只删前端 token 不算）；
3. 登录失败要锁定，但不能泄露"用户不存在"还是"密码错误"，响应时间也不能泄露；
4. 禁用账号、改密码、改角色后，旧令牌要马上作废；
5. 密码用 BCrypt，任何接口都不返回密码字段。
先给方案和取舍，再给代码。
```

**AI 产出**

JWT 双令牌 + Redis 黑名单（按 `jti` 拉黑，TTL 等于令牌剩余寿命）+ 用户表 `token_version`；失败计数与 `locked_until` 落在 `sys_user` 上（不做定时任务解锁，按时间自然过期）。

**我的修改**

- **把"锁定判断"挪到验密码之前**。AI 初版是先 `matches()` 再判断锁定，这样"账号被锁"的请求比"密码错误"的请求慢 100ms（要跑一次 BCrypt），等于免费提供一个账号状态探测接口。
- **登录失败与用户不存在走同一条路径**：用户不存在时也执行一次假的 BCrypt 比对，否则响应时间差直接把"这个用户名存不存在"泄露出去。
- **刷新接口显式拒绝用访问令牌换新令牌**：AI 初版没区分 `type` 声明，拿着 access token 也能刷新，等于把 2 小时的有效期无限延长。
- **登出用"黑名单 + 剩余 TTL"而不是"删除整份白名单"**：无状态令牌没有服务端会话可删，黑名单是唯一能立刻生效又不破坏无状态的做法。

---

### 2. RBAC：权限细到操作级 + 资源级归属校验

**对应文件**：`infrastructure/security/DaytracePermissionEvaluator.java`、`interfaces/controller/DiaryController.java`、`application/service/DiaryApplicationService.java`

**Prompt 原文**

```
不要用 URL 前缀做权限（/api/admin/** 全归管理员这种），权限要细到操作：
diary:audit 和 diary:takedown 必须是两条独立权限。
另外"只能改自己的日记"这类归属校验不能写在 Controller 的 if 里，要能复用。
给我一个自定义 PermissionEvaluator 的设计，说明能力级和资源级两种用法。
```

**AI 产出**

`hasPermission(null, 'diary:audit')` 走能力级；`hasPermission(#id, 'diary', 'update:own')` 走资源级，由 Evaluator 反查资源归属再判定。

**我的修改**

- **`:own` 后缀自动蕴含归属校验**，不能只查权限码。否则任何有 `diary:update:own` 的人把 URL 里的 ID 换成别人的就能改别人的日记——这是最典型的水平越权。
- **未注册的资源类型默认拒绝**，而不是默认放行：写错资源名时宁可 403，也不要悄悄放开。
- **Service 内再校验一次归属**（`assertOwnedBy`）。注解是 AOP 代理，同类的内部方法互调会绕过代理，只靠注解迟早出洞。
- **权限不足也记审计**：`@AuditLog` 切面的 order 设为 `HIGHEST_PRECEDENCE + 100`，比 Security 的方法鉴权更外层，所以 403 的请求也会留痕——"谁在什么时候试图越权"比"谁成功做了什么"更有价值。

---

### 3. 日记状态机：6 态与非法流转

**对应文件**：`domain/statemachine/DiaryStateMachine.java`、`domain/model/DiaryStatus.java`、`domain/model/DiaryAction.java`

**Prompt 原文**

```
日记有 6 个状态：DRAFT / PENDING / PUBLISHED / REJECTED / PRIVATE / TAKEN_DOWN，
不同角色负责不同步骤：作者提交、审核员通过或驳回、审核员下架、作者转私密。
请用一张 6×6 的转移表实现状态机，非法流转抛 409，并给出每个状态下"当前用户可执行的动作"计算方法。
```

**AI 产出**

枚举 + `EnumMap<DiaryStatus, EnumSet<DiaryAction>>` 的转移表，`DiaryStateMachine.canTransition / assertTransition`，40 个测试覆盖 8 条合法转移与 28 条非法转移。

**我的修改**

- **`TAKEN_DOWN` 定为终态**：AI 初版允许从下架状态"重新提交审核"，等于给违规内容留了一条复活通道。下架只能由作者另写一篇。
- **`allowedActions` 按身份 + 权限双重过滤**。AI 初版只看状态表，结果作者在自己日记的详情里看到了"通过/驳回"按钮——按钮点了会 403，但演示时很难看。现在审核动作只对有 `diary:audit` 的人返回。
- **状态流转与可见性联动**：转私密时把 `visibility` 一并改掉，否则会出现"私密但仍在公开流"的矛盾数据。
- **审核流水单独落表**（`diary_audit_record`）而不是只更新 `diary.status`：答辩被问"这篇被谁驳回的"时要有据可查，只存当前状态答不了。

---

### 4. 举报流：判定成立时联动下架（这里 AI 给的方案有 bug）

**对应文件**：`application/service/ReportHandleService.java`、`domain/model/Report.java`

**Prompt 原文**

```
举报单有 PENDING / ACCEPTED / REJECTED 三态。判定成立时如果举报人勾了"同时下架"，
要把被举报日记下架。要求：同一人对同一篇只能举报一次（并发也要拦住），
处理是终态，重复处理返回 409。
```

**AI 产出**

判定成立 → 调 `DiaryAuditService.takedown()` → 更新举报状态，整段放在一个事务里。

**我的修改（这是本项目最值得讲的一个坑）**

- **AI 方案会让举报永久卡死**：如果那篇日记此刻不是 `PUBLISHED`（作者已转私密、已删除、已被别人下架），`takedown()` 抛 409 → 整个事务回滚 → **举报状态也没更新，永远停在 PENDING，而且再处理还是同样的报错**。
- 改成：**举报只下结论，不负责流转日记状态**。日记该不该下架是日记模块的事，举报模块只在"能下架"时顺手触发一次，失败就跳过（记日志）。
- **联动下架用 `AFTER_COMMIT` 事件**而不是同事务调用：事务回滚了就不该有"已下架"的副作用。
- **并发去重靠唯一索引** `uk_report_diary_reporter`，不靠"先查后插"——查重只是为了给友好提示，最终裁决者是数据库。

---

### 5. 操作审计：失败的操作也要留痕

**对应文件**：`interfaces/annotation/AuditLog.java`、`infrastructure/audit/OperationLogAspect.java`、`infrastructure/audit/SensitiveDataMasker.java`

**Prompt 原文**

```
用 AOP 做操作审计：谁、什么时间、从哪个 IP、调了哪个接口、成功还是失败、耗时多久。
要求：被权限拦下的请求也要记；密码和令牌不能进日志；写日志失败不能影响业务返回。
```

**AI 产出**

`@AuditLog(module, action)` + `@Around` 切面 + `@Async` 落库。

**我的修改**

- **切面 order 必须是 `HIGHEST_PRECEDENCE + 100`**：要比 Security 的方法鉴权（`AuthorizationManagerBeforeMethodInterceptor`）和事务拦截器都更外层。AI 初版没指定 order，结果越权请求在进入切面之前就被拦掉，"失败留痕"这条等于没实现。
- **异步落库用独立线程池**（`auditExecutor`），不复用默认 `@Async` 池：审计写慢了不能拖慢业务，也不能把业务线程池占满。
- **脱敏在入库前做**，不在查询时做：日志表一旦落进明文密码，事后脱敏毫无意义。
- **登录请求没有 `userId`**（切面执行时还没认证），从请求体反射取用户名并脱敏，专门加了用例覆盖。

---

### 6. 站内通知：事务后事件监听

**对应文件**：`infrastructure/notification/NotificationEventListener.java`、`domain/model/Notification.java`

**Prompt 原文**

```
审核通过/驳回/下架、举报成立/驳回，都要给当事人发一条站内通知。
通知不能因为自身失败而影响主流程，也不能在事务回滚后还发出去。
设计一下落库与推送的边界，通知内容长度超限时怎么处理。
```

**AI 产出**

`@TransactionalEventListener(phase = AFTER_COMMIT)` + `REQUIRES_NEW` 订阅两个领域事件，落 `notification` 表。

**我的修改**

- **超长内容截断而不是抛异常**：通知是业务提交后的副作用。若因"驳回理由太长"抛异常，审核已经成功、通知却丢了，日志里只剩一行看不懂的堆栈。少半句话的通知比什么都没有好。
- **异常必须自己吞掉**（打 warn 日志）：`AFTER_COMMIT` 阶段抛出的异常会冒到调用方，把"已经成功的审核"变成前端看到的 500。
- **标他人通知与标不存在的通知返回同一个 40410**：区分开就能拿 ID 递增试探平台今天产生了多少条通知。
- **标已读不记操作审计**：不改业务数据、量又大，记进去只会把真正的写操作淹掉。
