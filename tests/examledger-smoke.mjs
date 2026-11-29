import assert from 'node:assert/strict';
const origin = 'http://127.0.0.1:3000';
for (const path of ['/', '/login', '/register', '/forgot-password', '/reset-password', '/verify-email', '/dashboard', '/teachers', '/legacy', '/examinations', '/resources', '/assignments', '/analytics', '/notifications', '/settings', '/profile']) {
  const response = await fetch(origin + path);
  assert.equal(response.status, 200, path);
  assert.match(await response.text(), /ExamLedger/);
  console.log(`PASS page ${path}`);
}
for (const path of ['/api/teachers', '/api/catalog/subjects']) {
  const response = await fetch(origin + path);
  assert.equal(response.status, 200, path);
  assert.ok(Array.isArray(await response.json()));
  console.log(`PASS public API ${path}`);
}
assert.equal((await fetch(origin + '/api/auth/me')).status, 401);
assert.equal((await fetch(origin + '/api/auth/login', {method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({email:'nobody@example.test',password:'not-a-real-password'})})).status, 403);
console.log('PASS anonymous profile denied and missing CSRF denied');
const csrfResponse = await fetch(origin + '/api/auth/csrf');
assert.equal(csrfResponse.status, 200);
const csrf = await csrfResponse.json();
const cookie = csrfResponse.headers.getSetCookie().map(value => value.split(';')[0]).join('; ');
assert.ok(cookie.includes('EXAMLEDGER_SESSION='));
const rejectedLogin = await fetch(origin + '/api/auth/login', {method:'POST',headers:{'Content-Type':'application/json',Cookie:cookie,[csrf.headerName]:csrf.token},body:JSON.stringify({email:'nobody@example.test',password:'not-a-real-password'})});
assert.equal(rejectedLogin.status, 401);
console.log('PASS CSRF/session forwarding and invalid credentials denied');
