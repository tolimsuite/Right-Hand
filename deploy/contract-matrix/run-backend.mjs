import fs from 'node:fs';
const token=JSON.parse(fs.readFileSync('.right-hand-local/p14-token.json','utf8')).token;
const front=JSON.parse(fs.readFileSync('.right-hand-local/p17-front-layer.json','utf8'));
const base='http://127.0.0.1:18081/apis/right-hand.tolim.cn/v1';
const capFile='.right-hand-local/functional-mock/captures/requests.ndjson';
const call=async(path,body)=>{const r=await fetch(base+path,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(body)}); const t=await r.text(); let j; try{j=JSON.parse(t)}catch{j={raw:t.slice(0,500)}} return {http:r.status,json:j};};
const results=[]; let n=0;
for(const capRec of front.capabilities){
 for(const sc of capRec.scenarios){
  n++; const kind=capRec.modelType; const req=sc.request; const marker=sc.captureMarker||req.prompt;
  const qbody={...req,clientRequestId:'p17q-'+n+'-'+Date.now()+'-'+Math.random().toString(16).slice(2,6)};
  const quote=await call('/user/generation/'+kind+'/quote',qbody);
  const sbody={...req,clientRequestId:'p17s-'+n+'-'+Date.now()+'-'+Math.random().toString(16).slice(2,6)};
  const before=fs.existsSync(capFile)?fs.statSync(capFile).size:0;
  const sub=await call('/user/generation/'+kind,sbody);
  let capture=null;
  if(sub.http===200&&sub.json.code===200){ for(let i=0;i<60&&!capture;i++){ await new Promise(r=>setTimeout(r,150)); const buf=fs.readFileSync(capFile); const text=buf.length>before?buf.subarray(before).toString('utf8'):''; for(const line of text.split(/\n/).filter(Boolean)){ try{const e=JSON.parse(line); if(e.path==='/api/v1/generation/tasks'&&e.body&&String(e.body.raw_prompt||'').startsWith(marker)){capture=e;} }catch{} if(capture)break; } } }
  const taskId=sub.json?.data?.task?.taskId||sub.json?.data?.task?.id||sub.json?.data?.taskId||null;
  const rec={modelCode:capRec.modelCode,modelType:capRec.modelType,capabilityCode:capRec.capabilityCode,generateMode:capRec.generateMode,scenario:sc.name,testPaths:sc.testPaths||[],rawModelParameters:sc.raw||{},request:req,quote:{http:quote.http,code:quote.json.code,msg:quote.json.msg||'',data:quote.json.data||null},submit:{http:sub.http,code:sub.json.code,msg:sub.json.msg||'',taskId},captured:capture?{path:capture.path,body:capture.body,status:capture.status}:null};
  results.push(rec);
  if(!(quote.json.code===200&&sub.json.code===200&&capture)) console.log('P17_ISSUE',capRec.modelCode,capRec.capabilityCode,sc.name,'quote',quote.http,quote.json.code,String(quote.json.msg||'').slice(0,100),'submit',sub.http,sub.json.code,String(sub.json.msg||'').slice(0,100),'capture',!!capture);
 }
}
fs.writeFileSync('.right-hand-local/p17-backend-layer.json',JSON.stringify({generatedAt:new Date().toISOString(),scenarios:results.length,captured:results.filter(r=>r.captured).length,results},null,1));
console.log('P17_BACKEND',JSON.stringify({scenarios:results.length,captured:results.filter(r=>r.captured).length,quoteOk:results.filter(r=>r.quote.code===200).length,submitOk:results.filter(r=>r.submit.code===200).length,issues:results.filter(r=>!(r.quote.code===200&&r.submit.code===200&&r.captured)).map(r=>r.modelCode+':'+r.capabilityCode+':'+r.scenario)}));
