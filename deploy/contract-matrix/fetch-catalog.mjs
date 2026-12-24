import fs from 'node:fs';
const token=JSON.parse(fs.readFileSync(process.env.P17_TOKEN_FILE||'.right-hand-local/p14-token.json','utf8')).token;
const base=(process.env.P17_API_BASE||'http://127.0.0.1:18081')+'/apis/right-hand.tolim.cn/v1';
const r=await fetch(base+'/user/model/list',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({pageNum:1,pageSize:500})});
const j=await r.json(); if(j.code!==200) throw new Error(JSON.stringify(j).slice(0,500));
fs.writeFileSync('.right-hand-local/p17-usermodels.json',JSON.stringify(j,null,1));
console.log('P17_CATALOG',JSON.stringify({models:Array.isArray(j.data)?j.data.length:null}));
