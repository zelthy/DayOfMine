/* exported attachmentDownloads, editorAssetSnapshot, readLegacyAsset, resetEditorAssets, resolveAsset, setEditorSaving, storeEditorAssets, useReaderAssets */
'use strict';

// File bytes are stored on the server; IndexedDB is only read for legacy import.
let editorAssets=[], editorSaving=false, assetDBPromise;
const pendingAssets=new Map();
const readerAssetMap=new Map();
let readerAssetUrls=[];
let editorPreviewMode=false,editorPreviewVersion=0;
let editorPreviewUrls=[];
function assetDB(){
 if(!assetDBPromise)assetDBPromise=new Promise((resolve,reject)=>{
  const request=indexedDB.open('yang-home-attachments',1);
  request.onupgradeneeded=()=>request.result.createObjectStore('files');
  request.onsuccess=()=>resolve(request.result);
  request.onerror=()=>{assetDBPromise=null;reject(request.error)};
 });
 return assetDBPromise;
}
async function readLegacyAsset(id){
 const db=await assetDB();
 return new Promise((resolve,reject)=>{const request=db.transaction('files').objectStore('files').get(id);request.onsuccess=()=>resolve(request.result);request.onerror=()=>reject(request.error)});
}
async function readAsset(id){
 if(pendingAssets.has(id))return pendingAssets.get(id);
 return downloadCloudAsset(id);
}
async function storeEditorAssets(){
 for(const asset of editorAssets)if(pendingAssets.has(asset.id))await uploadCloudAsset(asset.id,pendingAssets.get(asset.id));
}
function normalizeAssetPath(value){
 let path=String(value).trim().replace(/^<|>$/g,'').split(/[?#]/)[0];
 try{path=decodeURIComponent(path)}catch{ /* Keep the original path if it cannot be decoded. */ }
 const parts=[];
 for(const part of path.replaceAll('\\','/').split('/')){
  if(!part||part==='.')continue;
  if(part==='..')parts.pop();else parts.push(part);
 }
 return parts.join('/');
}
function assetType(file){
 const ext=file.name.split('.').pop().toLowerCase();
 return ({png:'image/png',jpg:'image/jpeg',jpeg:'image/jpeg',gif:'image/gif',webp:'image/webp',svg:'image/svg+xml',avif:'image/avif',pdf:'application/pdf',txt:'text/plain'})[ext]||file.type||'application/octet-stream';
}
function imageAsset(asset){return /^image\/(png|jpeg|gif|webp|svg\+xml|avif|bmp)$/.test(asset.type)}
function editorAssetSnapshot(){return editorAssets.map(({id,path})=>({id,path}))}
function resetEditorAssets(assets=[]){editorAssets=assets.map(a=>({...a}));renderAttachments();$('import-notice').hidden=true}
function renderAttachments(){
 $('attachment-panel').hidden=!editorAssets.length;
 $('attachment-count').textContent=editorAssets.length;
 if(editorPreviewMode)void renderEditorPreview();
 $('attachment-list').innerHTML=editorAssets.map(a=>`<li class="attachment-row"><span class="attachment-info">${esc(a.path)}<small>${a.size<1024?`${a.size} B`:`${Math.ceil(a.size/1024)} KB`}</small></span><button type="button" data-insert-asset="${esc(a.id)}" aria-label="插入附件：${esc(a.name)}">插入正文</button><button type="button" data-remove-asset="${esc(a.id)}" aria-label="移除附件：${esc(a.name)}">移除</button></li>`).join('');
}
function importNotice(message){$('import-notice').textContent=message;$('import-notice').hidden=false}
function insertAsset(id){
 const asset=editorAssets.find(a=>a.id===id);if(!asset)return;
 const path=asset.path.split('/').map(encodeURIComponent).join('/');
 const name=asset.name.replace(/[[\]]/g,'');
 const text=`${imageAsset(asset)?'!':''}[${name}](${path})`;
 void setEditorMode('edit');
 const editor=$('edit-body');editor.setRangeText(`\n${text}\n`,editor.selectionStart,editor.selectionEnd,'end');editor.focus();updateEditorState();
}
$('attachment-list').onclick=e=>{
 const insert=e.target.closest('[data-insert-asset]');if(insert)insertAsset(insert.dataset.insertAsset);
 const remove=e.target.closest('[data-remove-asset]');if(remove){editorAssets=editorAssets.filter(a=>a.id!==remove.dataset.removeAsset);renderAttachments();updateEditorState()}
};
let packageImportVersion=0;
function setPackageImportBusy(busy){
 document.querySelectorAll('#markdown-import-dialog button,#markdown-import-dialog input').forEach(el=>el.disabled=busy);
 $('confirm-markdown-import').textContent=busy?'正在导入…':'导入';
}
$('import-markdown').onclick=()=>{
 packageImportVersion++;setPackageImportBusy(false);$('markdown-import-form').reset();$('markdown-import-error').hidden=true;$('markdown-import-dialog').showModal();
};
$('markdown-import-dialog').addEventListener('close',()=>{packageImportVersion++;$('markdown-import-form').reset();setPackageImportBusy(false)});
$('markdown-import-form').onsubmit=async e=>{
 e.preventDefault();
 const file=$('md-file').files[0],files=[...$('asset-folder').files];
 if(!file||!/\.(md|markdown)$/i.test(file.name)){
  $('markdown-import-error').textContent='请选择一个 .md 或 .markdown 文档。';$('markdown-import-error').hidden=false;return;
 }
 const version=++packageImportVersion;
 setPackageImportBusy(true);$('markdown-import-error').hidden=true;
 try{
  const body=(await file.text()).replace(/^\uFEFF/,'').replace(/\r\n?/g,'\n');
  if(version!==packageImportVersion||!$('markdown-import-dialog').open)return;
  const previous=$('edit-body').value;
  const {added,skipped}=importAssets(files);
  $('edit-body').value=previous.trim()?`${previous}\n\n${body}`:body;
  if(!$('edit-title').value.trim())$('edit-title').value=(body.match(/^#\s+(.+)$/m)?.[1]||file.name.replace(/\.(md|markdown)$/i,'')).slice(0,200);
  updateEditorState();
  importNotice(`已导入 ${file.name}${added?` 和 ${added} 个附件`:''}${skipped?`，跳过 ${skipped} 个同路径附件`:''}${previous.trim()?'；正文已追加到末尾':''}。`);
  $('markdown-import-dialog').close();
  await setEditorMode('preview');
 }catch{
  if(version===packageImportVersion){$('markdown-import-error').textContent='导入失败，请重新选择文档和附件文件夹。';$('markdown-import-error').hidden=false}
 }finally{if(version===packageImportVersion)setPackageImportBusy(false)}
};
function importAssets(files){
 let added=0,skipped=0;
 for(const file of files){
  const path=normalizeAssetPath(file.webkitRelativePath||`assets/${file.name}`);
  if(editorAssets.some(a=>a.path===path)){skipped++;continue}
  const id=crypto.randomUUID(),type=assetType(file);
  pendingAssets.set(id,new Blob([file],{type}));
  editorAssets.push({id,path,name:file.name,type,size:file.size});added++;
 }
 renderAttachments();updateEditorState();
 return {added,skipped};
}


function clearReaderAssets(){readerAssetUrls.forEach(URL.revokeObjectURL);readerAssetUrls=[];readerAssetMap.clear()}
async function prepareReaderAssets(assets=[]){
 const loaded=await Promise.all(assets.map(async a=>{try{return {...a,blob:await readAsset(a.id)}}catch{return {...a,blob:null}}}));
 return loaded;
}
function useReaderAssets(loaded){
 clearReaderAssets();
 for(const asset of loaded){
  if(!asset.blob)continue;
  const url=URL.createObjectURL(new Blob([asset.blob],{type:asset.type}));readerAssetUrls.push(url);readerAssetMap.set(normalizeAssetPath(asset.path),{...asset,url});
 }
}
function resolveAsset(path,assets=readerAssetMap){
 const normalized=normalizeAssetPath(path);
 if(assets.has(normalized))return assets.get(normalized);
 const matches=[...assets.values()].filter(a=>a.path.split('/').pop()===normalized.split('/').pop());
 return matches.length===1?matches[0]:null;
}
function attachmentDownloads(assets=[]){
 if(!assets.length)return '';
 return '<div class="reader-attachments"><strong>附件</strong>'+assets.map(a=>{
  const asset=readerAssetMap.get(normalizeAssetPath(a.path));
  return asset?`<a href="${esc(asset.url)}" download="${esc(a.name)}">${esc(a.path)}</a>`:`<span class="missing-asset">附件未找到：${esc(a.path)}</span>`;
 }).join('')+'</div>';
}
$('post-reader').addEventListener('close',clearReaderAssets);

// Preview reads the current buffer and its attachments without saving the post.
function clearEditorPreviewAssets(){
 editorPreviewUrls.forEach(URL.revokeObjectURL);editorPreviewUrls=[];
}
function updateEditorMode(){
 $('markdown-editor-panel').hidden=editorPreviewMode;
 $('markdown-preview-panel').hidden=!editorPreviewMode;
 for(const [id,selected] of [['markdown-edit-tab',!editorPreviewMode],['markdown-preview-tab',editorPreviewMode]]){
  $(id).setAttribute('aria-selected',String(selected));$(id).tabIndex=selected?0:-1;
 }
}
function resetEditorPreview(){
 editorPreviewMode=false;editorPreviewVersion++;clearEditorPreviewAssets();
 $('markdown-preview-panel').innerHTML='';$('markdown-preview-panel').removeAttribute('aria-busy');updateEditorMode();
}
async function renderEditorPreview(){
 if(!editorPreviewMode)return;
 const version=++editorPreviewVersion,source=$('edit-body').value;
 const assets=editorAssets.map(asset=>({...asset}));
 const panel=$('markdown-preview-panel');
 clearEditorPreviewAssets();panel.setAttribute('aria-busy','true');panel.textContent='正在生成预览…';
 try{
  const loaded=await prepareReaderAssets(assets);
  if(version!==editorPreviewVersion||!editorPreviewMode)return;
  const previewAssets=new Map();
  for(const asset of loaded){
   if(!asset.blob)continue;
   const url=URL.createObjectURL(new Blob([asset.blob],{type:asset.type}));editorPreviewUrls.push(url);previewAssets.set(normalizeAssetPath(asset.path),{...asset,url});
  }
  panel.innerHTML=source.trim()?markdown(source,previewAssets):'<p class="markdown-preview-empty">暂无正文</p>';
 }catch{
  if(version===editorPreviewVersion){clearEditorPreviewAssets();panel.textContent='预览暂时无法生成，正文和附件仍保留，可重新点击预览。'}
 }finally{if(version===editorPreviewVersion)panel.removeAttribute('aria-busy')}
}
async function setEditorMode(mode){
 if(mode==='edit'){resetEditorPreview();return}
 editorPreviewMode=true;updateEditorMode();await renderEditorPreview();
}
$('markdown-edit-tab').onclick=()=>setEditorMode('edit');
$('markdown-preview-tab').onclick=()=>setEditorMode('preview');
for(const id of ['markdown-edit-tab','markdown-preview-tab'])$(id).addEventListener('keydown',e=>{
 if(!['ArrowLeft','ArrowRight','Home','End'].includes(e.key))return;
 e.preventDefault();const preview=e.key==='End'||(e.key!=='Home'&&id==='markdown-edit-tab');
 void setEditorMode(preview?'preview':'edit');$(preview?'markdown-preview-tab':'markdown-edit-tab').focus();
});
$('edit-body').addEventListener('invalid',()=>{void setEditorMode('edit')});
$('post-editor').addEventListener('close',resetEditorPreview);

// Rounded, keyboard-operable category popup; native select remains the form value.
let categoryOptions=[];
let activeCategory=0;
function syncCategory(preferred=$('edit-category').value){
 const selected=data.categories.includes(preferred)?preferred:data.categories[0];
 $('edit-category').innerHTML=data.categories.map(name=>`<option value="${esc(name)}">${esc(name)}</option>`).join('');
 $('edit-category').value=selected;
 $('category-options').innerHTML=data.categories.map((name,index)=>`<button type="button" id="category-${index}" role="option" data-category="${esc(name)}" aria-selected="${name===selected}" tabindex="-1">${esc(name)}</button>`).join('');
 categoryOptions=[...document.querySelectorAll('[data-category]')];
 $('category-value').textContent=$('edit-category').value;
 categoryOptions.forEach(option=>option.setAttribute('aria-selected',String(option.dataset.category===$('edit-category').value)));
 closeCategory();
}
function closeCategory(){
 $('category-options').hidden=true;$('category-trigger').setAttribute('aria-expanded','false');$('category-trigger').removeAttribute('aria-activedescendant');
}
function focusCategory(index){
 activeCategory=(index+categoryOptions.length)%categoryOptions.length;
 categoryOptions.forEach((option,i)=>option.classList.toggle('active-option',i===activeCategory));
 $('category-trigger').setAttribute('aria-activedescendant',categoryOptions[activeCategory].id);
 categoryOptions[activeCategory].scrollIntoView({block:'nearest'});
}
function openCategory(){
 $('category-options').hidden=false;$('category-trigger').setAttribute('aria-expanded','true');
 focusCategory(Math.max(0,categoryOptions.findIndex(o=>o.dataset.category===$('edit-category').value)));
}
function chooseCategory(index){$('edit-category').value=categoryOptions[index].dataset.category;syncCategory();updateEditorState();$('category-trigger').focus()}
$('category-trigger').onclick=()=>$('category-options').hidden?openCategory():closeCategory();
$('category-options').onclick=e=>{const option=e.target.closest('[data-category]');if(option)chooseCategory(categoryOptions.indexOf(option))};
$('category-trigger').onkeydown=e=>{
 const opened=!$('category-options').hidden;
 if(['ArrowDown','ArrowUp','Home','End'].includes(e.key)){
  e.preventDefault();if(!opened)openCategory();else focusCategory(e.key==='Home'?0:e.key==='End'?categoryOptions.length-1:activeCategory+(e.key==='ArrowUp'?-1:1));
 }else if(opened&&['Enter',' '].includes(e.key)){e.preventDefault();chooseCategory(activeCategory)}
 else if(opened&&e.key==='Escape'){e.preventDefault();e.stopPropagation();closeCategory()}
 else if(e.key==='Tab')closeCategory();
};
document.addEventListener('click',e=>{if(!$('category-select').contains(e.target))closeCategory()});
$('category-select').addEventListener('focusout',e=>{if(!$('category-select').contains(e.relatedTarget))closeCategory()});
$('post-editor').addEventListener('cancel',e=>{if(editorSaving)e.preventDefault()});
function setEditorSaving(saving){
 editorSaving=saving;
 document.querySelectorAll('#post-form button,#post-form input,#post-form textarea,#post-form select,.writing-topbar button').forEach(el=>el.disabled=saving);
}
function blobDataUrl(blob){return new Promise((resolve,reject)=>{const reader=new FileReader();reader.onload=()=>resolve(reader.result);reader.onerror=()=>reject(reader.error);reader.readAsDataURL(blob)})}
async function exportSnapshot(snapshot=data){
 try{
  const attachments={};
  for(const post of snapshot.posts)for(const asset of post.attachments||[]){if(attachments[asset.id])continue;const blob=await readAsset(asset.id);if(!blob)throw new Error('附件缺失');attachments[asset.id]=await blobDataUrl(blob)}
  const url=URL.createObjectURL(new Blob([JSON.stringify({version:2,exportedAt:new Date().toISOString(),...snapshot,attachments},null,2)],{type:'application/json;charset=utf-8'}));
  const a=document.createElement('a');a.href=url;a.download='yang-home-'+today()+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);notify('文章与附件备份已导出');
 }catch(error){notify('备份未完成：'+(error.message||'附件读取失败'))}
};

$('export-data').onclick=()=>exportSnapshot();
syncCategory();
