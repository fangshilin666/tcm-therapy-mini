# 面试追问清单 · 中医理疗馆预约系统

> 按「必问 → 高频 → 加分」排序，每题只给答题骨架，面试时用自己的话展开。标 ★ 的是几乎一定会问的。

---

## 一、开场与项目整体

**★1. 用 1 分钟介绍一下这个项目。**
中医理疗馆在线预约系统。后端 Spring Boot 2.7 + MyBatis-Plus + MySQL 8 + JWT，5 张表、12 个接口，覆盖注册登录、项目/理疗师浏览、号源查询、预约下单、取消、后台确认完成；前端是一个原生 H5 预约页，直接打在 jar 的 static 目录里。最核心的点是预约防超卖和状态机。

**★2. 为什么表拆成 5 张？`schedule` 和 `appointment` 不是重复吗？**
不重复。`schedule` 是**库存**（理疗师某天某时段放不放号、被没被占），`appointment` 是**订单**（谁、约了什么项目、状态）。取消时只改订单状态并把库存释放回 `AVAILABLE`，不需要删订单；排班也能独立维护。

**3. 完整预约链路讲一遍。**
登录拿 token → `GET /schedules?therapistId=&date=` 看号源 → `POST /appointments`（校验号源存在、状态 AVAILABLE、未过期、项目上架 → CAS 占号 → 插入订单 PENDING）→ 用户可 `POST /appointments/{id}/cancel` → 管理员 `confirm` → `complete`。

**4. 最有技术含量的地方是哪里？**
预约防超卖：没有用分布式锁，而是用 `UPDATE ... WHERE id=? AND status='AVAILABLE'` 把「判断」和「修改」合并成一条原子写，靠 InnoDB 行锁串行化；失败直接 409，实现简单且没有额外组件。

**5. 写了多久 / 有没有参考别人的？**
如实说：约 30 多个类，独立完成，局部思路参考过黑马点评的「一人一单」秒杀防重（把锁粒度从用户换成了号源记录），并按取消释放号源的业务做了改造。

---

## 二、预约防超卖（★必挖，至少 5 分钟）

**★1. 为什么这一条 UPDATE 就能防重复预约？**
`status='AVAILABLE'` 的条件让「判断」和「修改」在数据库内是一个原子操作。InnoDB 对唯一索引命中的记录加排他行锁，并发请求在这一行上排队，只有一个能把它从 AVAILABLE 改成 BOOKED。

**★2. 两个请求同时执行具体会发生什么？**
T1 先拿到行锁，改成 BOOKED 后提交；T2 在行锁上阻塞，T1 提交后 T2 获得锁并做**当前读**，看到最新值 BOOKED，不满足 WHERE 条件，影响行数 0 → 返回 409「该时段刚被约走」。

**3. 为什么不用 `synchronized`？**
锁的是 JVM 方法，只对单实例有效，多实例部署就失效；粒度是整个方法，会把不同号源的预约也串行化；而数据库行锁天然按号源记录、跨实例生效。

**★4. 为什么不用 Redis 分布式锁（Redisson）？**
单库单号源场景数据库行锁已经足够，并且和事务天然绑定。Redis 锁要额外处理续期/看门狗、误删（value 校验或 Lua）、主从切换丢锁、以及「锁在事务提交前释放」的问题。只有多库分表、或竞争的不是数据库行时才值得上。

**★5. 那唯一索引 `uk_therapist_slot` 是防什么的？**
防**重复排班**：同一理疗师、同一天、同一开始时间只能有一条号源记录，避免出现两条 AVAILABLE 记录让 CAS 分别改到两行。它不是防同一号源多次下单的——那个靠 CAS。并发注册手机号那才是唯一索引 `uk_phone` 兜底。

**★6. `@Transactional` 什么情况下会失效？**
自调用（同类里 A 调 B，没走代理）、非 public 方法、异常被 catch 没重新抛、默认只回滚 RuntimeException/Error（所以写了 `rollbackFor = Exception.class`）、多线程、数据库引擎不支持事务、传播行为设成了 `REQUIRES_NEW` 等。

**7. 先 update 再 insert，insert 抛异常怎么办？**
`create` 上有 `@Transactional(rollbackFor = Exception.class)`，insert 失败整个事务回滚，号源回到 AVAILABLE，不会出现「号被占了但没订单」。

**8. 取消后号源变回 AVAILABLE，会不会被两个人同时抢到？**
不会。重新开放后仍是同一条 CAS UPDATE，同一时刻只有一个请求影响行数为 1。

**9. 除了数据库行锁/CAS，还有什么方案？**
乐观锁版本号（多一次查询）、Redis `SETNX` 预扣库存 + 异步落库（要处理 Redis 与 DB 一致性）、MQ 串行化（只能单消费者）。各有代价，本项目选了最简单可靠的。

**10. 为什么加锁顺序是先 `schedule` 后 `appointment`？**
先占库存再落单，保证失败回滚时库存释放；且两次写都在同一事务内，不会出现交叉死锁。

---

## 三、状态机与业务边界

**★1. 为什么用条件更新，不先 select 再 update？**
先查后改是 TOCTOU 问题：两个管理员同时 confirm，都读到 PENDING，都执行 update，第二次会覆盖状态。条件更新把判断放到数据库，第二次影响行数为 0，直接返回 400。

**2. 重复调用 confirm，第二次返回什么？这算幂等吗？**
第二次返回 400「只有待确认的预约可以确认」。服务端最终状态一致、没有副作用，属于业务上的幂等；HTTP 层面幂等说的是重复请求对资源状态的影响，不要求返回码相同。

**3. 怎么保证状态不能跳步（比如 PENDING 直接 COMPLETED）？**
不提供「任意改状态」的接口，每个动作固定 `WHERE status=<from>`，例如 complete 要求当前是 CONFIRMED，代码里没有通用 setStatus。

**4. 为什么取消只允许 PENDING，已确认的不能取消？**
当前业务规则：确认后理疗师时间已被锁定。若需支持确认后取消，可以加「开始前 2 小时」的校验，同事务释放号源即可；这是我下一步可以扩展的点。

**5. COMPLETED 之后号源要释放吗？**
不释放，保持 BOOKED，作为已消费的历史记录；否则号源会被重复放出。

---

## 四、认证与鉴权

**★1. JWT 结构是什么？为什么不用 Session？**
`header.payload.signature` 三段 Base64Url，payload 存 userId/phone/role，HS256 用密钥签名。无状态、多端（小程序/H5）携带方便，服务端不用存 session；缺点是签发后无法主动失效。

**2. token 过期或用户要注销怎么办？**
当前 24 小时过期，过期后返回 401 前端清 token 跳登录。要支持主动注销：短有效期 access token + refresh token，或存 Redis 黑名单（jti），过期时间与 token 剩余时间一致。

**★3. `ThreadLocal` 干什么用？会不会内存泄漏？**
在 `preHandle` 解析 token 后存当前用户，Controller/Service 直接 `UserContext.userId()`，不用每层传参。线程池线程会复用，不清理会串用户、长期还会内存泄漏，所以 `afterCompletion` 里 `remove()`；另外 `preHandle` 返回 false 时不会走 `afterCompletion`，403 分支里我手动清了一次。

**4. Filter 和 Interceptor 有什么区别？**
Filter 是 Servlet 规范，在 DispatcherServlet 之前，能改请求/响应；Interceptor 是 Spring MVC 的，拿到 handler 方法信息，在 Controller 前后执行。顺序：Filter → Interceptor.preHandle → Controller → Interceptor.afterCompletion → Filter。项目里日志用 Filter，JWT 校验用 Interceptor。

**5. 密码为什么用 BCrypt 不用 MD5？**
BCrypt 自带随机盐（hash 里存了盐），并且是慢哈希，抗彩虹表和暴力破解；MD5 快、无盐、可被撞库。项目里用 `BCryptPasswordEncoder`。

**6. 角色校验能保证 `/admin/**` 安全吗？**
角色取自签名后的 token，改不了；路径用 `getServletPath()`（已去掉 context-path）判断前缀。更严谨的做法是用注解 + 拦截器/Spring Security 统一鉴权，我这是轻量实现，够用但可升级。

---

## 五、请求日志过滤器

**1. 为什么用 `OncePerRequestFilter`？**
保证一次请求只进一次过滤器（forward/include 不会重复执行）。

**2. `ContentCachingRequestWrapper` 原理？**
请求体是流，默认只能读一次；wrapper 把读到的字节缓存起来，允许重复读。响应 wrapper 同理，但**必须调用 `copyBodyToResponse()`**，否则客户端拿不到响应体——这是很容易漏的点。

**3. 日志会不会拖慢性能 / 记录敏感信息？**
请求和响应会缓存在内存里，只对 JSON 接口开启，长度做了截断（20000）。登录/注册请求体里的 `password` 字段已用正则脱敏成 `***`；生产环境更推荐 MDC 放 traceId，配合异步日志。

**4. 为什么日志里判断成功是解析响应体的 `code` 而不是 HTTP 状态码？**
业务异常统一返回 `Result{code,message}`，HTTP 状态码是 200（401/403 鉴权失败除外），所以要解析 body 的 code 才能知道业务是否成功。

---

## 六、MyBatis-Plus / MySQL / 事务

**1. `@TableLogic` 逻辑删除怎么工作的？**
查询自动追加 `deleted=0`，删除变成 `UPDATE ... SET deleted=1`。坏处：所有查询都带条件、数据量上涨、**和唯一索引冲突**（注销后同一手机号再注册会碰撞），后续可改为状态字段或归档表。

**2. Wrapper 会不会有 SQL 注入？**
条件是用 `#{}` 预编译参数占位，不是字符串拼接，值不会进 SQL 文本；只有列名/排序字段拼接才有风险。

**3. 索引怎么设计的？**
`sys_user.uk_phone` 唯一；`schedule.uk_therapist_slot(therapist_id, work_date, start_time)` 联合唯一 + `idx_date(work_date)`；`appointment.idx_user(user_id)`、`idx_schedule(schedule_id)`。按「等值条件在前」和「最左前缀」设计；用 `EXPLAIN` 看 `type/key/rows/Extra`。

**4. 事务隔离级别？MVCC？**
MySQL 默认 RR。普通 select 是快照读（MVCC：undo log 版本链 + ReadView）；update/delete/select for update 是当前读，加锁读最新版本——CAS 生效的前提。

**5. 连接池和行锁有什么关系？**
Hikari 最大 20 连接。事务里如果拿着连接等行锁，高并发下会占满连接池，所以事务要短：先做参数校验和无锁查询，最后才执行 CAS。

**6. 列表接口分页做了吗？**
目前 `/appointments/my`、`/items`、`/therapists` 是全量返回，数据量大要加分页（limit/offset 或游标），深分页可延迟关联；这是我明确待补的。

**7. 有单元测试吗？**
有，`AppointmentServiceImplTest` 用 JUnit 5 + Mockito（不依赖 MySQL，手动初始化 MyBatis-Plus 的 lambda 缓存），覆盖 5 个用例：成功预约（先 CAS 占号再落单）、409 冲突（CAS 影响 0 行且不写预约单）、400 过期（不占号）、403 越权、取消释放号源。跑 `mvn test` 5 个全绿。并发方面用 `scripts/concurrency-test.mjs` 实测过：同一 scheduleId 20 并发只成功 1 个、19 个返回 409。

---

## 七、场景设计题（小厂爱问）

**1. 下单后 15 分钟未确认自动释放号源，怎么做？**
方案 A：`@Scheduled` 每分钟扫 `status=PENDING 且 created_at < now-15min` 的订单，逐个 CAS 取消并释放；简单、有最多 1 分钟延迟。
方案 B：延迟队列（RabbitMQ TTL+死信 / RocketMQ 延迟消息），到期消费一条取消一条，精准但引入 MQ。
方案 C：Redis 过期监听，不可靠（过期事件可能丢）。小项目选 A。

**2. 如果号源列表查询 QPS 高了怎么办？**
Redis 缓存列表：读缓存未命中查库写缓存 + 随机 TTL；更新排班/占号后删缓存（Cache Aside）；穿透用空值缓存/布隆过滤器，击穿用互斥重建，雪崩用随机过期时间。

**3. 同一用户能不能同时约多个号？怎么防刷？**
目前不限。可加规则：同用户同一天未完成预约上限 2 条；入口加限流（Redis 计数/令牌桶）、滑动验证码；接口做幂等（同用户同号源唯一约束或防重 token）。

**4. 现在加需求「取消需提前 2 小时」，怎么改？**
`cancel` 里校验 `appointDate + startTime` 与 `LocalDateTime.now()` 差值 ≥ 2h，否则 400；同时列表接口返回 `canCancel` 字段给前端展示。改动集中在 Service 一层 + 测试。

**5. 项目部署了吗？怎么部署的？**
（按实际回答）jar 用 `java -jar` 或 systemd 启动，Nginx 反代 80/443 到 8080，数据库独立；配置用环境变量。如果只在本地跑通，就说「本地已跑通，下一步计划上学生机公网演示」——不要编造。

---

## 八、难点、踩坑、不足（几乎必问）

**★1. 开发中踩过什么坑？**
真实讲三个（都是已修复的）：
- 鉴权失败原来返回 HTTP 200 + body code 401，前端 `request.js` 靠 401 状态码清 token 跳登录，导致过期不跳转 → 改为返回真实 401/403。
- 日志过滤器把登录请求里的明文密码打了出来 → 加正则脱敏 `***`。
- 并发注册同一手机号：两个请求 selectCount 都为空，insert 撞 `uk_phone` 抛 DuplicateKeyException 进了全局兜底返回 500 → 捕获后返回 409。另外 403 分支 `preHandle` 返回 false 不会执行 afterCompletion，手动清了 ThreadLocal。

**2. 如果重做，你会优化什么？**
补单元测试与并发压测、列表分页、登录失败限流、日志 MDC traceId、接口文档（Knife4j/OpenAPI）、部署监控；业务上支持提前取消、超时自动释放。

**3. 你觉得这个项目有什么不足？**
规模小、无真实用户量、没有缓存与 MQ、没做自动化测试——但核心链路（并发预约）是完整可讲的。

---

## 九、可能顺带延伸的八股（按出现概率排序）

Java：HashMap 底层与扩容、ArrayList vs LinkedList、线程池 7 个参数与拒绝策略、synchronized vs ReentrantLock、volatile、JVM 内存区域与 GC。
Spring：IOC/AOP 原理、Bean 生命周期、事务传播行为（REQUIRED/REQUIRES_NEW）、Spring Boot 自动装配。
MySQL/Redis：索引失效场景、慢 SQL 排查步骤、B+ 树 vs B 树、undo/redo/binlog、Redis 数据类型、缓存穿透/击穿/雪崩、分布式锁。
网络：TCP 三次握手/四次挥手、HTTP 与 HTTPS、状态码。

---

## 十、面试前注意

1. 简历里唯一索引的作用已改成「防重复排班产生重复号源」，不要再说成防超卖。
2. 被问「测过并发吗」：已实测过（同一 scheduleId 20 并发：1 成功 / 19 个 409，总耗时 153ms，本机），面试前可自己再跑一遍 `node scripts/concurrency-test.mjs` 找回手感。
3. 不会的问题直接说不会，可以补一句你的思路；不要硬编。
