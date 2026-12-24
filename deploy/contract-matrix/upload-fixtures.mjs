import fs from 'node:fs';
const token=JSON.parse(fs.readFileSync(process.env.P17_TOKEN_FILE||'.right-hand-local/p14-token.json','utf8')).token;
const base=(process.env.P17_API_BASE||'http://127.0.0.1:18081')+'/apis/right-hand.tolim.cn/v1';
const workspaceId=String(process.env.P17_WORKSPACE_ID||'2');
const projectId=String(process.env.P17_PROJECT_ID||workspaceId);
const files=[['first-frame.png','IMAGE'],['last-frame.png','IMAGE'],['reference-image.png','IMAGE'],['reference-audio.wav','AUDIO'],['reference-video.mp4','VIDEO']];
const out={workspaceId,projectId,uploadedAt:new Date().toISOString(),resources:{}};
for(const [name,type] of files){
 const bytes=fs.readFileSync('.right-hand-local/p17-fixtures/'+name);
 const form=new FormData(); form.append('workspaceId',workspaceId); form.append('mediaTypes',type); form.append('files',new Blob([bytes],{type:type==='IMAGE'?'image/png':type==='AUDIO'?'audio/wav':'video/mp4'}),name); form.append('uploadRequestId','p17-'+Date.now()+'-'+Math.random().toString(16).slice(2,8));
 const r=await fetch(base+'/user/canvas/resource/upload',{method:'POST',headers:{Authorization:'Bearer '+token},body:form});
 const text=await r.text(); let j; try{j=JSON.parse(text)}catch{j={raw:text.slice(0,500)}}
 console.log(name,r.status,j.code,j.msg||'',JSON.stringify(j.data??null).slice(0,500));
 if(j.code!==200) { console.log(text.slice(0,1000)); process.exitCode=1; continue; }
 const res=Array.isArray(j.data)?j.data[0]:j.data;
 out.resources[name]={resourceId:String(res.resourceId??res.id),type,mediaType:res.mediaType,mimeType:res.mimeType,storageUrl:res.storageUrl??res.url??res.resourceUrl,metadata:res.metadata??res.metadataJson};
}
fs.writeFileSync('.right-hand-local/p17-uploaded-resources.json',JSON.stringify(out,null,2));
console.log('saved',Object.keys(out.resources));
