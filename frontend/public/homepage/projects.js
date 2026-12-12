'use strict';
if(!Array.isArray(data.projects))data.projects=[{id:'dayofmine',name:'DayOfMine',url:location.origin+'/'}];
let editingProject=null;
function renderProjects(){
 closeProjectMenu();
 $('project-grid').innerHTML=data.projects.map(project=>`<article class="project-item"><a class="project-card" data-project-id="${esc(project.id)}" href="${esc(safeUrl(project.url)||'#projects')}" target="_blank" rel="noopener noreferrer" aria-label="打开 ${esc(project.name)}（新标签页）" aria-haspopup="menu" aria-controls="project-context-menu" aria-expanded="false"><h2 class="project-name">${esc(project.name)}</h2></a></article>`).join('');
}
function editProject(id=null){
 editingProject=id;const project=data.projects.find(p=>p.id===id);
 $('project-heading').textContent=project?'编辑链接':'添加链接';$('project-title').value=project?.name||'';$('project-url').value=project?.url||'';$('project-error').hidden=true;$('project-editor').showModal();
}
$('add-project').onclick=()=>editProject();
$('project-form').onsubmit=async e=>{
 e.preventDefault();const name=$('project-title').value.trim(),url=safeUrl($('project-url').value);
 if(!name||!url){$('project-error').textContent='请填写名称和有效的 http / https 网址。';$('project-error').hidden=false;return}
 const previous=data.projects;
 const item={id:editingProject||crypto.randomUUID(),name,url};
 data.projects=editingProject?data.projects.map(p=>p.id===editingProject?item:p):[...data.projects,item];
 if(!await persist()){data.projects=previous;$('project-error').textContent=cloud.error||'服务器保存失败，请重试。';$('project-error').hidden=false;return}
 renderProjects();$('project-editor').close();notify('链接已保存到服务器');
};
async function deleteProject(id){
 const index=data.projects.findIndex(p=>p.id===id);if(index<0)return;
 const previous=data.projects,removed=previous[index];data.projects=previous.filter(p=>p.id!==removed.id);
 if(!await persist()){data.projects=previous;notify(cloud.error||'删除未保存，请重试。');return}
 renderProjects();(document.querySelector('.project-card')||$('add-project')).focus();notify(`已删除 ${removed.name}`);clearTimeout(toastTimer);
 const undo=document.createElement('button');undo.type='button';undo.textContent='撤销';
 undo.onclick=async()=>{const before=data.projects;const restored=[...before];restored.splice(Math.min(index,restored.length),0,removed);data.projects=restored;if(!await persist()){data.projects=before;notify(cloud.error||'撤销未保存，请重试。');return}renderProjects();notify('链接已恢复')};
 $('toast').append(' ',undo);toastTimer=setTimeout(()=>$('toast').hidden=true,12000);
}


let contextProjectId=null,contextCard=null,longPressTimer=null,touchStart=null,suppressClick=null;
function closeProjectMenu(restoreFocus=false){
 const card=contextCard;
 $('project-context-menu').hidden=true;
 if(card)card.setAttribute('aria-expanded','false');
 contextProjectId=null;contextCard=null;
 if(restoreFocus&&card?.isConnected)card.focus({preventScroll:true});
}
function openProjectMenu(card,x,y){
 const project=data.projects.find(p=>p.id===card.dataset.projectId);if(!project)return;
 closeProjectMenu();contextProjectId=project.id;contextCard=card;
 const menu=$('project-context-menu');
 $('context-edit-project').setAttribute('aria-label',`编辑链接：${project.name}`);
 $('context-delete-project').setAttribute('aria-label',`删除链接：${project.name}`);
 menu.hidden=false;card.setAttribute('aria-expanded','true');
 const bounds=menu.getBoundingClientRect();
 menu.style.left=Math.max(8,Math.min(x,window.innerWidth-bounds.width-8))+'px';
 menu.style.top=Math.max(8,Math.min(y,window.innerHeight-bounds.height-8))+'px';
 $('context-edit-project').focus({preventScroll:true});
}
function menuAtCard(card){const rect=card.getBoundingClientRect();openProjectMenu(card,rect.left+12,rect.bottom+4)}
$('project-grid').addEventListener('contextmenu',e=>{
 const card=e.target.closest('.project-card');if(!card)return;
 e.preventDefault();clearTimeout(longPressTimer);
 if(touchStart)suppressClick={id:card.dataset.projectId,until:Date.now()+1500};
 if(e.clientX||e.clientY)openProjectMenu(card,e.clientX,e.clientY);else menuAtCard(card);
});
$('project-grid').addEventListener('keydown',e=>{
 const card=e.target.closest('.project-card');if(!card)return;
 if(e.key==='ContextMenu'||(e.shiftKey&&e.key==='F10')){e.preventDefault();menuAtCard(card)}
});
$('context-edit-project').onclick=()=>{const id=contextProjectId;closeProjectMenu(true);if(id)editProject(id)};
$('context-delete-project').onclick=()=>{const id=contextProjectId;closeProjectMenu(true);if(id)deleteProject(id)};
$('project-context-menu').addEventListener('keydown',e=>{
 const items=[$('context-edit-project'),$('context-delete-project')],index=items.indexOf(document.activeElement);
 if(['ArrowDown','ArrowUp','Home','End'].includes(e.key)){
  e.preventDefault();items[e.key==='Home'?0:e.key==='End'?items.length-1:(index+(e.key==='ArrowUp'?items.length-1:1))%items.length].focus();
 }else if(e.key==='Escape'){e.preventDefault();closeProjectMenu(true)}
 else if(e.key==='Tab')closeProjectMenu(true);
});
document.addEventListener('pointerdown',e=>{if(!$('project-context-menu').contains(e.target))closeProjectMenu()});
window.addEventListener('resize',()=>closeProjectMenu());
window.addEventListener('scroll',()=>closeProjectMenu(),true);
window.addEventListener('blur',()=>closeProjectMenu());
function cancelLongPress(){clearTimeout(longPressTimer);longPressTimer=null;touchStart=null}
$('project-grid').addEventListener('pointerdown',e=>{
 if(e.pointerType!=='touch')return;
 const card=e.target.closest('.project-card');if(!card)return;
 cancelLongPress();touchStart={x:e.clientX,y:e.clientY};
 longPressTimer=setTimeout(()=>{suppressClick={id:card.dataset.projectId,until:Date.now()+1500};openProjectMenu(card,e.clientX,e.clientY);longPressTimer=null},550);
});
$('project-grid').addEventListener('pointermove',e=>{if(touchStart&&Math.hypot(e.clientX-touchStart.x,e.clientY-touchStart.y)>10)cancelLongPress()});
for(const event of ['pointerup','pointercancel','pointerleave'])$('project-grid').addEventListener(event,cancelLongPress);
$('project-grid').addEventListener('click',e=>{
 const card=e.target.closest('.project-card');
 if(card&&suppressClick?.id===card.dataset.projectId&&Date.now()<suppressClick.until){e.preventDefault();e.stopPropagation();suppressClick=null}
},true);
renderProjects();
