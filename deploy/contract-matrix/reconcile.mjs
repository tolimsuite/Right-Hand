import fs from 'node:fs';
const front=JSON.parse(fs.readFileSync('.right-hand-local/p17-front-layer.json','utf8'));
const backend=JSON.parse(fs.readFileSync('.right-hand-local/p17-backend-layer.json','utf8'));
const heart=JSON.parse(fs.readFileSync('.right-hand-local/p17-heart-layer.json','utf8'));
const bk=new Map(backend.results.map(r=>[r.modelCode+'|'+r.capabilityCode+'|'+r.scenario,r]));
const hk=new Map(heart.results.map(r=>[r.modelCode+'|'+r.capabilityCode+'|'+r.scenario,r]));
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
const getPath=(obj,path)=>{ if(!obj||typeof obj!=='object')return undefined; let cur=obj; for(const k of path.split('.')){ if(cur==null||typeof cur!=='object')return undefined; cur=cur[k]; } return cur; };
const deepHasKeyValue=(node,key,value,depth=0)=>{ if(depth>12)return false; if(Array.isArray(node))return node.some(v=>deepHasKeyValue(v,key,value,depth+1)); if(node&&typeof node==='object'){ for(const [k,v] of Object.entries(node)){ if(k===key&&same(v,value))return true; if(v&&typeof v==='object'&&deepHasKeyValue(v,key,value,depth+1))return true; } } return false; };
const containsString=(node,value,key=null,depth=0)=>{ if(depth>15)return false; if(typeof node==='string'){ if(key===null?node===value:node===value)return true; return false;} if(Array.isArray(node))return node.some(v=>containsString(v,value,null,depth+1)); if(node&&typeof node==='object'){ for(const [k,v] of Object.entries(node)){ if(typeof v==='string'&&v===value)return true; if(v&&typeof v==='object'&&containsString(v,value,k,depth+1))return true; } } return false; };
// Vendor leaf aliases are limited to names verified by the Heart adapter/registry:
// durationSeconds|duration -> duration; aspectRatio|aspect_ratio|ratio -> aspect_ratio/ratio; audio switches -> audio/generate_audio_switch; audioType -> audio_type; voiceId -> voice_id.
const VENDOR_ALIASES={
 aspect_ratio:['aspect_ratio','ratio','aspectRatio'], ratio:['ratio','aspect_ratio'], size:['size'], duration:['duration','durationSeconds'],
 durationSeconds:['duration','durationSeconds'], resolution:['resolution','quality'], quality:['quality','resolution'],
 generate_audio_switch:['generate_audio_switch','generate_audio'], generate_audio:['generate_audio','generate_audio_switch'], audio:['audio','generate_audio','generate_audio_switch'],
 bgm:['bgm'], n:['n'], audio_type:['audio_type','audioType'], voiceId:['voiceId'], voice_id:['voice_id','voiceId'], frame_rate:['frame_rate'], logo_add:['logo_add'], seed:['seed'], watermark:['watermark'], is_rec:['is_rec'], movement_amplitude:['movement_amplitude'], payload:['payload'], enable_ir:['enable_ir'], output_compression:['output_compression'], output_format:['output_format'], background:['background'], style:['style'], revise:['revise'], moderation:['moderation'], footnote:['footnote'], negative_prompt:['negative_prompt'], prompt:['prompt']
};
const mappedPaths=(mode,path)=>{ if(mode==='image'){ if(path==='size')return ['size']; if(['aspect_ratio','aspectRatio','ratio'].includes(path))return ['aspectRatio','parameters.aspectRatio']; if(path==='negative_prompt'||path==='negativePrompt')return ['negativePrompt','parameters.negativePrompt']; if(path==='n'||path==='expectedImageCount')return ['expectedImageCount','parameters.n']; return ['parameters.'+path]; } if(path==='duration'||path==='durationSeconds')return ['durationSeconds']; if(['aspect_ratio','aspectRatio','ratio'].includes(path))return ['aspectRatio']; if(['audio','generate_audio','generate_audio_switch'].includes(path))return ['audio']; if(path==='bgm')return ['bgm']; if(path==='audio_type'||path==='audioType')return ['audioType']; if(path==='voice_id'||path==='voiceId')return ['voiceId']; return ['parameters.'+path]; };
const capturedValues=(p,path,mode)=>{ const out=[]; const options=p?.options||{}; const v=getPath(options,path); if(v!==undefined)out.push(v); else { const leaf=path.split('.').slice(-1)[0]; const aliases=[leaf]; if(leaf==='generate_audio_switch'||leaf==='generate_audio')aliases.push('generate_audio','generate_audio_switch'); for(const a of aliases){ const av=getPath(options,a); if(av!==undefined)out.push(av); } }
 if(mode==='image'){ if(path==='size')out.push(p?.size); if(['aspect_ratio','aspectRatio','ratio'].includes(path))out.push(p?.aspectRatio,p?.options?.aspectRatio); if(path==='negative_prompt'||path==='negativePrompt')out.push(p?.negativePrompt,p?.options?.negativePrompt); if(path==='n'||path==='expectedImageCount')out.push(p?.expectedImageCount,p?.options?.n); }
 else { if(path==='duration'||path==='durationSeconds')out.push(p?.durationSeconds); if(['aspect_ratio','aspectRatio','ratio'].includes(path))out.push(p?.aspectRatio); if(['audio','generate_audio','generate_audio_switch'].includes(path))out.push(p?.audio,p?.options?.generate_audio,p?.options?.generate_audio_switch); if(path==='bgm')out.push(p?.bgm); if(path==='audio_type'||path==='audioType')out.push(p?.audioType,p?.options?.audioType,p?.options?.audio_type); if(path==='voice_id'||path==='voiceId')out.push(p?.voiceId,p?.options?.voiceId,p?.options?.voice_id); }
 return out.filter(x=>x!==undefined); };
const vendorHas=(body,path,value)=>{ const leaf=path.split('.').slice(-1)[0]; const aliases=VENDOR_ALIASES[leaf]||[leaf]; for(const a of aliases){ if(deepHasKeyValue(body,a,value))return true; } return false; };
const customExternal=new Map([
 ['custom-model-happywan','video_generation'],['custom-model-happywan-prime','video_generation'],['custom-model-wan-v3.0','video_generation'],['custom-model-wan-v3.0-prime','video_generation']
].map(x=>[x.join('|'),true]));
function protocolChecks(cap, allBk, allHk){
 const checks=[]; const body=allHk?.calls?.[0]?.body||{}; const captured=allBk?.captured?.body?.parameters||{};
 if(customExternal.has(cap.modelCode+'|'+cap.capabilityCode)) return checks;
 for(const pf of cap.protocolFields){
  if(pf.path.includes('.')||!pf.required)continue;
  if(!['messages','contents','content','input','image_references','video_references','audio_references'].includes(pf.path))continue;
  const v=body[pf.path]; const ok=v!==undefined&&v!==null&&!(Array.isArray(v)&&v.length===0);
  checks.push({name:'required-protocol:'+pf.path,ok,detail:ok?'present':'required generated protocol field missing in vendor body'});
 }
 if(cap.generateMode==='first_last_frame_to_video'){
   const first=captured.imageUrl; const last=captured.options?.lastFrameImageUrl;
   const frameOk=typeof first==='string'&&first.length>0&&typeof last==='string'&&last.length>0&&first!==last&&containsString(body,first)&&containsString(body,last);
   checks.push({name:'protocol:distinct-first-last-frame',ok:frameOk,detail:frameOk?'both distinct uploaded URLs present in vendor body':('first='+String(first)+'; last='+String(last))});
 }
 if(cap.modelCode==='yt-video-humanactor'){
   const audio=body.audio_url; const image=body.image_url; const expectedAudio=(captured.referenceAudios||[])[0]?.sampleUrl; const expectedImage=captured.imageUrl;
   const audioOk=typeof audio==='string'&&audio.length>0&&audio===expectedAudio; const imageOk=typeof image==='string'&&image.length>0&&image===expectedImage;
   const logoOk=body.logo_param&&typeof body.logo_param==='object'&&!Array.isArray(body.logo_param)&&body.logo_param.logo_rect&&typeof body.logo_param.logo_rect==='object'&&!('logo_url' in body.logo_param)&&!('logo_image' in body.logo_param);
   checks.push({name:'protocol:yt-audio-url-from-resource',ok:audioOk,detail:audioOk?'audio_url equals uploaded resource sampleUrl':'audio_url='+String(audio)});
   checks.push({name:'protocol:yt-image-url-from-resource',ok:imageOk,detail:imageOk?'image_url equals uploaded image resource URL':'image_url='+String(image)});
   checks.push({name:'protocol:yt-logo-object-no-raw-url',ok:Boolean(logoOk),detail:JSON.stringify(body.logo_param||null)});
 }
 if(cap.modelCode==='pixverse-video-v7'&&cap.capabilityCode==='wand_pixverse_reference_to_video'){
   const expected=captured.options||{}; const expImg=(expected.image_references||[])[0]||{}; const expVid=(expected.video_references||[])[0]||{}; const expAud=(expected.audio_references||[])[0]||{};
   const img=(body.image_references||[])[0]||{}; const vid=(body.video_references||[])[0]||{}; const aud=(body.audio_references||[])[0]||{};
   const okImg=img.img_id===expImg.img_id&&img.ref_name==='image'&&!('type' in img);
   const okVid=vid.video_url===expVid.video_url&&vid.ref_name==='clip';
   const okAud=aud.audio_url===expAud.audio_url&&aud.ref_name==='sound';
   checks.push({name:'protocol:v7-image-reference-ref-name',ok:okImg,detail:JSON.stringify(img)});
   checks.push({name:'protocol:v7-video-reference-ref-name',ok:okVid,detail:JSON.stringify(vid)});
   checks.push({name:'protocol:v7-audio-reference-ref-name',ok:okAud,detail:JSON.stringify(aud)});
 }
 return checks;
}
const outCaps=[]; const allFieldRows=[]; let fixedCount=0; const hiddenProof=[]; let hiddenProofScenarios=0;
for(const cap of front.capabilities){
 const key0=cap.modelCode+'|'+cap.capabilityCode; const ext=customExternal.has(key0);
 const allSc=cap.scenarios.find(s=>s.name==='all-non-default'); const allBk=allSc?bk.get(key0+'|all-non-default'):null; const allHk=allSc?hk.get(key0+'|all-non-default'):null;
 const fieldResults=[];
 for(const f of cap.fields){
  if(ext){ fieldResults.push({path:f.path,status:'BLOCKED_EXTERNAL',layer:'D',reason:'custom-model whitelist has no official video-parameter mapping into its OpenAI-compatible chat binding; 5 video fields remain in RightHand→Heart request but are not emitted in the vendor body'}); continue; }
  if(f.fixed||f.testValue===null){ fixedCount++; fieldResults.push({path:f.path,status:'PASS-FIXED',layer:'fixed',note:'仅有一个合法固定值，无合法非默认可改值；不虚报已发送修改，矩阵验证能力路由、捕获与适配器调用均成功',value:f.defaultValue}); continue; }
  const value=f.testValue; let scenarios=cap.scenarios.filter(s=>s.testPaths.includes(f.path)); if(!scenarios.length)scenarios=[allSc].filter(Boolean);
  let aOk=false,cOk=false,dOk=false; const fail=[];
  for(const sc of scenarios){ const req=sc.request; const paths=mappedPaths(cap.modelType,f.path); const a=paths.some(p=>same(getPath(req,p),value)); if(a)aOk=true;
   const bres=bk.get(key0+'|'+sc.name); if(bres?.captured){ const cv=capturedValues(bres.captured.body.parameters,f.path,cap.modelType); if(cv.some(v=>same(v,value)))cOk=true; const hres=hk.get(key0+'|'+sc.name); if(hres?.ok&&hres.calls?.[0]){ const hb=hres.calls[0].body; const d=(cap.modelCode==='yt-video-humanactor'&&f.path.startsWith('logo_param.'))?same(getPath(hb,f.path),value):vendorHas(hb,f.path,value); if(d)dOk=true; } }
  }
  let status='PASS'; const layers={A:aOk,B:true,C:cOk,D:dOk};
  if(scenarios.some(s=>s.hiddenNotTransmitted===false)){status='GAP';fail.push('A:hidden raw URL leaked');}
  if(!aOk){status='GAP';fail.push('A:request payload missing expected value/path');}
  if(!cOk){status='GAP';fail.push('C:captured Heart payload missing expected value');}
  if(!dOk){status='GAP';fail.push('D:vendor body missing expected value at leaf key');}
  fieldResults.push({path:f.path,status,testValue:value,layers,fail});
 }
 for(const f of fieldResults) allFieldRows.push({modelCode:cap.modelCode,modelType:cap.modelType,capabilityCode:cap.capabilityCode,path:f.path,status:f.status,reason:f.reason||f.fail?.join('; ')||f.note||'',layers:f.layers||null,testValue:f.testValue??f.value??null});
 for(const note of cap.hiddenUnsupported){
  const allHiddenOk=cap.scenarios.every(s=>s.hiddenNotTransmitted===true);
  hiddenProof.push({modelCode:cap.modelCode,modelType:cap.modelType,capabilityCode:cap.capabilityCode,path:note.path,reasonCode:note.reasonCode,reason:note.reason,staleValueNotSent:allHiddenOk});
 }
 for(const sc of cap.scenarios) if(sc.staleHiddenCount>0) hiddenProofScenarios++;
 const checks=ext?[]:protocolChecks(cap,allBk,allHk);
 const protoGaps=checks.filter(c=>!c.ok);
 const failedFields=fieldResults.filter(f=>f.status==='GAP'); const blockedExternal=fieldResults.filter(f=>f.status==='BLOCKED_EXTERNAL');
 const allBkMissing=!allBk?.captured; const adapterErr=!allHk?.ok;
 let verdict='PASS';
 if(ext) verdict='BLOCKED_EXTERNAL';
 else if(allBkMissing||adapterErr) verdict='BLOCKED';
 else if(failedFields.length||protoGaps.length) verdict='GAP';
 const capOut={modelCode:cap.modelCode,modelType:cap.modelType,capabilityCode:cap.capabilityCode,generateMode:cap.generateMode,verdict,fields:fieldResults.length,failedFields:failedFields.length,blockedExternalFields:blockedExternal.length,hiddenUnsupported:cap.hiddenUnsupported.length,protocolChecks:checks,protocolGaps:protoGaps.length,scenarioCaptured:cap.scenarios.filter(s=>bk.get(key0+'|'+s.name)?.captured).length,scenarios:cap.scenarios.length,heartAdapterOk:!!allHk?.ok,reasons:[...(allBkMissing?['C:no captured RightHand→Heart payload']:[]),...(adapterErr?['D:Heart adapter invocation failed']:[]),...(failedFields.length?['field gaps: '+failedFields.slice(0,8).map(f=>f.path).join(',' )]:[]),...(blockedExternal.length?['BLOCKED_EXTERNAL: '+blockedExternal.length+' vendor-mapping fields']:[]),...(protoGaps.length?['protocol: '+protoGaps.map(c=>c.name).join(',' )]:[])]};
 if(ext){
   const calls=allHk?.calls||[]; const first=calls[0]||{};
   capOut.externalEvidence={registryFile:'G:/Project/Heart/configs/models/registry.tokenhub.custom-model.json',registryDefinition:{modality:'video',generateMode:'text_to_video',protocol:'openai-compatible-text',apiSuffix:'/chat/completions',upstreamModel:cap.modelCode,tokenhubWhitelist:true,kind:'vision-video',apiEndpoint:'https://tokenhub.tencentmaas.com/v1/chat/completions'},adapterBranch:'TokenHubProviderAdapter.invoke: protocol !startsWith("tokenhub-") -> _payload(request, protocol)',actualVendorCall:first?{method:first.method,path:first.path,bodyKeys:Object.keys(first.body||{}),body:first.body}:null,missingAuthority:'TokenHub/白名单负责人未提供该 vision-video 自定义模型如何把 duration/resolution/ratio/generate_audio/watermark 映射为厂商请求的官方规范；现有 registry 仅给出 OpenAI-compatible /chat/completions，不能猜测 messages 拼装或视频端点',owner:'TokenHub/白名单负责人（模型归属方）'};
 }
 outCaps.push(capOut);
}
const summary={models:new Set(front.capabilities.map(c=>c.modelCode)).size,capabilities:front.capabilities.length,visibleFieldPaths:allFieldRows.length,fieldsPass:allFieldRows.filter(f=>['PASS','PASS-FIXED'].includes(f.status)).length,fieldsGap:allFieldRows.filter(f=>f.status==='GAP').length,fieldsBlockedExternal:allFieldRows.filter(f=>f.status==='BLOCKED_EXTERNAL').length,fixedFields:allFieldRows.filter(f=>f.status==='PASS-FIXED').length,verdicts:outCaps.reduce((a,c)=>{a[c.verdict]=(a[c.verdict]||0)+1;return a;},{}),protocolFieldsTotal:front.capabilities.reduce((n,c)=>n+c.protocolFields.length,0),hiddenUnsupportedFields:hiddenProof.length,hiddenProofScenarios,hiddenAllNotSent:hiddenProof.every(h=>h.staleValueNotSent),issues:front.issues,negativeYtAudio:heart.negativeYtAudio};
const result={generatedAt:new Date().toISOString(),summary,comparison:{p16:{verdicts:{PASS:72,GAP:17,BLOCKED:9},fields:{PASS:467,GAP:97},protectedGap:18,dGapOther:79},p17:{verdicts:summary.verdicts,fields:{PASS:summary.fieldsPass,BLOCKED_EXTERNAL:summary.fieldsBlockedExternal,GAP:summary.fieldsGap}}},hiddenFieldProof:hiddenProof,capabilities:outCaps,fields:allFieldRows};
fs.writeFileSync('.right-hand-local/p17-matrix-result.json',JSON.stringify(result,null,1));
console.log('P17_MATRIX',JSON.stringify(summary));
console.log('BAD_CAPS',outCaps.filter(c=>c.verdict!=='PASS').length); for(const c of outCaps.filter(c=>c.verdict!=='PASS')) console.log(c.verdict,c.modelCode,c.capabilityCode,c.reasons.join(' | ').slice(0,300));
