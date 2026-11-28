import assert from 'node:assert/strict';
(async () => {
 const cases = [['/',200],['/student/login',200],['/student/register',200],['/student/forgot-password',200],['/student/reset-password',200],['/teacher/login',200],['/student/dashboard',307],['/teacher/dashboard',307],['/teacher/create-mock',307],['/teacher/results',307],['/teacher/review/test',307],['/exam/test',307],['/exam/test/take',307],['/exam/test/result',307],['/missing-page-test',404]];
 for (const [path,status] of cases) {
  const r = await fetch(`http://127.0.0.1:3000${path}`, {redirect:'manual'});
  assert.equal(r.status,status,path);
  if(status===307) assert.equal(new URL(r.headers.get('location'), 'http://127.0.0.1:3000').pathname, path.startsWith('/teacher')?'/teacher/login':'/student/login');
  await r.text();
  console.log(`PASS ${status} ${path}`);
 }
})().catch(e=>{console.error(e);process.exitCode=1});
