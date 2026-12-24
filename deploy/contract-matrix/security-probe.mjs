import fs from 'node:fs';
const token=JSON.parse(fs.readFileSync('.right-hand-local/p14-token.json','utf8')).token;
const front=JSON.parse(fs.readFileSync('.right-hand-local/p17-front-layer.json','utf8'));
const base='http://127.0.0.1:18081/apis/right-hand.tolim.cn/v1';
const post=async(path,body)=>{const r=await fetch(base+path,{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(body)}); const t=await r.text(); let j; try{j=JSON.parse(t)}catch{j={raw:t.slice(0,500)}} return {http:r.status,code:j.code,msg:j.msg||'',data:j.data};};
const out={generatedAt:new Date().toISOString(),cases:[]};
for(const [model,cap,path] of [['vidu-video-q2','wand_vidu_text_to_video','wm_url'],['yt-video-humanactor','wand_yt_video_humanactor_generation','logo_url']]){
 const c=front.capabilities.find(x=>x.modelCode===model&&x.capabilityCode===cap); const req=JSON.parse(JSON.stringify(c.scenarios[0].request));
 if(path==='wm_url') req.parameters={...(req.parameters||{}),wm_url:'https://attacker.invalid/watermark.png'};
 else req.parameters={...(req.parameters||{}),logo_param:{...(req.parameters?.logo_param||{}),logo_url:'https://attacker.invalid/logo.png'}};
 if(path==='logo_url'&&!req.parameters.logo_param.logo_rect) req.parameters.logo_param.logo_rect={x:1,y:1,width:10,height:10};
 req.clientRequestId='p17-security-'+model+'-'+Date.now();
 const res=await post('/user/generation/'+(model==='vidu-video-q2'?'video':'video')+'/quote',req);
 out.cases.push({modelCode:model,capabilityCode:cap,attemptedPath:path,result:res,blocked:res.code!==200});
 console.log(model,path,res.http,res.code,res.msg);
}
fs.writeFileSync('.right-hand-local/p17-security-probe.json',JSON.stringify(out,null,1));
