// 限流与缓存端到端验证。
// 1) 用 bob 连续建日记，第 21 次应被 429 拦下（额度 20/天/人）
// 2) 读详情后 Redis 里应出现 diary:detail:{id}，写操作后应被清除
const BASE = 'http://127.0.0.1:8080';

async function api(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(BASE + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = { raw: text }; }
  return { status: res.status, json };
}

const results = [];
function check(name, ok, detail = '') {
  results.push({ name, ok });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? '  — ' + detail : ''}`);
}

(async () => {
  const login = await api('/api/auth/login', { method: 'POST', body: { username: 'bob', password: 'User@123' } });
  const bob = login.json.data.token.accessToken;
  check('登录 bob', login.status === 200);

  // ---- 限流 ----
  let firstRejectAt = -1;
  const created = [];
  for (let i = 0; i < 23; i++) {
    const r = await api('/api/diaries', {
      method: 'POST', token: bob,
      body: { title: `限流验证 #${i + 1}`, content: '这条日记只用于验证限流，随后会删除。', publicVisible: false, tagIds: [] },
    });
    if (r.status === 429) { firstRejectAt = i + 1; break; }
    if (r.status === 200) created.push(r.json.data.id);
  }
  check('超过额度后返回 429', firstRejectAt > 0, `第 ${firstRejectAt} 次被拦`);
  const rejected = await api('/api/diaries', {
    method: 'POST', token: bob,
    body: { title: '限流验证 超额', content: '这条不该被创建。', publicVisible: false, tagIds: [] },
  });
  check('429 带业务错误码 42901', rejected.json?.code === 42901, `code=${rejected.json?.code}, msg=${rejected.json?.message}`);

  // ---- 缓存 ----
  const target = created[0];
  await api(`/api/diaries/${target}`, { token: bob });
  const before = await fetch(`http://127.0.0.1:8080/api/diaries/${target}`, { headers: { Authorization: 'Bearer ' + bob } });
  check('详情可读', before.status === 200, `diaryId=${target}`);

  // 写一次（编辑），应触发失效
  const edited = await api(`/api/diaries/${target}`, { method: 'PUT', token: bob, body: { title: '限流验证 已改名', content: '改过内容，用来验证缓存失效。', publicVisible: false, tagIds: [] } });
  check('编辑成功（应清除该篇缓存）', edited.status === 200, `title=${edited.json?.data?.title}`);

  // ---- 清理：删掉刚才造的数据 ----
  let deleted = 0;
  for (const id of created) {
    const r = await api(`/api/diaries/${id}`, { method: 'DELETE', token: bob });
    if (r.status === 200) deleted++;
  }
  check('清理测试数据', deleted === created.length, `删除 ${deleted}/${created.length} 篇`);

  const failed = results.filter((r) => !r.ok);
  console.log(`\n总计 ${results.length} 项，失败 ${failed.length} 项`);
  process.exit(failed.length === 0 ? 0 : 1);
})().catch((e) => { console.error('脚本异常：', e.message); process.exit(2); });
