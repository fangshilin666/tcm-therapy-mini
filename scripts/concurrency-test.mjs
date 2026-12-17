// 并发预约实测脚本（只用 Node 内置模块，Node 18+ 直接运行）
// 用法：
//   1. 先启动应用（mvn spring-boot:run 或 docker compose up -d）
//   2. node scripts/concurrency-test.mjs
// 脚本会：管理员登录 → 注册一个随机测试用户 → 新建一个未来号源 →
//        对同一 scheduleId 并发发起 N 个预约请求 → 统计成功 / 409 冲突数量。
// 预期：只有 1 个成功，其余全部返回业务码 409（「手慢了，该时段刚被约走」）。

const BASE = process.env.BASE_URL || 'http://localhost:8080/api';
const N = Number(process.env.N || 20);

async function post(path, body, token) {
  const res = await fetch(BASE + path, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    body: JSON.stringify(body),
  });
  const text = await res.text();
  let json;
  try {
    json = JSON.parse(text);
  } catch {
    json = { code: res.status, message: text };
  }
  return { httpStatus: res.status, ...json };
}

function randomPhone() {
  return '139' + String(Math.floor(Math.random() * 1e8)).padStart(8, '0');
}

function pad(n) {
  return String(n).padStart(2, '0');
}

function formatDate(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

async function main() {
  // 1. 管理员登录
  const adminLogin = await post('/auth/login', { phone: '13800000000', password: 'admin123' });
  if (adminLogin.code !== 200) {
    throw new Error(`管理员登录失败：${JSON.stringify(adminLogin)}`);
  }
  const adminToken = adminLogin.data.token;

  // 2. 注册随机测试用户
  const phone = randomPhone();
  const register = await post('/auth/register', { phone, password: 'test123456' });
  if (register.code !== 200) {
    throw new Error(`测试用户注册失败：${JSON.stringify(register)}`);
  }
  const userToken = register.data.token;

  // 3. 取一个上架项目和一位在职理疗师
  const items = await fetch(BASE + '/items', { headers: { Authorization: 'Bearer ' + userToken } })
    .then((r) => r.json());
  const therapists = await fetch(BASE + '/therapists', { headers: { Authorization: 'Bearer ' + userToken } })
    .then((r) => r.json());
  if (items.code !== 200 || !items.data.length) throw new Error('没有可用的理疗项目，先执行 schema.sql 初始化数据');
  if (therapists.code !== 200 || !therapists.data.length) throw new Error('没有可用的理疗师，先执行 schema.sql 初始化数据');
  const itemId = items.data[0].id;
  const therapistId = therapists.data[0].id;

  // 4. 管理员新建一个未来号源（随机日期+时间，避免和已有排班撞唯一索引）
  let scheduleId = null;
  for (let attempt = 1; attempt <= 8 && scheduleId === null; attempt++) {
    const day = new Date();
    day.setDate(day.getDate() + 1 + Math.floor(Math.random() * 7));
    const startMinutes = 8 * 60 + Math.floor(Math.random() * 12 * 60);
    const endMinutes = startMinutes + 30;
    const hh = (m) => pad(Math.floor(m / 60) % 24) + ':' + pad(m % 60) + ':00';
    const created = await post('/admin/schedules', {
      therapistId,
      workDate: formatDate(day),
      startTime: hh(startMinutes),
      endTime: hh(endMinutes),
    }, adminToken);
    if (created.code === 200 && created.data && created.data.id) {
      scheduleId = created.data.id;
    } else if (created.code !== 409) {
      throw new Error(`排班创建失败：${JSON.stringify(created)}`);
    }
  }
  if (scheduleId === null) throw new Error('连续 8 次随机排班都和已有排班冲突，稍后重试');
  console.log(`测试准备完成: scheduleId=${scheduleId}, itemId=${itemId}, 并发数=${N}, 测试用户=${phone}`);

  // 5. 同一 scheduleId 并发发起 N 个预约请求
  const start = Date.now();
  const results = await Promise.all(
    Array.from({ length: N }, (_, i) => post('/appointments', { scheduleId, itemId, remark: `concurrency-test-${i}` }, userToken))
  );
  const elapsed = Date.now() - start;

  const ok = results.filter((r) => r.code === 200);
  const conflict = results.filter((r) => r.code === 409);
  const other = results.filter((r) => r.code !== 200 && r.code !== 409);

  console.log('------ 实测结果 ------');
  console.log(`总请求: ${N}  耗时: ${elapsed}ms`);
  console.log(`成功预约(200): ${ok.length}${ok.length ? '  预约单ID=' + ok[0].data.id : ''}`);
  console.log(`超卖冲突(409): ${conflict.length}  示例消息: ${conflict[0] ? conflict[0].message : '无'}`);
  if (other.length) {
    console.log(`其他响应(${other.length}):`);
    other.slice(0, 5).forEach((r) => console.log('  ', JSON.stringify(r)));
  }
  const pass = ok.length === 1 && conflict.length === N - 1;
  console.log(`结论: ${pass ? 'PASS ✓ 同一号源并发预约只成功 1 个，未超卖' : 'FAIL ✗ 请检查上面输出'}`);
  process.exit(pass ? 0 : 1);
}

main().catch((e) => {
  console.error('执行失败:', e.message);
  process.exit(2);
});
