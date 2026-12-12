/* exported downloadCloudAsset */
'use strict';
const cloud={token:null,user:null,ready:false,busy:false,revision:0,error:'',refresh:null};
const cloudBase='/api/v1/homepage';
function cloudStatus(text){$('cloud-status').textContent=text}
function errorMessage(error){return error?.message||'无法连接服务器，请稍后重试'}
async function responseError(response){
 let body;try{body=await response.json()}catch{ /* The server may return a response without a JSON body. */ }
 const error=new Error(body?.message||(response.status===413?'附件或正文超过大小限制':response.status===401||response.status===403?'登录已过期，请重新登录':'服务器暂时不可用'));
 error.status=response.status;return error;
}
async function restoreCloudSession(){
 if(cloud.refresh)return cloud.refresh;
 cloud.refresh=(async()=>{
  const response=await fetch('/api/v1/auth/refresh',{method:'POST',credentials:'same-origin'});
  if(!response.ok)throw await responseError(response);
  const session=await response.json();
  if(cloud.user&&cloud.user.id!==session.user.id)throw new Error('登录账号发生变化，请导出当前编辑后重新打开页面');
  cloud.token=session.accessToken;cloud.user=session.user;
  $('cloud-account').textContent=session.user.displayName||session.user.username;
 })().finally(()=>cloud.refresh=null);
 return cloud.refresh;
}
async function cloudRequest(path,options={},retry=true){
 if(!cloud.token)throw new Error('请先登录 Yang 账号');
 const response=await fetch(path,{...options,credentials:'same-origin',cache:'no-store',headers:{...options.headers,Authorization:'Bearer '+cloud.token}});
 if((response.status===401||response.status===403)&&retry){await restoreCloudSession();return cloudRequest(path,options,false)}
 if(!response.ok)throw await responseError(response);
 return response;
}
async function saveCloudState(internal=false){
 if(!cloud.ready){cloud.error='尚未连接服务器，请登录或刷新后重试';return false}
 if(cloud.busy&&!internal){cloud.error='正在保存，请稍后重试';return false}
 cloud.busy=true;cloud.error='';cloudStatus('正在同步…');
 try{
  const response=await cloudRequest(cloudBase,{method:'PUT',headers:{'Content-Type':'application/json'},body:JSON.stringify({revision:cloud.revision,mutationId:crypto.randomUUID(),data})});
  const saved=await response.json();cloud.revision=saved.revision;cloudStatus('已同步到服务器');return true;
 }catch(error){cloud.error=errorMessage(error);cloudStatus(error.status===409?'存在版本冲突':'同步失败，修改未丢失');return false}
 finally{cloud.busy=false}
}
async function uploadCloudAsset(id,blob){
 if(!cloud.ready)throw new Error('请先连接服务器');
 if(blob.size>10*1024*1024)throw new Error('单个附件不能超过 10 MB');
 const form=new FormData();form.append('file',blob,'attachment');
 await cloudRequest(cloudBase+'/assets/'+encodeURIComponent(id),{method:'PUT',body:form});
}
async function downloadCloudAsset(id){return (await cloudRequest(cloudBase+'/assets/'+encodeURIComponent(id))).blob()}
function showCloudData(){
 activeFilter='全部';activeTag='';query='';$('post-search').value='';renderPosts();renderProjects();syncCategory();
}
async function loadCloudData(){
 const response=await cloudRequest(cloudBase);const saved=await response.json();
 if(!validData(saved.data)||!Array.isArray(saved.data.categories)||!Array.isArray(saved.data.projects))throw new Error('服务器返回的数据格式无效');
 data=saved.data;cloud.revision=saved.revision;cloud.ready=true;cloud.error='';showCloudData();cloudStatus('已同步到服务器');
}
function loginCloud(){location.assign('/login?redirect='+encodeURIComponent('/homepage/'))}
$('cloud-account').onclick=()=>cloud.user?location.assign('/settings'):loginCloud();
$('cloud-reload').onclick=async()=>{
 if(cloud.busy||editorSaving)return;
 const hasDraft=editorBuffers.size||($('post-editor').open&&editorSnapshot()!==editorBaseline);
 if(hasDraft&&!confirm('请先导出需要保留的编辑。重新载入会放弃尚未保存的输入，继续吗？'))return;
 try{
  cloud.busy=true;cloudStatus('正在读取服务器…');await restoreCloudSession();
  await loadCloudData();
  for(const dialog of document.querySelectorAll('dialog[open]'))dialog.close();
  editorBuffers.clear();pendingAssets.clear();
 }catch(error){cloudStatus(errorMessage(error));notify(errorMessage(error))}
 finally{cloud.busy=false}
};
// Block a second mutation while the first request is in flight.
for(const event of ['click','submit'])document.addEventListener(event,e=>{
 if(cloud.busy&&e.target.closest('button,form,a')){e.preventDefault();e.stopImmediatePropagation();return}
 if(!cloud.ready&&e.target.closest('#new-post,#add-project,#cloud-import,#context-edit-project,#context-delete-project')){
  e.preventDefault();e.stopImmediatePropagation();loginCloud();
 }
},true);
document.addEventListener('contextmenu',e=>{if(!cloud.ready&&e.target.closest('.project-card')){e.preventDefault();e.stopImmediatePropagation()}},true);
window.addEventListener('beforeunload',e=>{
 if(cloud.busy||editorSaving||editorBuffers.size||($('post-editor').open&&editorSnapshot()!==editorBaseline)){e.preventDefault();e.returnValue=''}
});
$('export-working-copy').onclick=async()=>{
 const id=editPostId||'post-'+crypto.randomUUID();
 const post={id,title:$('edit-title').value||'未命名文章',body:$('edit-body').value,summary:$('edit-summary').value,category:$('edit-category').value,tags:$('edit-tags').value.split(/[,，]/).filter(Boolean),date:today(),draft:true,attachments:editorAssets.map(a=>({...a}))};
 await exportSnapshot({...data,posts:[post,...data.posts.filter(p=>p.id!==id)]});
};
function decodeBackupBlob(value){
 const match=String(value).match(/^data:([^;,]*);base64,([A-Za-z0-9+/=\r\n]*)$/);
 if(!match)throw new Error('附件备份格式无效');
 const binary=atob(match[2]);return new Blob([Uint8Array.from(binary,c=>c.charCodeAt(0))],{type:match[1]||'application/octet-stream'});
}
async function mergeLegacy(legacy,fromBrowser){
 if(!validData(legacy))throw new Error('请选择主页导出的 JSON 备份');
 const next=structuredClone(data),assetMap=new Map();let added=0;
 for(const original of legacy.posts.filter(p=>!p.sample)){
  const existing=next.posts.find(p=>p.id===original.id);
  if(existing&&existing.title===original.title&&existing.body===original.body&&existing.summary===original.summary&&JSON.stringify(existing.tags)===JSON.stringify(original.tags)&&existing.category===original.category&&existing.draft===original.draft&&!(original.attachments||[]).length)continue;
  const post=structuredClone(original);if(existing)post.id='post-'+crypto.randomUUID();
  post.sample=false;post.draft=!!post.draft;post.attachments=[];
  for(const asset of original.attachments||[]){
   let migrated=assetMap.get(asset.id);
   if(!migrated){
    const blob=fromBrowser?await readLegacyAsset(asset.id):decodeBackupBlob(legacy.attachments?.[asset.id]);
    if(!blob)throw new Error('缺少附件：'+asset.path+'。请在原设备重新导出包含附件的备份');
    const id=crypto.randomUUID();await uploadCloudAsset(id,blob);migrated={...asset,id,size:blob.size};assetMap.set(asset.id,migrated);
   }
   post.attachments.push({...migrated,path:asset.path,name:asset.name});
  }
  if(!next.categories.includes(post.category))next.categories.push(post.category);
  next.posts.push(post);added++;
 }
 for(const project of legacy.projects||[]){
  if(!safeUrl(project.url)||!project.name)continue;
  if(next.projects.some(p=>p.url===project.url&&p.name===project.name))continue;
  next.projects.push({...project,id:crypto.randomUUID()});
 }
 const previous=data;data=next;
 if(!await saveCloudState(true)){data=previous;throw new Error(cloud.error)}
 showCloudData();return added;
}
$('cloud-import').onclick=()=>{$('legacy-error').hidden=true;$('legacy-file').value='';$('legacy-dialog').showModal()};
async function runLegacyImport(fromBrowser){
 if(cloud.busy)return;
 cloud.busy=true;cloudStatus('正在导入…');$('legacy-error').hidden=true;
 try{
  let legacy;
  if(fromBrowser){legacy=JSON.parse(localStorage.getItem(storageKey)||'null');if(!legacy)throw new Error('当前浏览器没有旧内容，请从原设备导出 JSON 备份后导入')}
  else{
   const file=$('legacy-file').files[0];if(!file)throw new Error('请选择 JSON 备份');
   if(file.size>150*1024*1024)throw new Error('备份文件过大');legacy=JSON.parse(await file.text());
  }
  const added=await mergeLegacy(legacy,fromBrowser);$('legacy-dialog').close();notify(`已导入 ${added} 篇文章，原备份保留`);
 }catch(error){$('legacy-error').textContent=errorMessage(error);$('legacy-error').hidden=false;cloudStatus('导入未完成')}
 finally{cloud.busy=false}
}
$('legacy-browser').onclick=()=>runLegacyImport(true);
$('legacy-form').onsubmit=e=>{e.preventDefault();void runLegacyImport(false)};
$('legacy-close').onclick=()=>$('legacy-dialog').close();
$('legacy-dialog').addEventListener('cancel',e=>{if(cloud.busy)e.preventDefault()});
(async()=>{
 cloud.busy=true;
 try{await restoreCloudSession();await loadCloudData()}
 catch(error){
  cloudStatus('请登录 Yang 账号');
  $('post-list').innerHTML='<div class="empty-posts"><strong>登录后查看文章</strong><button type="button" id="login-posts">登录</button></div>';
  $('login-posts').onclick=loginCloud;
  if(error.status!==400&&error.status!==401&&error.status!==403){cloudStatus('连接失败，请点击刷新');notify(errorMessage(error))}
 }
 finally{cloud.busy=false}
})();
