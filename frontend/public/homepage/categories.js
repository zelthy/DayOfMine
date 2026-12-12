'use strict';
let pendingCategoryDelete=null,categoryMigrationTarget=null;
function categoryError(message){$('category-error').textContent=message;$('category-error').hidden=!message}
function cancelCategoryDelete(){pendingCategoryDelete=null;categoryMigrationTarget=null;$('category-migration').hidden=true}
function renderCategoryManager(){
 $('category-manager-list').innerHTML=data.categories.map(name=>{
  const count=data.posts.filter(post=>post.category===name).length;
  return `<li><div><span>${esc(name)}</span><small>${count} 篇</small></div><button type="button" data-delete-category="${esc(name)}" aria-label="删除分类：${esc(name)}" ${data.categories.length===1?'disabled title="至少保留一个分类，可先新增分类"':''}>删除</button></li>`;
 }).join('');
 $('category-minimum').hidden=data.categories.length>1;
}
$('manage-categories').onclick=()=>{
 closeCategory();categoryError('');cancelCategoryDelete();$('category-form').reset();renderCategoryManager();$('category-manager').showModal();
};
$('category-form').onsubmit=async e=>{
 e.preventDefault();const name=$('new-category').value.trim();
 if(!name||name.length>24){categoryError('请输入 1–24 字的分类名称。');return}
 if(['全部','草稿'].includes(name)){categoryError('“全部”和“草稿”是系统筛选项，请换一个名称。');return}
 if(data.categories.some(c=>c.toLocaleLowerCase()===name.toLocaleLowerCase())){categoryError('这个分类已存在。');return}
 const previous=data;data={...data,categories:[...data.categories,name]};
 if(!await persist()){data=previous;categoryError(cloud.error||'新增未保存，请重试。');return}
 categoryError('');cancelCategoryDelete();$('category-form').reset();renderCategoryManager();syncCategory(name);renderPosts();updateEditorState();notify('分类已新增，并选用于当前文章');$('new-category').focus();
};
async function deleteCategory(name,target){
 if(data.categories.length<=1||!data.categories.includes(name)||!data.categories.includes(target)||name===target)return;
 const previous=data;
 data={...data,categories:data.categories.filter(c=>c!==name),posts:data.posts.map(post=>post.category===name?{...post,category:target}:post)};
 if(!await persist()){data=previous;categoryError(cloud.error||'删除未保存，请重试。');return}
 const selected=$('edit-category').value===name?target:$('edit-category').value;
 // Migrate only the category; retain all unsaved text and attachment references.
 for(const buffer of editorBuffers.values())if(buffer.fields[3]===name)buffer.fields[3]=target;
 if(editorBaseline){const baseline=JSON.parse(editorBaseline);if(baseline.fields[3]===name)baseline.fields[3]=target;editorBaseline=JSON.stringify(baseline)}
 if(activeFilter===name)activeFilter='全部';
 categoryError('');cancelCategoryDelete();renderCategoryManager();syncCategory(selected);renderPosts();updateEditorState();notify('分类已删除，文章内容保留');
}
$('category-manager-list').onclick=e=>{
 const button=e.target.closest('[data-delete-category]');if(!button||button.disabled)return;
 const name=button.dataset.deleteCategory;
 const count=data.posts.filter(post=>post.category===name).length;
 const targets=data.categories.filter(c=>c!==name);
 if(!targets.length)return;
 categoryError('');
 if(!count){deleteCategory(name,targets[0]);return}
 pendingCategoryDelete=name;categoryMigrationTarget=null;
 $('category-migration-text').textContent=`“${name}”下有 ${count} 篇文章，选择迁移分类后删除：`;
 $('category-migration-targets').innerHTML=targets.map(target=>`<button type="button" class="migration-choice" data-migration-target="${esc(target)}" aria-pressed="false">${esc(target)}</button>`).join('');
 $('confirm-category-delete').disabled=true;$('category-migration').hidden=false;$('category-migration').scrollIntoView({block:'nearest'});
};
$('category-migration-targets').onclick=e=>{
 const button=e.target.closest('[data-migration-target]');if(!button)return;
 categoryMigrationTarget=button.dataset.migrationTarget;
 document.querySelectorAll('[data-migration-target]').forEach(b=>b.setAttribute('aria-pressed',String(b===button)));
 $('confirm-category-delete').disabled=false;
};
$('confirm-category-delete').onclick=()=>deleteCategory(pendingCategoryDelete,categoryMigrationTarget);
$('cancel-category-delete').onclick=cancelCategoryDelete;
