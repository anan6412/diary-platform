// WebSocket 实时推送端到端验证：作者连上 WS，审核员审核通过，作者应立刻收到推送。
// 依赖：后端 8080 + MySQL + Redis 已启动；Node 22（自带全局 WebSocket 与 fetch）。
const BASE = 'http://127.0.0.1:8080';

async function api(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = { raw: text }; }
  return { status: res.status, json };
}

async function login(username, password) {
  const r = await api('/api/auth/login', { method: 'POST', body: { username, password } });
  if (r.status !== 200) throw new Error(`登录失败 ${username}: ${r.status} ${JSON.stringify(r.json)}`);
  return r.json.data.token.accessToken;
}

const results = [];
function check(name, ok, detail = '') {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? '  — ' + detail : ''}`);
}

(async () => {
  const alice = await login('alice', 'User@123');
  const reviewer = await login('reviewer', 'Review@123');
  check('登录 alice / reviewer', true);

  // 1. 先准备一篇待审日记
  const created = await api('/api/diaries', {
    method: 'POST', token: alice,
    body: { title: 'WS 推送链路验证', content: '这条日记只为验证实时推送，稍后会被清理。', publicVisible: true, tagIds: [] },
  });
  const diaryId = created.json?.data?.id;
  check('新建日记（草稿）', created.status === 200 && !!diaryId, `diaryId=${diaryId}`);

  const submitted = await api(`/api/diaries/${diaryId}/submit`, { method: 'POST', token: alice });
  check('提交审核 → PENDING', submitted.status === 200, `status=${submitted.json?.data?.status}`);

  // 2. 作者连上 WebSocket
  const ws = new WebSocket(`ws://127.0.0.1:8080/ws/notify?token=${alice}`);
  const received = [];
  const opened = new Promise((resolve, reject) => {
    ws.onopen = () => resolve();
    ws.onerror = (e) => reject(new Error('WS 连接失败：' + (e.message || 'unknown')));
  });
  ws.onmessage = (ev) => received.push(ev.data);
  await opened;
  check('WebSocket 握手通过（查询串带令牌）', true);

  // 心跳
  ws.send('ping');
  await new Promise((r) => setTimeout(r, 300));
  check('心跳 ping → pong', received.some((m) => m === 'pong'));

  // 3. 审核员通过 → 作者端应立刻收到
  const approved = await api(`/api/admin/diaries/${diaryId}/approve`, {
    method: 'POST', token: reviewer, body: { remark: '内容健康，通过' },
  });
  check('审核通过 → PUBLISHED', approved.status === 200, `status=${approved.json?.data?.status}`);

  for (let i = 0; i < 40 && received.filter((m) => m !== 'pong').length === 0; i++) {
    await new Promise((r) => setTimeout(r, 100));
  }
  const pushed = received.filter((m) => m !== 'pong');
  check('作者端收到实时推送', pushed.length > 0, `${pushed.length} 条`);
  if (pushed.length > 0) {
    const msg = JSON.parse(pushed[0]);
    check('推送带 event 信封与通知内容',
      msg.event === 'notification' && msg.data?.title?.includes('通过'),
      `event=${msg.event}, title=${msg.data?.title}`);
  }

  // 4. 无效令牌必须连不上
  const badOpened = await new Promise((resolve) => {
    const bad = new WebSocket('ws://127.0.0.1:8080/ws/notify?token=garbage');
    bad.onopen = () => { bad.close(); resolve(true); };
    bad.onerror = () => resolve(false);
  });
  check('伪造令牌连接被拒绝', badOpened === false);

  ws.close();

  // 5. 缓存：读一次详情后 Redis 里应出现键
  const detail = await api(`/api/diaries/${diaryId}`, { token: alice });
  check('读取日记详情', detail.status === 200, `title=${detail.json?.data?.title}`);

  const failed = results.filter((r) => !r.ok);
  console.log(`\n总计 ${results.length} 项，失败 ${failed.length} 项`);
  process.exit(failed.length === 0 ? 0 : 1);
})().catch((e) => {
  console.error('脚本异常：', e.message);
  process.exit(2);
});
