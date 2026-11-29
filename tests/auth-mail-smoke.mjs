import assert from 'node:assert/strict';
import {randomUUID,randomBytes} from 'node:crypto';
import {spawnSync} from 'node:child_process';
const origin='http://127.0.0.1:3000';
const email=`smoke-${randomUUID()}@example.test`;
const password=randomBytes(24).toString('hex');
const cookies=new Map();
let userId;
function cookieHeader(){return [...cookies].map(([name,value])=>`${name}=${value}`).join('; ');}
async function request(path,body){
 const headers={Cookie:cookieHeader()};
 if(body!==undefined){const csrf=await request('/api/auth/csrf');assert.equal(csrf.status,200);const token=await csrf.json();headers.Cookie=cookieHeader();headers[token.headerName]=token.token;headers['Content-Type']='application/json';}
 const response=await fetch(origin+path,{method:body===undefined?'GET':'POST',headers,body:body===undefined?undefined:JSON.stringify(body)});
 for(const value of response.headers.getSetCookie()){const pair=value.split(';')[0];const separator=pair.indexOf('=');cookies.set(pair.slice(0,separator),pair.slice(separator+1));}
 return response;
}
try{
 assert.equal((await request('/api/auth/register',{email,fullName:'Synthetic mail smoke fixture',password,role:'STUDENT'})).status,200);
 assert.equal((await request('/api/auth/login',{email,password})).status,401);
 let token;
 for(let attempt=0;attempt<15&&!token;attempt++){
  const inbox=await (await fetch('http://127.0.0.1:8025/api/v1/messages')).json();
  const message=inbox.messages?.find(item=>item.To?.some(recipient=>recipient.Address===email));
  if(message){const content=await (await fetch(`http://127.0.0.1:8025/api/v1/message/${message.ID}`)).json();token=content.Text?.match(/verify-email\?token=([A-Za-z0-9_-]+)/)?.[1];}
  if(!token)await new Promise(resolve=>setTimeout(resolve,1000));
 }
 assert.ok(token,'The local mail worker must deliver a verification link');
 assert.equal((await request('/api/auth/verify-email',{token})).status,200);
 const oldCookie=cookieHeader();
 const login=await request('/api/auth/login',{email,password});assert.equal(login.status,200);
 const profile=await login.json();userId=profile.id;assert.match(userId,/^[0-9a-f-]{36}$/);assert.deepEqual(profile.roles,['STUDENT']);
 assert.equal((await request('/api/auth/me')).status,200);
 assert.equal((await fetch(origin+'/api/auth/me',{headers:{Cookie:oldCookie}})).status,401);
 assert.equal((await request('/api/auth/logout',{})).status,204);
 assert.equal((await request('/api/auth/me')).status,401);
 console.log('PASS real HTTP registration, local SMTP verification, session rotation, profile access and logout');
}finally{
 // Only remove this randomly named synthetic fixture, never existing accounts.
 const sql=`BEGIN;
 DELETE FROM background_jobs WHERE deduplication_key IN (SELECT 'account-token:'||t.id FROM account_tokens t JOIN users u ON u.id=t.user_id WHERE u.email='${email}');
 DELETE FROM account_tokens WHERE user_id IN (SELECT id FROM users WHERE email='${email}');
 DELETE FROM spring_session WHERE principal_name IN (SELECT id::text FROM users WHERE email='${email}');
 DELETE FROM student_profiles WHERE user_id IN (SELECT id FROM users WHERE email='${email}');
 DELETE FROM user_roles WHERE user_id IN (SELECT id FROM users WHERE email='${email}');
 DELETE FROM users WHERE email='${email}'; COMMIT;`;
 const cleanup=spawnSync('docker',['compose','exec','-T','database','psql','-U','examledger','-d','examledger','-v','ON_ERROR_STOP=1'],{input:sql,encoding:'utf8'});
 assert.equal(cleanup.status,0,'Synthetic fixture cleanup must succeed');
}
