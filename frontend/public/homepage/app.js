/* exported validData */
'use strict';
// randomUUID is unavailable on plain HTTP; retain cryptographic IDs there.
if(typeof crypto.randomUUID!=='function'){
 crypto.randomUUID=()=>{
  const bytes=crypto.getRandomValues(new Uint8Array(16));
  bytes[6]=(bytes[6]&15)|64;bytes[8]=(bytes[8]&63)|128;
  const hex=Array.from(bytes,b=>b.toString(16).padStart(2,'0')).join('');
  return `${hex.slice(0,8)}-${hex.slice(8,12)}-${hex.slice(12,16)}-${hex.slice(16,20)}-${hex.slice(20)}`;
 };
}
const $=id=>document.getElementById(id);
const storageKey='yang-personal-home-preview-v1';
const defaultCategories=['开发笔记','工程实践','学习随记'];
let data={posts:[],links:[],categories:[...defaultCategories]},activeFilter='全部',activeTag='',query='',editPostId=null,readingId=null,toastTimer;
const esc=s=>String(s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const icon=n=>`<svg aria-hidden="true"><use href="#i-${n}"/></svg>`;
function safeUrl(value){if(typeof value!=='string')return null;const v=value.trim();if(!v||v.startsWith('//'))return null;try{const u=v.startsWith('/')?new URL(v,location.origin):new URL(v);return ['https:','http:'].includes(u.protocol)?u.href:null}catch{return null}}
function validData(v){return v&&Array.isArray(v.posts)&&Array.isArray(v.links)&&v.posts.every(p=>p&&typeof p.id==='string'&&typeof p.title==='string'&&typeof p.summary==='string'&&typeof p.body==='string'&&typeof p.category==='string'&&p.category.trim().length>0&&Array.isArray(p.tags)&&p.tags.every(t=>typeof t==='string')&&/^\d{4}-\d{2}-\d{2}$/.test(p.date))&&v.links.every(l=>l&&typeof l.id==='string'&&typeof l.name==='string'&&typeof l.description==='string'&&safeUrl(l.url))}
try{const theme=localStorage.getItem(storageKey+'-theme');if(theme==='dark')document.documentElement.dataset.theme='dark';}catch{ /* Leave the default page theme when storage is unavailable. */ }
let categoryFilterSignature='';
function renderCategoryFilters(){
 const signature=JSON.stringify(data.categories);if(signature===categoryFilterSignature)return;
 categoryFilterSignature=signature;
 document.querySelector('.post-filters').innerHTML=['全部',...data.categories,'草稿'].map(name=>`<button role="tab" aria-selected="${name===activeFilter}" data-filter="${esc(name)}">${esc(name)}</button>`).join('');
}
async function persist(){return saveCloudState()}
function notify(text){$('toast').textContent=text;$('toast').hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').hidden=true,3200)}
function dateText(date){return date.replaceAll('-','.');}
function today(){return new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date())}
function getPosts(){return data.posts.filter(p=>(activeFilter==='草稿'?p.draft:!p.draft&&(activeFilter==='全部'||p.category===activeFilter))&&(!activeTag||p.tags.includes(activeTag))&&[p.title,p.summary,p.body,...p.tags].join(' ').toLowerCase().includes(query.toLowerCase())).sort((a,b)=>b.date.localeCompare(a.date));}
function renderPosts(){
 renderCategoryFilters();
 const posts=getPosts();
 const unfiltered=activeFilter==='全部'&&!activeTag&&!query;
 $('post-count').textContent=data.posts.filter(p=>!p.draft).length;
 $('results-label').textContent=(activeFilter==='草稿'?'草稿 ':activeTag?'#'+activeTag+' · ':'')+`共 ${posts.length} 篇记录`;
 $('post-list').classList.toggle('featured-list',unfiltered&&posts.length>=3);
 $('post-list').innerHTML=posts.length?posts.map(p=>`
  <article class="post-row">
   <button class="post-main" data-open-post="${esc(p.id)}" aria-label="阅读：${esc(p.title)}">
    <time class="post-date" datetime="${esc(p.date)}">${dateText(p.date)}</time>
    <div class="post-content">
     <h3>${esc(p.title)}</h3>
     ${p.summary.trim()?`<p class="post-summary">${esc(p.summary)}</p>`:''}
     <div class="post-meta"><span>${esc(p.category)}</span>${p.sample?'<span class="sample-badge">示例</span>':''}${p.draft?'<span class="sample-badge">草稿</span>':''}</div>
    </div>
   </button>
  </article>`).join(''):`<div class="empty-posts"><strong>${activeFilter==='草稿'&&!query?'暂无草稿':'没有找到相关文章'}</strong><button id="clear-filters">查看全部文章</button></div>`;
 $('results-label').hidden=unfiltered;
 document.querySelectorAll('[data-filter]').forEach(b=>b.setAttribute('aria-selected',b.dataset.filter===activeFilter));
 renderTags();
}
function renderTags(){const tags=[...new Set(data.posts.filter(p=>!p.draft).flatMap(p=>p.tags))];$('topic-tags').innerHTML=tags.map(t=>`<button data-tag="${esc(t)}" class="${activeTag===t?'active':''}" aria-pressed="${activeTag===t}">${esc(t)}</button>`).join('')||'<span class="local-save-note">添加文章后，话题会出现在这里。</span>';}
function inline(text,assets){
 const plain=value=>esc(value).replace(/\*\*([^*]+)\*\*/g,'<strong>$1</strong>').replace(/\*([^*]+)\*/g,'<em>$1</em>');
 const pattern=/`([^`]+)`|(!?)\[([^\]]*)\]\((<[^>]*>|(?:[^()\n]|\([^()\n]*\))+)\)/g;
 let result='',last=0;
 for(const match of text.matchAll(pattern)){
  result+=plain(text.slice(last,match.index));last=match.index+match[0].length;
  if(match[1]!==undefined){result+='<code>'+esc(match[1])+'</code>';continue}
  const image=match[2]==='!',label=match[3],target=match[4].trim().replace(/^<|>$/g,'');
  const local=resolveAsset(target,assets),remote=safeUrl(target),url=local?.url||remote;
  if(image){result+=url&&(!local||imageAsset(local))?`<img src="${esc(url)}" alt="${esc(label)}" loading="lazy">`:`<span class="missing-asset">未导入图片：${esc(target)}</span>`}
  else if(url){result+=`<a href="${esc(url)}" ${local?`download="${esc(local.name)}"`:'target="_blank" rel="noopener noreferrer"'}>${plain(label)}</a>`}
  else result+=plain(label||target);
 }
 return result+plain(text.slice(last));
}
function markdown(source,assets){let html='',code=false,codeLines=[],list='';const close=()=>{if(list){html+=`</${list}>`;list=''}};for(const line of source.split('\n')){if(/^```/.test(line)){close();if(code){html+='<pre><code>'+esc(codeLines.join('\n'))+'</code></pre>';codeLines=[]}code=!code;continue}if(code){codeLines.push(line);continue}const h=line.match(/^(#{1,6})\s+(.*)$/),li=line.match(/^\s*([-*]|\d+\.)\s+(.*)$/);if(li){const kind=/\d/.test(li[1])?'ol':'ul';if(list!==kind){close();list=kind;html+=`<${kind}>`}html+='<li>'+inline(li[2],assets)+'</li>';continue}close();if(h){const level=Math.min(Math.max(h[1].length,2),4);html+=`<h${level}>${inline(h[2],assets)}</h${level}>`}else if(/^>\s?/.test(line)){html+='<blockquote>'+inline(line.replace(/^>\s?/,''),assets)+'</blockquote>'}else if(line.trim()){html+='<p>'+inline(line,assets)+'</p>'}}close();if(code)html+='<pre><code>'+esc(codeLines.join('\n'))+'</code></pre>';return html;}
let readerGeneration=0;
async function openPost(id){
 const post=data.posts.find(p=>p.id===id);if(!post)return;
 const generation=++readerGeneration;readingId=id;
 $('reader-title').textContent=post.title;$('reader-summary').textContent=post.summary;$('reader-summary').hidden=!post.summary;
 $('reader-meta').innerHTML=`<span>${esc(post.category)}</span><time datetime="${esc(post.date)}">${dateText(post.date)}</time>${post.sample?'<span class="sample-badge">示例文章</span>':''}${post.draft?'<span class="sample-badge">草稿</span>':''}`;
 $('reader-content').textContent='正在读取文章…';$('post-reader').showModal();$('post-reader').scrollTop=0;
 const loaded=await prepareReaderAssets(post.attachments||[]);
 if(generation!==readerGeneration||!$('post-reader').open)return;
 useReaderAssets(loaded);
 $('reader-content').innerHTML=markdown(post.body)+attachmentDownloads(post.attachments||[]);
}
const editorFields=['edit-title','edit-summary','edit-body','edit-category','edit-tags'];
const editorBuffers=new Map();
let editorBaseline='';
function editorSnapshot(){return JSON.stringify({fields:editorFields.map(id=>$(id).value),assets:editorAssetSnapshot()})}
function updateEditorState(){
 $('title-count').textContent=`${$('edit-title').value.length} / 200`;
 $('summary-count').textContent=`${$('edit-summary').value.length} / 500`;
 $('editor-dirty').hidden=editorSnapshot()===editorBaseline;
}
function editPost(id=null){
 resetEditorPreview();
 editPostId=id;
 const post=data.posts.find(p=>p.id===id);
 $('post-form').reset();
 $('editor-heading').textContent=post?'编辑文章':'写文章';
 $('edit-title').value=post?.title||'';
 $('edit-category').value=post?.category||data.categories[0];
 $('edit-tags').value=post?.tags.join(', ')||'';
 $('edit-summary').value=post?.summary||'';
 $('edit-body').value=post?.body||'';
 resetEditorAssets(post?.attachments||[]);
 editorBaseline=editorSnapshot();
 const buffer=editorBuffers.get(id||'new');
 if(buffer){editorFields.forEach((field,index)=>$(field).value=buffer.fields[index]);resetEditorAssets(buffer.assets)}
 syncCategory();
 $('editor-state-label').textContent=post&&!post.draft?'已保存文章':'草稿';
 $('post-error').hidden=true;
 updateEditorState();
 $('post-editor').showModal();
 $('post-editor').scrollTop=0;
 $('edit-title').focus({preventScroll:true});
}
$('post-form').addEventListener('input',updateEditorState);
$('post-form').addEventListener('change',updateEditorState);
$('post-editor').addEventListener('close',()=>{
 const key=editPostId||'new';
 if(editorSnapshot()!==editorBaseline)editorBuffers.set(key,{fields:editorFields.map(id=>$(id).value),assets:editorAssets.map(a=>({...a}))});
 else editorBuffers.delete(key);
});
$('post-form').addEventListener('submit',async e=>{
 e.preventDefault();if(editorSaving)return;
 const title=$('edit-title').value.trim(),body=$('edit-body').value.trim();
 if(!title||!body){$('post-error').textContent='请填写文章标题与正文。';$('post-error').hidden=false;return}
 const old=data.posts.find(p=>p.id===editPostId);
 const post={id:old?.id||'post-'+crypto.randomUUID(),title,body,summary:$('edit-summary').value.trim(),category:$('edit-category').value,tags:[...new Set($('edit-tags').value.split(/[,，]/).map(t=>t.trim()).filter(Boolean))].slice(0,8),date:old?.date||today(),draft:e.submitter?.value==='draft',sample:false,attachments:editorAssets.map(a=>({...a}))};
 setEditorSaving(true);$('post-error').hidden=true;
 try{
  await storeEditorAssets();
  const previous=data;
  data={...data,posts:old?data.posts.map(p=>p.id===old.id?post:p):[post,...data.posts]};
  if(!await persist()){data=previous;throw new Error(cloud.error||'服务器保存失败')}
  activeFilter=post.draft?'草稿':'全部';activeTag='';query='';$('post-search').value='';renderPosts();
  editorBaseline=editorSnapshot();editorBuffers.delete(editPostId||'new');$('post-editor').close();$('writing').scrollIntoView({block:'start'});
  notify(post.draft?'草稿与附件已保存到服务器':'文章与附件已保存到服务器');$('export-working-copy').hidden=true;
 }catch(error){
  $('export-working-copy').hidden=false;$('post-error').textContent=(error.message||'服务器暂时不可用')+'。当前输入与附件已保留。';$('post-error').hidden=false;$('post-error').scrollIntoView({block:'center'});
 }finally{setEditorSaving(false)}
});
$('post-list').addEventListener('click',e=>{const b=e.target.closest('[data-open-post]');if(b)openPost(b.dataset.openPost);if(e.target.closest('#clear-filters')){activeFilter='全部';activeTag='';query='';$('post-search').value='';renderPosts()}});
$('new-post').onclick=()=>editPost();$('edit-current-post').onclick=()=>{$('post-reader').close();editPost(readingId)};
document.querySelectorAll('[data-close]').forEach(b=>b.onclick=()=>$(b.dataset.close).close());
document.querySelectorAll('dialog').forEach(d=>d.addEventListener('click',e=>{const r=d.getBoundingClientRect();if(e.target===d&&(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom))d.close()}));
document.querySelector('.post-filters').addEventListener('click',e=>{const button=e.target.closest('[data-filter]');if(!button)return;activeFilter=button.dataset.filter;activeTag='';renderPosts()});
document.querySelector('.post-filters').addEventListener('keydown',e=>{
 const button=e.target.closest('[data-filter]');if(!button||!['ArrowLeft','ArrowRight','Home','End'].includes(e.key))return;
 e.preventDefault();const all=[...document.querySelectorAll('[data-filter]')],index=all.indexOf(button);
 const next=all[e.key==='Home'?0:e.key==='End'?all.length-1:(index+(e.key==='ArrowRight'?1:all.length-1))%all.length];next.focus();next.click();
});
$('topic-tags').onclick=e=>{const b=e.target.closest('[data-tag]');if(!b)return;activeTag=activeTag===b.dataset.tag?'':b.dataset.tag;activeFilter='全部';query='';$('post-search').value='';renderPosts();document.querySelector('.topics-section').open=false;$('writing').scrollIntoView({block:'start'})};
$('search-toggle').onclick=()=>{const open=$('search-wrap').hidden;$('search-wrap').hidden=!open;$('search-toggle').setAttribute('aria-expanded',open);if(open)$('post-search').focus();else{query='';$('post-search').value='';renderPosts()}};
$('post-search').oninput=e=>{query=e.target.value;renderPosts()};
function updateThemeButton(){const dark=document.documentElement.dataset.theme==='dark';$('theme-toggle').innerHTML=icon(dark?'sun':'moon');$('theme-toggle').setAttribute('aria-label',dark?'切换到浅色模式':'切换到深色模式');$('theme-toggle').title=dark?'切换到浅色模式':'切换到深色模式';}
$('theme-toggle').onclick=()=>{const dark=document.documentElement.dataset.theme!=='dark';document.documentElement.dataset.theme=dark?'dark':'light';try{localStorage.setItem(storageKey+'-theme',dark?'dark':'light')}catch{ /* Keep the active theme if preference storage is unavailable. */ }updateThemeButton()};
$('preview-info').onclick=()=>$('info-dialog').showModal();
$('export-data').onclick=()=>{const url=URL.createObjectURL(new Blob([JSON.stringify({version:1,exportedAt:new Date().toISOString(),...data},null,2)],{type:'application/json;charset=utf-8'}));const a=document.createElement('a');a.href=url;a.download='yang-home-'+today()+'.json';a.click();setTimeout(()=>URL.revokeObjectURL(url),1000);notify('文章与网址备份已导出')};
document.querySelectorAll('.nav-link').forEach(a=>a.onclick=()=>{document.querySelectorAll('.nav-link').forEach(n=>n.classList.toggle('active',n===a))});
function updateActiveNav(){let active='about';for(const id of ['about','projects','writing']){if($(id).getBoundingClientRect().top<=140)active=id;}document.querySelectorAll('.nav-link').forEach(a=>a.classList.toggle('active',a.getAttribute('href')==='#'+active));}
window.addEventListener('scroll',updateActiveNav,{passive:true});window.addEventListener('resize',updateActiveNav);updateActiveNav();
renderPosts();updateThemeButton();
