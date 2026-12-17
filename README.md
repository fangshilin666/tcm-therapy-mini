# 中医理疗馆预约系统（最小版 / tcm-therapy-mini）

原项目 `tcm-therapy-backend`（216 个 Java 文件、企业微信/AI/CRM/海报等模块）的最小可讲版本：
**5 张表 + 12 个接口 + 1 个并发亮点**，适合 1~2 天吃透后写进简历。

## 技术栈

Spring Boot 2.7.18 · Java 17 · MyBatis-Plus 3.5.5 · MySQL 8 · JWT · BCrypt

## 启动

### 方式一：本地启动

```bash
# 1. 建库建表（含演示数据：3 位理疗师、4 个项目、未来 2 天号源）
mysql -uroot -p < src/main/resources/sql/schema.sql

# 2. 启动（默认连接 localhost:3306/tcm_mini，root/123456，可用环境变量 DB_URL / DB_USERNAME / DB_PASSWORD / JWT_SECRET 覆盖）
mvn spring-boot:run
```

### 方式二：Docker Compose 一键启动（MySQL + 应用）

```bash
docker compose up -d --build
# 浏览器打开 http://localhost:8080
```

- MySQL 容器只在宿主机暴露 `3307`（避免和本机 3306 冲突），首次启动自动执行 `schema.sql` 建库建表
- 应用容器通过 `DB_URL` 连 `mysql:3306`，等 MySQL 健康检查通过后再启动
- 停止：`docker compose down`（加 `-v` 会连数据卷一起删）

首次启动会自动创建管理员：`13800000000 / admin123`（`/admin/**` 接口需要 ADMIN 角色）。

## 接口清单（统一前缀 /api，返回 {code, message, data}）

| 方法 | 路径 | 登录 | 说明 |
|---|---|---|---|
| POST | /auth/register | 否 | 手机号注册，直接返回 token |
| POST | /auth/login | 否 | 登录，返回 token |
| GET | /auth/me | 是 | 当前用户信息 |
| GET | /items | 是 | 上架的理疗项目 |
| GET | /therapists | 是 | 在职理疗师 |
| GET | /schedules?therapistId=&date= | 是 | 号源列表（date 为空则查今天起） |
| POST | /appointments | 是 | 预约（核心接口，body: scheduleId, itemId, remark） |
| GET | /appointments/my?status= | 是 | 我的预约 |
| POST | /appointments/{id}/cancel | 是 | 取消待确认预约并释放号源 |
| POST | /admin/schedules | ADMIN | 新增排班 |
| POST | /admin/appointments/{id}/confirm | ADMIN | 待确认 → 已确认 |
| POST | /admin/appointments/{id}/complete | ADMIN | 已确认 → 已完成 |

请求头：`Authorization: Bearer <token>`。

## 表设计（5 张）

- `sys_user` 用户（role: CUSTOMER / ADMIN）
- `therapist` 理疗师
- `therapy_item` 理疗项目
- `schedule` 号源：`(therapist_id, work_date, start_time)` 唯一索引，状态 AVAILABLE / BOOKED / CLOSED
- `appointment` 预约单：PENDING → CONFIRMED → COMPLETED，或 PENDING → CANCELLED

## 测试

### 单元测试（5 个核心场景，不依赖 MySQL）

```bash
mvn test
```

`src/test/java/com/tcm/mini/service/impl/AppointmentServiceImplTest.java` 用 JUnit 5 + Mockito 模拟 Mapper，覆盖：
成功预约（先 CAS 占号再落单）/ 并发冲突（CAS 影响 0 行返回 409 且不写预约单）/ 时段过期（400，不占号）/ 越权取消（403，不改数据）/ 取消待确认预约（置 CANCELLED 并释放号源）。

### 并发实测（同一号源 20 并发不超卖）

先启动应用，然后：

```bash
node scripts/concurrency-test.mjs      # 默认并发 20，可用 N=50 调整；Node 18+
```

脚本会自动：管理员登录 → 注册随机测试用户 → 新建一个未来号源 → 对同一 `scheduleId` 并发发起 20 个预约 → 统计结果。
本机实测（2026-12-17，JDK 17 + MySQL 8 + 应用本机启动）：

```
测试准备完成: scheduleId=19, itemId=1, 并发数=20, 测试用户=13983901469
------ 实测结果 ------
总请求: 20  耗时: 153ms
成功预约(200): 1  预约单ID=5
超卖冲突(409): 19  示例消息: 手慢了，该时段刚被约走
结论: PASS ✓ 同一号源并发预约只成功 1 个，未超卖
```

## 面试要讲的两个点

**1. 同一号源并发预约不超卖**

`UPDATE schedule SET status='BOOKED' WHERE id=? AND status='AVAILABLE'` 条件更新，影响行数为 0 就说明被别人抢走，直接返回 409。
依赖 InnoDB 行锁保证原子性，不需要额外加分布式锁；预约单插入和占号在同一事务里，插入失败会回滚。
可继续延伸：如果业务要求"取消后不能立刻再约同一号"或需要记录抢号流水，可再补数据库唯一索引或 Redis 分布式锁。
验证方式：同一 scheduleId 用 JMeter 开 20 线程同时 POST /appointments，只应成功 1 个，其余返回 409。

**2. 状态机用条件更新而不是先查后改**

取消/确认/完成都是 `WHERE id=? AND status=<期望状态>` 的条件更新，天然幂等，并发下不会出现重复取消或状态错乱；
取消预约时在同一事务内把号源从 BOOKED 改回 AVAILABLE，保证号源和预约单状态一致。

## 可选加分（按需再加，不要一次全做）

- Redis 缓存 `/items`、`/therapists`（先更库再删缓存）
- 预约成功发一个延迟取消（15 分钟未确认自动释放号源）——用 `@Scheduled` 或消息队列
- Knife4j 接口文档、Docker Compose 一键起 MySQL + 应用
