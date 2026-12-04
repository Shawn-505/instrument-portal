const {escape:e, sorted, lineage, visible} = Demo;
const app = document.querySelector('#app');
const editor = document.querySelector('#editor');
const editorBody = editor.querySelector('.editor-body');
const config = {
  products:{title:'产品管理',group:'产品维护',icon:'▤',description:'维护仪表名称、分类与图片，通过上架和下架控制官网展示。',add:'新增产品'},
  categories:{title:'产品分类管理',group:'产品维护',icon:'▦',description:'维护官网产品栏目。停用目录会同时隐藏下级分类和其中的产品。',add:'新增分类节点'},
  messages:{title:'访客管理',group:'客户线索',icon:'▱',description:'统一查看官网留言、跟进咨询并记录处理结果。'},
  users:{title:'用户管理',group:'系统管理',icon:'♙',description:'维护账号、所属部门、角色与账号状态。',add:'新增用户'},
  roles:{title:'角色管理',group:'系统管理',icon:'◇',description:'为管理端角色分配功能权限与数据范围。',add:'新增角色'},
  menus:{title:'菜单管理',group:'系统管理',icon:'☷',description:'维护管理端目录、路由与按钮权限标识。',add:'新增菜单节点'}
};
const productStates=['草稿','已上架','已下架'];
const messageStates=['待处理','已处理','已忽略'];
const toggles=['启用','停用'];
const departments=Demo.departments;
const scopes=['全部数据','自定义数据','本部门数据','本部门及以下','仅本人数据'];
const now=()=>new Date().toLocaleString('sv-SE',{timeZone:'Asia/Shanghai'});
const statusTag=value=>'<span class="tag '+(['启用','已上架','已处理'].includes(value)?'good':['草稿','待处理'].includes(value)?'pending':'')+'">'+e(value)+'</span>';
const menuIcons={factory:'▤',flask:'◇',water:'◈',power:'ϟ',mark:'◎'};
const actionMap={create:'create',child:'create',edit:'edit',delete:'delete','bulk-delete':'delete',recycle:'delete',purge:'delete',permissions:'permissions',toggle:'toggle','bulk-disable':'toggle',password:'password',import:'import',export:'export',handle:'handle','mark-handled':'handle','bulk-handled':'handle','bulk-ignore':'handle','move-node':'edit'};
const permissionFor=(action,item)=>action==='product-state'?(item?.status==='已上架'?'unpublish':'publish'):actionMap[action];
const button=(text,action,id='',cls='button outline')=>{
  const item=id?data?.[route]?.find(row=>row.id===id):null;
  const permission=permissionFor(action,item);
  if(permission&&!allows(permission,item))return '';
  return '<button type="button" class="'+cls+'" data-act="'+action+'" data-id="'+e(id)+'">'+text+'</button>';
};
const cellButton=(text,action,id='',danger=false)=>button(text,action,id,'cell-link'+(danger?' danger':''));
const label=(text,control,cls='')=>'<label class="'+cls+'">'+text+control+'</label>';
const input=(name,value='',attrs='')=>'<input name="'+name+'" value="'+e(value)+'" '+attrs+'>';
const option=(value,text,selected)=>'<option value="'+e(value)+'"'+(value===selected?' selected':'')+'>'+e(text)+'</option>';
const select=(name,choices,value='',attrs='')=>'<select name="'+name+'" '+attrs+'>'+choices.map(item=>Array.isArray(item)?option(item[0],item[1],value):option(item,item,value)).join('')+'</select>';
const textarea=(name,value='',attrs='')=>'<textarea name="'+name+'" '+attrs+'>'+e(value)+'</textarea>';
const brand='<span class="brand"><span class="brand-mark">仪</span><span><strong>XX仪表</strong><small>MANAGEMENT</small></span></span>';
const details=rows=>'<dl class="details">'+rows.map(([label,value])=>'<dt>'+label+'</dt><dd>'+e(value||'—')+'</dd>').join('')+'</dl>';
const userCreated=item=>item.created||(['u1','u2'].includes(item.id)?'2026-11-29':'');
let data, route, pageNode, actor, activeRoles=[], filters={}, page=1, pageSize=10, rowsOnPage=[];
const cachedLists=new Map();
let showLoadError=new URLSearchParams(location.search).get('demo')==='error';
let selection=new Set(), collapsed=new Set();
let draft, draftOperation, confirmAction, draftImages=[], draggedIndex, draggedNode, notificationTimer;
const sessionKey='hengyuan-demo-session';
const initialPassword='Demo123!';
let account=sessionStorage.getItem(sessionKey);
if(account==='yes') account='admin';
let showLoginCode='H7M3';
const picker=(name,values,value)=>select(name,[['','全部'],...values],value);
const departmentPath=name=>{
  const department=departments.find(item=>item.name===name);
  return department?.parent?[department.parent,name]:[name];
};
const navHash=(path='')=>'#'+path.replace(/^\//,'');
const componentOf=node=>node?.component?.replace(/^\//,'');
const routeOf=node=>Object.hasOwn(config,componentOf(node)||'')?componentOf(node):null;
const roleNames=user=>(user?.role||'').split('、');
const isAdmin=()=>actor?.account==='admin';
const isAdminRole=role=>role.id==='r1';
const menuActive=node=>!!node&&visible(data.menus,node.id);
function inScope(role,row) {
  if(!row||role.scope==='全部数据')return true;
  const team=route==='users'?row.department:row.team;
  if(role.scope==='仅本人数据') return row.owner===actor.account;
  if(role.scope==='本部门数据')return team===actor.department;
  if(role.scope==='本部门及以下')return departmentPath(team).includes(actor.department);
  return departmentPath(team).some(name=>role.departments?.includes(name));
}
function canOpen(node) {
  return menuActive(node)&&(isAdmin()||activeRoles.some(role=>role.permissions.includes(node.id)));
}
function allows(operation,row) {
  if(!actor||!canOpen(pageNode))return false;
  const node=data.menus.find(item=>item.parent===pageNode.id&&item.type==='按钮'&&item.code===Demo.permissionCode(route,operation));
  return menuActive(node)&&(isAdmin()||activeRoles.some(role=>role.permissions.includes(pageNode.id)&&role.permissions.includes(node.id)&&inScope(role,row)));
}
function permittedRows(item) {
  return isAdmin()||activeRoles.some(role=>role.permissions.includes(pageNode.id)&&inScope(role,item));
}
function clearSession() {
  account=null; cachedLists.clear(); filters={}; page=1; pageSize=10; collapsed.clear(); selection.clear();
  sessionStorage.removeItem(sessionKey);
}
const validPassword=value=>value.length>=8&&value.length<=20&&[/[a-z]/,/[A-Z]/,/[0-9]/,/[^a-zA-Z0-9]/].filter(rule=>rule.test(value)).length>=3;
async function demoCredential(password,salt) {
  const bytes=new TextEncoder().encode(salt+':'+password);
  return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes)),byte=>byte.toString(16).padStart(2,'0')).join('');
}
function notify(message) {
  const notice=document.querySelector('#notice');
  clearTimeout(notificationTimer);
  notice.textContent=message; notice.hidden=false;
  notificationTimer=setTimeout(()=>notice.hidden=true,3200);
}
function treePicker(name,title,nodes,value='',prompt='请选择',required=false) {
  const selected=nodes.find(node=>node.id===value);
  function branch(parent) {
    const items=nodes.filter(node=>node.parent===parent);
    return items.length?'<ul>'+items.map(node=>'<li><button type="button" data-tree-value="'+e(node.id)+'" '+(node.disabled?'disabled':'')+'>'+e(node.name)+'</button>'+branch(node.id)+'</li>').join('')+'</ul>':'';
  }
  return '<div class="tree-field"><span class="label">'+title+'</span><details class="tree-picker" aria-label="'+title+'"><summary>'+e(selected?.name||prompt)+'</summary>'+
    input(name,value,'type="hidden"')+(required?'':'<button type="button" data-tree-value="">'+e(prompt)+'</button>')+branch('')+'</details></div>';
}
const deptNodes=departments.map(item=>({id:item.name,name:item.name,parent:item.parent}));
const categoryPicker=(title,value,leaf=false)=>treePicker('category',title,sorted(data.categories).map(node=>({...node,disabled:leaf&&(node.type!=='分类'||(node.id!==value&&!visible(data.categories,node.id)))})),value,leaf?'请选择':'全部',leaf);
function categoryPath(id) { return lineage(data.categories,id).map(node=>node.name).join(' / '); }
function login(message='') {
  app.innerHTML='<div class="login"><div class="login-scene">'+brand+'<h2>仪表产品与访客管理</h2><p>维护官网目录，跟进客户咨询。</p></div><div class="login-main"><form class="login-card" data-form="login"><p class="eyebrow">Prototype</p><h1>登录管理端</h1><p>使用预填的演示账号体验后台。</p>'+
  label('演示身份',select('demo-account',Demo.demoAccounts.map(([id,,,role])=>[id,role]),'admin'))+
  label('登录账号',input('account','admin','required autocomplete="username"'))+
  label('登录密码',input('password',initialPassword,'required type="password" autocomplete="current-password"'))+
  label('图形验证码','<span class="captcha-row">'+input('captcha',showLoginCode,'required maxlength="4" autocomplete="off"')+button(showLoginCode,'login-captcha','','captcha')+'</span>')+
  '<p class="editor-error" aria-live="polite">'+e(message)+'</p><button class="button">登录演示后台</button><a class="text-link" href="index.html#home">返回官网原型</a></form></div></div>';
}
function changePasswordPage() {
  app.innerHTML='<main class="login-main"><form class="login-card admin-card filters" data-form="change-password"><h1>修改初始密码</h1><p>首次登录或密码重置后，请设置 8–20 位新密码，至少包含三类字符。</p>'+
    label('新密码',input('password','','type="password" minlength="8" maxlength="20" required autocomplete="new-password"'))+
    label('再次输入新密码',input('confirm','','type="password" required autocomplete="new-password"'))+
    '<p class="editor-error" aria-live="polite"></p><div class="actions"><button class="button">保存密码</button>'+button('退出登录','logout')+'</div></form></main>';
}
function sidebar() {
  function branch(parent) {
    return sorted(data.menus.filter(node=>node.parent===parent&&menuActive(node)&&node.display!=='隐藏'&&node.type!=='按钮')).map(node=>{
      const children=branch(node.id);
      if(node.type==='目录') return children?'<details class="side-branch" open><summary class="side-group">'+e(node.name)+'</summary>'+children+'</details>':'';
      if(!canOpen(node))return children;
      return '<a class="side-link" href="'+e(navHash(node.route))+'" '+(node.id===pageNode?.id?'aria-current="page"':'')+'><span class="side-icon" aria-hidden="true">'+e(menuIcons[node.icon]||config[routeOf(node)]?.icon||'▤')+'</span>'+e(node.name)+'</a>'+children;
    }).join('');
  }
  return '<aside class="sidebar">'+brand+'<nav aria-label="后台模块">'+branch('')+'</nav></aside>';
}
function controls() {
  const field=(key,name)=>label(name,input(key,filters[key]||'','type="search"'));
  const pick=(key,name,values)=>label(name,picker(key,values,filters[key]||''));
  const dates=(title)=>label(title+'（起）',input('from',filters.from||'','type="date"'))+label(title+'（止）',input('to',filters.to||'','type="date"'));
  const controlsByRoute={
    products:()=>field('name','产品名称')+categoryPicker('所属分类',filters.category||'')+pick('status','上架状态',productStates)+dates('创建日期'),
    messages:()=>field('name','访客姓名')+field('mobile','联系电话')+field('product','咨询产品')+pick('status','处理状态',messageStates)+dates('提交日期'),
    categories:()=>field('name','分类名称')+pick('status','节点状态',toggles),
    menus:()=>field('name','菜单名称')+pick('status','菜单状态',toggles),
    users:()=>field('account','登录账号')+field('name','用户姓名')+field('mobile','手机号码')+treePicker('department','所属部门',deptNodes,filters.department||'','全部')+pick('status','账号状态',toggles)+dates('创建日期'),
    roles:()=>field('name','角色名称')+field('code','权限字符')+pick('status','角色状态',toggles)+dates('创建日期')
  };
  return '<form class="admin-card filters" data-form="filters">'+controlsByRoute[route]()+'<div class="actions"><button class="button">查询</button>'+button('重置','reset')+'</div></form>';
}
function matches(item) {
  if(filters.category && !lineage(data.categories,item.category).some(node=>node.id===filters.category)) return false;
  const date=(item.created||item.updated||'2026-11-29').slice(0,10);
  if(filters.from && date<filters.from || filters.to && date>filters.to) return false;
  return Object.entries(filters).every(([key,value])=>{
    if(!value || ['category','from','to'].includes(key)) return true;
    if(key==='department')return departmentPath(item.department).includes(value);
    if(key==='status') return item[key]===value;
    return String(item[key]||'').toLowerCase().includes(value.toLowerCase());
  });
}
function flattenTree(items,parent='',depth=0) {
  return sorted(items.filter(item=>item.parent===parent)).flatMap(item=>[
    {...item,depth,hasChildren:items.some(child=>child.parent===item.id)},
    ...(!collapsed.has(item.id) || Object.values(filters).some(Boolean)?flattenTree(items,item.id,depth+1):[])
  ]);
}
function allNodes(items,parent='',depth=0) {
  return sorted(items.filter(item=>item.parent===parent)).flatMap(item=>[{...item,depth},...allNodes(items,item.id,depth+1)]);
}
const canHaveChildren=item=>route==='categories'?item.type==='目录':item.type!=='按钮';
const isPublicProduct=item=>item.status==='已上架'&&visible(data.categories,item.category);
const productPreview=item=>'<a class="cell-link" href="index.html#product?id='+encodeURIComponent(item.id)+'">预览官网</a>';
function treeError(item,parentId) {
  const tree=data[route];
  const parent=tree.find(node=>node.id===parentId);
  if(parentId&&(!parent||!canHaveChildren(parent)))return '请选择允许包含子节点的父节点。';
  const parentPath=lineage(tree,parentId);
  if(parentPath.some(node=>node.id===item.id))return '节点不能移动到自身或自己的下级。';
  const currentPath=lineage(tree,item.id).length;
  const descendants=tree.filter(node=>lineage(tree,node.id).some(part=>part.id===item.id));
  const height=Math.max(1,...descendants.map(node=>lineage(tree,node.id).length-currentPath+1));
  if(route==='categories'&&parentPath.length+height>3)return '产品分类最多三级。';
  if(tree.some(node=>node.id!==item.id&&node.parent===parentId&&node.name===item.name))return '同一父节点下不能有重名节点。';
  if(!canHaveChildren(item)&&tree.some(node=>node.parent===item.id))return '请先移走现有子节点。';
  if(route==='categories'&&item.type==='目录'&&data.products.some(product=>product.category===item.id))return '请先迁移该节点关联的产品。';
  if(route==='menus'&&item.type==='按钮'&&parent?.type!=='菜单')return '按钮节点必须放在菜单节点下。';
  if(route==='menus'&&item.type!=='按钮'&&parent?.type==='菜单')return '菜单节点下只可添加按钮。';
  if(route==='menus'&&tree.some(node=>node.parent===item.id&&((item.type==='菜单')!==(node.type==='按钮'))))return '现有子节点类型与新节点类型不兼容，请先移动子节点。';
  return '';
}
function moveNode(id,targetId,placement) {
  if(!isTree())return;
  const tree=data[route];
  const item=tree.find(node=>node.id===id);
  const target=tree.find(node=>node.id===targetId);
  if(!item||target?.id===id||!allows('edit',item))return;
  const parent=placement==='inside'?target?.id||'':target?.parent||'';
  const problem=treeError(item,parent);
  if(problem)return notify(problem);
  const previous=item.parent;
  const siblings=sorted(tree.filter(node=>node.id!==id&&node.parent===parent));
  const position=placement==='inside'?siblings.length:siblings.findIndex(node=>node.id===targetId)+(placement==='after'?1:0);
  siblings.splice(Math.max(0,position),0,item);
  item.parent=parent;
  siblings.forEach((node,index)=>node.sort=index+1);
  if(previous!==parent) sorted(tree.filter(node=>node.parent===previous)).forEach((node,index)=>node.sort=index+1);
  collapsed.delete(parent);
  storeData('节点位置已保存。','移动节点',[id]);
}
function moveDialog(item) {
  const choices=allNodes(data[route]).filter(node=>node.id!==item.id&&!lineage(data[route],node.id).some(part=>part.id===item.id));
  draft=item;
  open('移动节点',formBody(label('目标节点',select('target',[['','顶级节点'],...choices.map(node=>[node.id,'　'.repeat(node.depth)+node.name])]))+
    label('放置位置',select('position',[['inside','作为子节点'],['before','放在目标之前'],['after','放在目标之后']],'inside')),'移动','move'));
}
const isTree=()=>route==='categories'||route==='menus';
function results() {
  if(!isTree())return (route==='roles'?sorted(data[route]):data[route]).filter(item=>permittedRows(item)&&matches(item));
  const list=flattenTree(data[route]);
  const matching=list.filter(item=>permittedRows(item)&&matches(item));
  const paths=new Set(matching.flatMap(item=>lineage(data[route],item.id).map(node=>node.id)));
  return list.filter(item=>paths.has(item.id)&&permittedRows(item));
}
function row(item) {
  const bulkPermission=allows('delete',item)||(route==='messages'&&allows('handle',item))||(route==='users'&&allows('toggle',item));
  const pickCell=bulkPermission?'<input type="checkbox" aria-label="选择 '+e(item.name)+'" data-select="'+e(item.id)+'"'+(selection.has(item.id)?' checked':'')+'>':'';
  const edit=cellButton('编辑','edit',item.id);
  const del=cellButton('删除','delete',item.id,true);
  const detail=cellButton(e(item.name),'detail',item.id);
  const actions=(...parts)=>'<div class="actions">'+parts.join('')+'</div>';
  const clip=value=>'<span class="ellipsis" title="'+e(value)+'">'+e(value||'—')+'</span>';
  if(route==='products') return [pickCell,item.image?'<button type="button" class="thumb-button" data-act="photo" data-id="'+e(item.id)+'" aria-label="放大产品主图"><img class="thumb" alt="" src="'+e(item.image)+'"></button>':'—',detail,clip(item.description),e(categoryPath(item.category)),item.images.length,e(item.sort),statusTag(item.status),e(item.updated),actions(edit,cellButton(item.status==='已上架'?'下架':'上架','product-state',item.id),item.status==='已上架'?(isPublicProduct(item)?productPreview(item):'<span class="hint">所属分类已隐藏</span>'):del)];
  if(route==='messages') return [pickCell,detail,cellButton(e(item.mobile),'copy',item.id),clip(item.company),clip(item.product),cellButton(clip(item.content),'detail',item.id),e(item.created),statusTag(item.status),actions(cellButton('查看详情','detail',item.id),item.status!=='已处理'?cellButton('标记已处理','mark-handled',item.id):'',cellButton('处理','handle',item.id),del)];
  if(route==='users') return [pickCell,cellButton(e(item.account),'detail',item.id),e(item.name),e(item.department),e(item.mobile||'—'),roleNames(item).map(name=>'<span class="tag">'+e(name)+'</span>').join(' '),statusTag(item.status),e(userCreated(item)||'—'),actions(cellButton('查看详情','detail',item.id),edit,cellButton('重置密码','password',item.id),item.account==='admin'||item.id===actor?.id?'':cellButton(item.status==='启用'?'停用':'启用','toggle',item.id)+del)];
  if(route==='roles') return [pickCell,detail,e(item.code),e(item.sort),e(item.scope),statusTag(item.status),e(item.created||'—'),actions(edit,isAdminRole(item)?'':cellButton('分配权限','permissions',item.id)+cellButton(item.status==='启用'?'停用':'启用','toggle',item.id)+del)];
  const name='<span class="tree-indent" style="margin-left:'+item.depth*19+'px">'+(item.hasChildren?cellButton(collapsed.has(item.id)?'▸':'▾','tree',item.id):'<span aria-hidden="true">　</span>')+detail+'</span>';
  return [name,e(item.type),e(item.sort),e(route==='menus'?item.route||'—':categoryPath(item.id)),...(route==='menus'?[e(item.code||'—')]:[]),statusTag(item.status),
    actions(edit,canHaveChildren(item)?cellButton('新增子节点','child',item.id):'',cellButton('移动','move-node',item.id),cellButton(item.status==='启用'?'停用':'启用','toggle',item.id),del)];
}
function table() {
  const columns={
    products:['','产品图片','产品名称','产品说明','所属分类','详情图','排序','上架状态','更新时间','操作'],
    messages:['','访客姓名','联系电话','公司名称','咨询产品','留言摘要','提交时间','处理状态','操作'],
    categories:['分类名称','节点类型','排序','官网分类路径','状态','操作'],
    menus:['菜单名称','节点类型','排序','路由','权限标识','状态','操作'],
    users:['','登录账号','用户姓名','所属部门','手机号','角色','状态','创建时间','操作'],
    roles:['','角色名称','权限字符','显示顺序','数据范围','状态','创建时间','操作']
  }[route];
  const list=results();
  const last=Math.max(1,Math.ceil(list.length/pageSize));
  page=Math.min(last,page);
  rowsOnPage=isTree()?list:list.slice((page-1)*pageSize,page*pageSize);
  const buttons=(config[route].add?button(config[route].add,'create','','button'):'')+
    (!isTree()?button('批量删除','bulk-delete'):'')+
    (route==='messages'?button('批量标记已处理','bulk-handled')+button('批量忽略','bulk-ignore')+button('导出查询结果','export'):'')+
    (route==='users'?button('批量停用','bulk-disable')+button('导入','import')+button('导出查询结果','export')+(isAdmin()?button('已删除账号','recycle'):''):'')+
    (isTree()?button('展开全部','expand-tree')+button('折叠全部','collapse-tree'):'');
  const canSelect=allows('delete')||(route==='messages'&&allows('handle'))||(route==='users'&&allows('toggle'));
  const treeHint=isTree()&&allows('edit')?'<p class="tree-hint hint">拖至节点行的上部或下部可调整顺序，拖至中部可移入该节点。</p>':'';
  return '<section class="admin-card"><div class="table-head"><h2>'+config[route].title+'列表</h2><div class="actions">'+buttons+'</div></div><div class="table-scroll"><table><thead><tr>'+
    columns.map(name=>'<th scope="col">'+(name||(canSelect?'<input type="checkbox" aria-label="选择本页全部" data-all>':''))+'</th>').join('')+'</tr></thead><tbody>'+
    (rowsOnPage.length?rowsOnPage.map(item=>'<tr'+(isTree()?' data-node="'+e(item.id)+'" '+(allows('edit',item)?'draggable="true"':''):'')+'>'+row(item).map(value=>'<td>'+value+'</td>').join('')+'</tr>').join(''):'<tr><td class="table-empty" colspan="'+columns.length+'">暂无符合条件的记录</td></tr>')+
    '</tbody></table></div>'+treeHint+'<div class="table-pages"><span>共 '+list.length+' 条</span>'+(isTree()?'':select('page-size',['10','20','50'],String(pageSize),'aria-label="每页条数"')+button('上一页','previous')+'<span>'+page+' / '+last+'</span>'+button('下一页','next',last))+'</div></section>';
}
function updateSelection() {
  document.querySelectorAll('[data-act^="bulk-"]').forEach(control=>{control.disabled=selection.size===0;});
  const all=document.querySelector('[data-all]');
  if(all){
    const selectable=[...document.querySelectorAll('[data-select]')];
    const count=selectable.filter(item=>selection.has(item.dataset.select)).length;
    all.checked=count>0&&count===selectable.length;
    all.indeterminate=count>0&&!all.checked;
  }
}
function render(loginMessage='',navigated=false) {
  data=Demo.read();
  actor=data.users.find(user=>user.account===account);
  if(!actor||actor.status!=='启用'){
    const ended=!!account; clearSession();
    login(loginMessage||(ended?'登录已失效，请重新登录。':''));
    return;
  }
  if(actor.requirePasswordChange){changePasswordPage();return;}
  activeRoles=data.roles.filter(role=>role.status==='启用'&&roleNames(actor).includes(role.name));
  const requested=location.hash;
  const previousNode=pageNode;
  const pages=data.menus.filter(node=>node.type==='菜单');
  const homePages=pages.filter(node=>canOpen(node)&&routeOf(node)&&lineage(data.menus,node.id).every(part=>part.display!=='隐藏'));
  pageNode=pages.find(node=>navHash(node.route)===requested)||(!requested||requested===navHash('/')?homePages.find(node=>node.id==='products')||homePages[0]:null);
  if(navigated&&previousNode?.id!==pageNode?.id){
    if(previousNode&&previousNode.cache!=='不缓存')cachedLists.set(previousNode.id,{filters,page,pageSize,collapsed});
    const saved=pageNode?.cache!=='不缓存'&&cachedLists.get(pageNode?.id);
    filters=saved?.filters||{}; page=saved?.page||1; pageSize=saved?.pageSize||10; collapsed=saved?.collapsed||new Set(); selection.clear();
  }
  route=routeOf(pageNode);
  const item=config[route];
  const state=!pageNode?(requested&&requested!==navHash('/')?'未找到该页面':'当前账号暂无可访问页面'):!canOpen(pageNode)?'没有权限访问该页面':!item?'组件尚未配置为原型页面':showLoadError?'数据加载失败，请重试':'';
  const retry=state?'<div class="empty"><h2>'+state+'</h2><p>可重新加载配置，或从侧栏选择可访问的页面。</p>'+button('重试','retry')+'</div>':'';
  app.innerHTML='<div class="admin-shell">'+sidebar()+'<div><header class="admin-top"><p>后台管理端'+(pageNode?' / '+e(pageNode.name):'')+'</p><div class="actions"><span class="hint">'+e(actor.name)+'</span><a class="button outline" href="index.html#home">打开官网原型</a>'+button('退出演示','logout')+'</div></header><main class="admin-content">'+(state?retry:'<h1>'+e(pageNode.name)+'</h1><p class="intro">'+item.description+'</p>'+controls()+table())+'</main></div></div>';
  updateSelection();
}
function open(title,html) {
  document.querySelector('#editor-title').textContent=title;
  editorBody.innerHTML=html;
  if(!editor.open) editor.showModal();
}
function formBody(body,saveLabel='保存',type='edit') {
  return '<form class="editor-grid" data-form="'+type+'">'+body+'<p class="editor-error" aria-live="polite"></p><div class="editor-footer">'+button('取消','close')+'<button class="button">'+saveLabel+'</button></div></form>';
}
function editItem(item={}, mode='edit') {
  draft={...item};
  draftOperation=mode==='permissions'?'permissions':route==='messages'?'handle':item.id?'edit':'create';
  const name=(title,length)=>label(title,input('name',item.name||'','required maxlength="'+length+'"'));
  const sort=label('显示排序',input('sort',item.sort||0,'type="number" min="0" required'));
  const status=label('状态',select('status',toggles,item.status||'启用'));
  const remark=label('备注',textarea('remark',item.remark||'','maxlength="200"'),'full');
  let body='';
  if(route==='products'){
    draftImages=[...(item.images||[])];
    body=name('产品名称 *',100)+categoryPicker('所属分类 *',item.category||'',true)+
    label('产品说明',textarea('description',item.description||'','maxlength="200"'),'full')+
    sort+label('上架状态',input('shown-status',item.status||'草稿','readonly'))+
    '<div class="full"><p class="label">产品主图 *</p><div id="cover-preview"></div>'+button('移除主图','remove-cover')+label('上传 JPG 或 PNG',input('cover','','type="file" accept="image/jpeg,image/png"'))+
    label('选择示例主图',select('sample-cover',[['','选择示例'],...['temperature','pressure','flow','level','control','accessories'].map((id,i)=>['assets/'+id+'.webp',['温度仪表','压力仪表','流量仪表','物位仪表','显示控制仪表','配套设备'][i]])]))+'</div>'+
    '<div class="full"><p class="label">产品详情图片</p><p class="hint">最多 20 张，可拖动或用前移、后移按钮调整顺序。</p><div id="detail-images" class="image-list"></div>'+
    '<div class="actions">'+button('添加示例详情图','image-sample')+'</div>'+label('添加 JPG 或 PNG',input('detail-files','','type="file" multiple accept="image/jpeg,image/png"'))+'</div>'+remark;
  }
  if(route==='categories'||route==='menus') {
    const parents=data[route].filter(node=>node.id!==item.id&&canHaveChildren(node)&&!lineage(data[route],node.id).some(part=>part.id===item.id));
    const menu=route==='menus';
    body=name(menu?'菜单名称 *':'分类名称 *',50)+label('父节点', select('parent',[['','顶级节点'],...parents.map(node=>[node.id,lineage(data[route],node.id).map(part=>part.name).join(' / ')])],item.parent||''))+
    label('节点类型',select('type',menu?['目录','菜单','按钮']:['目录','分类'],item.type||(menu?'菜单':'分类')))+sort+status+
    label(menu?'菜单图标':'栏目图标',select('icon',[['','默认'],['factory','工业'],['flask','化工'],['water','水滴'],['power','电力'],['mark','仪表']],item.icon||''))+
    (menu?label('路由地址',input('route',item.route||'','maxlength="200"'))+label('组件路径',input('component',item.component||'','maxlength="255"'))+
    label('权限标识',input('code',item.code||'','maxlength="100"'))+label('显示状态',select('display',['显示','隐藏'],item.display||'显示'))+
    label('页面缓存',select('cache',['缓存','不缓存'],item.cache||'缓存')):label('栏目封面图',input('cover','','type="file" accept="image/jpeg,image/png"'))+(item.cover?'<img class="preview-image" alt="栏目封面图" src="'+e(item.cover)+'">':'')+remark);
  }
  if(route==='users') {
    const protectedAdmin=item.account==='admin';
    const choices=data.roles.filter(role=>role.status==='启用'&&(protectedAdmin?isAdminRole(role):!isAdminRole(role)));
    body=label('登录账号 *',input('account',item.account||'','required minlength="4" maxlength="30" pattern="[A-Za-z0-9_]{4,30}" '+(item.id?'readonly':'')))+
    (!item.id?label('登录密码 *',input('password','','type="password" required minlength="8" maxlength="20"')):'')+
    name('用户姓名 *',30)+treePicker('department','所属部门 *',deptNodes,item.department||'', '请选择',true)+
    label('手机号码',input('mobile',item.mobile||'','type="tel" maxlength="11" pattern="1[3-9][0-9]{9}"'))+
    label('电子邮箱',input('mail',item.mail||'','type="email" maxlength="50"'))+
    label('性别',select('sex',['未知','男','女'],item.sex||'未知'))+(protectedAdmin||item.id===actor.id?label('状态',input('status',item.status,'readonly')):status)+
    '<fieldset class="checks full"><legend>绑定角色 *</legend>'+choices.map(role=>'<label class="check"><input type="checkbox" name="roles" value="'+e(role.name)+'" '+(roleNames(item).includes(role.name)?'checked':'')+(protectedAdmin?' disabled':'')+'> '+e(role.name)+'</label>').join('')+'</fieldset>'+
    label('头像',input('avatar','','type="file" accept="image/jpeg,image/png"'))+remark;
  }
  if(route==='roles'){
    body=name('角色名称 *',30)+label('权限字符 *',input('code',item.code||'','required pattern="[a-z0-9:]{2,50}"'))+
    sort+(isAdminRole(item)?label('状态',input('status',item.status,'readonly')):status)+label('数据范围',select('scope',scopes,item.scope||scopes[0],isAdminRole(item)?'disabled':''))+
    '<fieldset class="checks full" id="department-checks" '+(item.scope==='自定义数据'?'':'hidden')+'><legend>自定义部门</legend>'+departments.map(department=>'<label class="check" style="padding-left:'+(department.parent?18:0)+'px"><input type="checkbox" name="departments" value="'+e(department.name)+'" '+(item.departments?.includes(department.name)?'checked':'')+'> '+e(department.name)+'</label>').join('')+'</fieldset>'+
    '<fieldset class="checks full"><legend>功能权限</legend>'+allNodes(data.menus).map(menu=>'<label class="check" style="padding-left:'+menu.depth*18+'px"><input type="checkbox" name="permissions" data-permission value="'+e(menu.id)+'" '+(item.permissions?.includes(menu.id)?'checked':'')+(isAdminRole(item)||!allows('permissions',item)?' disabled':'')+'> '+e(menu.name)+'</label>').join('')+'</fieldset>'+remark;
  }
  if(route==='messages') body=details(messageInfo(item))+
    label('处理状态',select('status',messageStates,item.status),'full')+label('处理备注',textarea('remark',item.remark||'','maxlength="200"'),'full');
  const title=route==='messages'?'处理留言':mode==='permissions'?'分配功能权限':(item.id?'编辑':'新增')+config[route].title.replace('管理','');
  open(title,formBody(body));
  if(route==='products') renderDraftImages();
}
function renderDraftImages() {
  const cover=document.querySelector('#cover-preview');
  if(!cover)return;
  cover.innerHTML=draft.image?'<img class="preview-image" alt="主图预览" src="'+e(draft.image)+'">':'<p class="hint">请选择主图。</p>';
  document.querySelector('#detail-images').innerHTML=draftImages.map((src,i)=>'<div draggable="true" data-image-index="'+i+'"><img class="preview-image" alt="详情图 '+(i+1)+'" src="'+e(src)+'"><div class="actions">'+(i>0?cellButton('前移','image-up',i):'')+(i+1<draftImages.length?cellButton('后移','image-down',i):'')+cellButton('移除','image-remove',i,true)+'</div><label class="hint">替换<input name="replace-image" data-index="'+i+'" type="file" accept="image/jpeg,image/png"></label></div>').join('');
}
function setError(message) { editorBody.querySelector('.editor-error').textContent=message; }
function getImage(file,max=5) {
  if(!file) return Promise.resolve('');
  if(!['image/jpeg','image/png'].includes(file.type)||file.size>max*1024*1024) return Promise.reject(new Error('请选择大小不超过 '+max+'MB 的 JPG 或 PNG 图像。'));
  return new Promise((resolve,reject)=>{
    const reader=new FileReader();
    reader.onload=()=>resolve(reader.result); reader.onerror=()=>reject(new Error('无法读取文件。'));
    reader.readAsDataURL(file);
  });
}
function storeData(message,operation,targets=[]) {
  if(operation){
    data.logs.unshift({operation,module:route,targets,operator:actor?.account||'系统',at:now()});
  }
  if(!Demo.save(data)) {
    data=Demo.read();
    if(editor.open) setError('浏览器存储空间不足或不可写。可调整填写内容后重试。');
    else notify('浏览器存储不可用。');
    return false;
  }
  if(editor.open)editor.close();
  render(); notify(message);
  return true;
}
function userDetails(item) {
  const avatar=item.avatar?'<img class="user-avatar" src="'+e(item.avatar)+'" alt="">':'<span class="user-avatar" aria-hidden="true">'+e(Array.from(item.name)[0]||'用')+'</span>';
  const section=(title,fields)=>'<section class="user-detail-section"><h3>'+title+'</h3>'+details(fields)+'</section>';
  open('用户详情','<div class="user-profile">'+avatar+'<div><strong>'+e(item.name)+'</strong><p class="hint">'+e(item.account)+'</p></div>'+statusTag(item.status)+'</div>'+
    section('基本信息',[['用户编号',item.id],['登录账号',item.account],['用户姓名',item.name],['性别',item.sex||'未知'],['手机号码',item.mobile],['电子邮箱',item.mail],['备注',item.remark]])+
    section('账号信息',[['所属部门',item.department],['绑定角色',item.role],['账号状态',item.status],['创建时间',userCreated(item)],['更新时间',item.updated]])+
    section('最后登录情况',[['最后登录时间',item.lastLogin||'暂无登录记录']])+
    '<div class="editor-footer">'+button('关闭','close')+button('编辑用户','edit',item.id,'button')+'</div>');
}
function messageInfo(item) {
  return [['留言编号',item.id],['访客姓名',item.name],['联系电话',item.mobile],['公司名称',item.company],['咨询产品',item.product],['来源页面',item.source],['提交 IP',item.submitIp],['提交时间',item.created],['留言内容',item.content]];
}
function messageDetails(item) {
  open('留言详情','<h3>提交信息</h3>'+details(messageInfo(item))+'<h3>处理情况</h3>'+
    details([['处理状态',item.status],['处理备注',item.remark],['处理人',item.handledBy],['处理时间',item.handledAt]])+
    '<div class="editor-footer">'+button('关闭','close')+button('处理留言','handle',item.id,'button')+'</div>');
}
function detailItem(item) {
  if(route==='users') return userDetails(item);
  if(route==='messages') return messageDetails(item);
  if(route==='products') return open(item.name,'<p class="hint">产品图片</p>'+(item.image?'<img class="dialog-photo" src="'+e(item.image)+'" alt="">':'')+details([['产品名称',item.name],['产品说明',item.description],['所属分类',categoryPath(item.category)],['详情图片',String(item.images.length)+' 张'],['上架状态',item.status],['上架时间',item.publishedAt],['下架时间',item.unpublishedAt],['显示排序',String(item.sort)],['备注',item.remark],['创建时间',item.created],['更新时间',item.updated]])+(isPublicProduct(item)?productPreview(item):''));
  const fields=route==='roles'?[['角色名称',item.name],['权限字符',item.code],['显示顺序',String(item.sort)],['数据范围',item.scope],['指定部门',item.departments?.join('、')],['状态',item.status],['创建时间',item.created],['备注',item.remark],['权限节点',allNodes(data.menus).filter(node=>item.permissions?.includes(node.id)).map(node=>node.name+'（'+(node.code||node.type)+'）').join('、')],['关联用户',data.users.filter(user=>roleNames(user).includes(item.name)).map(user=>user.name+'（'+user.account+'）').join('、')]]:
    [['节点名称',item.name],['类型',item.type],['状态',item.status],['节点路径',lineage(data[route],item.id).map(node=>node.name).join(' / ')]];
  open(item.name,details(fields)+(route==='roles'&&isAdminRole(item)?'':button(route==='roles'?'分配权限':'编辑',route==='roles'?'permissions':'edit',item.id,'button')));
}
function ask(title,copy,action) {
  confirmAction=action;
  open(title,formBody('<p class="full">'+e(copy)+'</p>','确认','confirm'));
}
function deleteItems(ids) {
  const list=data[route].filter(item=>ids.includes(item.id));
  if(!list.length||list.some(item=>!allows('delete',item)))return notify('所选记录包含无权删除的项目。');
  if(route==='products' && list.some(item=>item.status==='已上架')) return notify('已上架产品需要先下架。');
  if(route==='users' && list.some(item=>item.account==='admin'||item.id===actor.id)) return notify('不能删除内置管理员或当前账号。');
  if(route==='roles' && list.some(item=>isAdminRole(item)||data.users.some(user=>roleNames(user).includes(item.name)))) return notify('超级管理员角色或已绑定角色不可删除。');
  if(isTree() && list.some(item=>data[route].some(node=>node.parent===item.id)||route==='categories'&&data.products.some(product=>product.category===item.id))) return notify('请先处理子节点或关联产品。');
  ask('确认删除','将删除 '+list.length+' 条选中记录。',()=>{
    if(route==='users'){
      data.deletedAccounts.push(...list.map(item=>item.account));
      data.deletedUsers.push(...list.map(item=>({...item,deletedAt:now()})));
    }
    if(route==='menus')data.roles.forEach(role=>role.permissions=role.permissions.filter(id=>!ids.includes(id)));
    data[route]=data[route].filter(item=>!ids.includes(item.id));
    selection.clear(); storeData('已删除。','删除',ids);
  });
}
function download(file,rows) {
  const csv=rows.map(row=>row.map(value=>{
    const text=String(value??'');
    return '"'+(/^[=+@-]/.test(text)?"'":'')+text.replace(/"/g,'""')+'"';
  }).join(',')).join('\r\n');
  const href=URL.createObjectURL(new Blob(['\ufeff',csv],{type:'text/csv;charset=utf-8'}));
  const a=document.createElement('a'); a.href=href; a.download=file; a.click();
  setTimeout(()=>URL.revokeObjectURL(href),1000);
}
function exportRows() {
  const rows=results().filter(item=>allows('export',item));
  if(route==='messages') download('访客留言-演示.csv',[['访客姓名','联系电话','公司','咨询产品','留言内容','处理状态','提交时间','提交IP','来源页面','处理人','处理时间','处理备注'],...rows.map(row=>[row.name,row.mobile,row.company,row.product,row.content,row.status,row.created,row.submitIp,row.source,row.handledBy,row.handledAt,row.remark])]);
  if(route==='users') download('用户列表-演示.csv',[['登录账号','用户姓名','所属部门','手机号','角色','状态','创建时间'],...rows.map(row=>[row.account,row.name,row.department,row.mobile,row.role,row.status,row.created])]);
  storeData('已导出查询结果。','导出',rows.map(row=>row.id));
}
function switchProduct(item) {
  const next=item.status==='已上架'?'已下架':'已上架';
  const category=data.categories.find(node=>node.id===item.category);
  const missing=[!item.name&&'产品名称',!item.image&&'产品主图',(!category||category.type!=='分类'||!visible(data.categories,item.category))&&'有效且启用的所属分类'].filter(Boolean);
  if(next==='已上架'&&missing.length) return notify('上架前请补齐：'+missing.join('、')+'。');
  ask(next==='已上架'?'确认上架':'确认下架',next==='已上架'?'“'+item.name+'”将出现在官网。':'“'+item.name+'”将从官网撤下。',()=>{
    const prior=item.status;
    item.status=next; item.updated=now();
    item[next==='已上架'?'publishedAt':'unpublishedAt']=item.updated;
    storeData('产品'+next+'。',prior+' → '+next,[item.id]);
  });
}
async function saveEditor(form) {
  if(!allows(draftOperation,draft.id?draft:null))return setError('当前账号无权执行此操作。');
  const formData=new FormData(form);
  const values=Object.fromEntries([...formData].filter(([,value])=>typeof value==='string').map(([key,value])=>[key,value.trim()]));
  const id=draft.id||Demo.uid(route);
  const duplicate=(key,val)=>data[route].some(item=>item.id!==id&&item[key]===val);
  let item={...draft,...values,id,created:draft.created||now(),owner:draft.owner||actor.account,team:draft.team||actor.department};
  if(route==='products'){
    const category=data.categories.find(node=>node.id===values.category);
    if((values.name||'').length<2||!draft.image||category?.type!=='分类') return setError('请填写至少 2 个字符的名称，并选择有效分类和产品主图。');
    if(values.category!==draft.category&&!visible(data.categories,values.category))return setError('请选择启用的产品分类。');
    if((values.name!==draft.name||values.category!==draft.category)&&data.products.some(product=>product.id!==id&&product.category===values.category&&product.name===values.name)&&!window.confirm('该分类下已有同名产品，仍要保存吗？'))return;
    item={...item,image:draft.image,images:draftImages,status:draft.status||'草稿',updated:now()};
    delete item['shown-status']; delete item['sample-cover'];
  }
  if(route==='categories'||route==='menus'){
    if(!values.name)return setError('请输入节点名称。');
    const problem=treeError(item,values.parent);
    if(problem)return setError(problem);
    if(route==='categories'){
      const file=formData.get('cover');
      if(file?.size) item.cover=await getImage(file);
    } else {
      if(values.type==='按钮'&&!values.code) return setError('按钮节点需要权限标识。');
      if(values.code&&!/^[a-z0-9]+(?::[a-z0-9-]+)+$/.test(values.code))return setError('请输入合法的权限标识，例如 system:user:add。');
      if(values.type!=='按钮'&&!/^\/[a-z0-9_-]+(?:\/[a-z0-9_-]+)*$/i.test(values.route))return setError('目录和菜单需要填写以 / 开头的合法路由。');
      if(values.type==='菜单'&&!values.component) return setError('菜单节点需要填写组件路径。');
      if(values.route&&values.type!=='按钮'&&duplicate('route',values.route))return setError('该路由地址已存在。');
      if(values.code&&duplicate('code',values.code)) return setError('该权限标识已存在。');
      if(values.type!=='菜单') item.component='';
      if(values.type==='按钮') item.route='';
    }
  }
  if(route==='roles'){
    if(values.name.length<2||duplicate('name',values.name)||duplicate('code',values.code)) return setError('角色名称至少 2 个字符，名称和权限字符均需唯一。');
    item.permissions=formData.getAll('permissions').filter(id=>data.menus.some(node=>node.id===id));
    item.departments=item.scope==='自定义数据'?formData.getAll('departments'):[];
    if(isAdminRole(draft)) Object.assign(item,{name:draft.name,code:draft.code,status:draft.status,scope:draft.scope,permissions:draft.permissions,departments:[]});
    else if(!allows('permissions',draft.id?draft:null)&&draftOperation!=='create') item.permissions=draft.permissions||[];
    if(item.scope==='自定义数据'&&!item.departments.length) return setError('请选择自定义数据范围对应的部门。');
    if(draftOperation==='permissions'&&!allows('edit',draft)) item={...draft,permissions:item.permissions};
    if(draft.name && draft.name!==item.name) data.users.forEach(user=>user.role=user.role.split('、').map(role=>role===draft.name?item.name:role).join('、'));
  }
  if(route==='users'){
    const roles=draft.account==='admin'?[draft.role]:formData.getAll('roles');
    if(values.name.length<2||!departments.some(department=>department.name===values.department)||!roles.length) return setError('请输入有效姓名，选择所属部门及至少一个启用角色。');
    if(duplicate('account',values.account)||data.deletedAccounts.includes(values.account))return setError('该账号已存在或被已删除账号占用。');
    if(!draft.id){
      if(!validPassword(String(formData.get('password')||'')))return setError('密码需为 8–20 位，并至少包含大写字母、小写字母、数字、特殊符号中的三类。');
      item.credential=await demoCredential(formData.get('password'),id);
    }
    if(draft.account==='admin'||draft.id===actor.id)item.status=draft.status;
    delete item.password; delete item.roles;
    item.role=roles.join('、');
    item.created=userCreated(draft)||item.created;
    item.updated=now();
    const file=formData.get('avatar');
    if(file?.size)item.avatar=await getImage(file,2);
  }
  if(route==='messages'){
    item={...draft,status:values.status,remark:values.remark};
    if(values.status!==draft.status){item.handledBy=actor.name;item.handledAt=now();}
  }
  data[route]=draft.id?data[route].map(row=>row.id===id?item:row):[item,...data[route]];
  storeData('已保存。',draftOperation==='permissions'?'分配权限':draft.id?'编辑':'新增',[id]);
}
async function authenticate(user,password) {
  if(!user||user.status!=='启用')return false;
  return user.credential?await demoCredential(password,user.id)===user.credential:password===initialPassword;
}
document.addEventListener('submit',async event=>{
  const form=event.target;
  const type=form.dataset.form;
  if(!type)return;
  event.preventDefault();
  const values=Object.fromEntries(new FormData(form));
  if(type==='login'){
    const latest=Demo.read();
    const user=latest.users.find(item=>item.account===values.account.trim());
    if(values.captcha.toUpperCase()!==showLoginCode||!await authenticate(user,values.password)){
      form.querySelector('.editor-error').textContent='请检查账号、密码或验证码，停用账号无法登录。';
      return;
    }
    user.lastLogin=now();
    Demo.save(latest);
    account=user.account; sessionStorage.setItem(sessionKey,account);
    render();
    if(!user.requirePasswordChange&&(!pageNode||!canOpen(pageNode)))location.hash=navHash('/');
    return;
  }
  if(type==='change-password'){
    const error=form.querySelector('.editor-error');
    if(values.password!==values.confirm||!validPassword(values.password)||values.password===initialPassword){
      error.textContent='两次密码须一致，新密码不得与初始密码相同，并须满足复杂度要求。';
      return;
    }
    const latest=Demo.read();
    const user=latest.users.find(item=>item.account===account&&item.status==='启用');
    if(!user){render();return;}
    user.credential=await demoCredential(values.password,user.id);
    user.requirePasswordChange=false; user.updated=now();
    if(!Demo.save(latest)){error.textContent='本地保存失败，请重试。';return;}
    location.hash=navHash('/');
    render();
    return;
  }
  if(!actor||actor.requirePasswordChange||!route||!canOpen(pageNode))return;
  if(type==='filters'){
    filters=Object.fromEntries(Object.entries(values).map(([key,value])=>[key,value.trim()]));
    page=1; selection.clear(); render();
  }
  if(type==='confirm')confirmAction?.();
  if(type==='move')moveNode(draft.id,values.target,values.target?values.position:'inside');
  if(type==='edit'){
    const submitButton=form.querySelector('button:not([type])');
    submitButton.disabled=true;
    try { await saveEditor(form); } catch(error) { setError(error.message); }
    finally { submitButton.disabled=false; }
  }
  if(type==='import'){
    if(!allows('import'))return setError('当前账号无权导入用户。');
    const file=values.csv;
    if(!file?.size)return setError('请选择用户导入模板 CSV。');
    const lines=(await file.text()).trim().split(/\r?\n/);
    const batch=[];
    for(const line of lines.slice(1)){
      if(!line.trim()) continue;
      const [account,name,department,role]=line.split(',').map(value=>value.trim().replace(/^"|"$/g,''));
      if(!/^[a-zA-Z0-9_]{4,30}$/.test(account)||!name||!departments.some(item=>item.name===department)||!data.roles.some(item=>item.name===role&&item.status==='启用'&&!isAdminRole(item))||data.deletedAccounts.includes(account)||
      [...data.users,...batch].some(item=>item.account===account)) return setError('存在无效或重复的账号，请核对模板格式、部门和角色。');
      batch.push({id:Demo.uid('user'),account,name,department,role,status:'启用',created:now(),owner:actor.account,team:department,requirePasswordChange:true});
    }
    if(!batch.length)return setError('CSV 中没有用户记录。');
    data.users=[...batch,...data.users]; storeData('已导入 '+batch.length+' 条演示记录。','导入',batch.map(item=>item.id));
  }
});
document.addEventListener('click',event=>{
  const picked=event.target.closest('[data-tree-value]');
  if(picked){
    const control=picked.closest('.tree-picker');
    control.querySelector('input').value=picked.dataset.treeValue;
    control.querySelector('summary').textContent=picked.textContent;
    control.open=false;
    control.querySelector('summary').focus();
    return;
  }
  const button=event.target.closest('[data-act]');
  if(!button)return;
  const {act,id}=button.dataset;
  const item=data?.[route]?.find(row=>row.id===id);
  if(act==='close'){editor.close();return;}
  if(act==='logout'){clearSession(); if(editor.open)editor.close(); render();return;}
  if(act==='retry'){showLoadError=false;render();return;}
  if(act==='login-captcha'){showLoginCode=Math.random().toString(36).slice(2,6).toUpperCase(); button.textContent=showLoginCode; button.closest('form').elements.captcha.value='';return;}
  if(!actor||actor.requirePasswordChange||!route||!canOpen(pageNode))return;
  if(item&&!permittedRows(item))return notify('当前账号无权访问该记录。');
  const operation=permissionFor(act,item);
  if(operation&&!allows(operation,item))return notify('当前账号无权执行此操作。');
  if(act==='reset'){filters={}; page=1; selection.clear(); render();}
  if(act==='previous'&&page>1){page--; render();}
  if(act==='next'&&page<Number(id)){page++; render();}
  if(act==='create')editItem();
  if(act==='edit'||act==='handle'||act==='permissions')editItem(item,act);
  if(act==='child'&&canHaveChildren(item))editItem({parent:id,type:route==='menus'&&item.type==='菜单'?'按钮':undefined});
  if(act==='move-node')moveDialog(item);
  if(act==='detail')detailItem(item);
  if(act==='photo'&&item?.image)open('产品图片','<img class="dialog-photo" src="'+e(item.image)+'" alt="'+e(item.name)+'">');
  if(act==='export')exportRows();
  if(act==='recycle'&&isAdmin()){
    open('已删除账号',data.deletedAccounts.length?data.deletedAccounts.map(name=>{
      const record=data.deletedUsers.find(user=>user.account===name);
      return '<div class="recycle-row"><strong>'+e(name)+'</strong><span class="hint">'+e(record?.deletedAt||'')+'</span>'+button('彻底清除','purge',name)+'</div>';
    }).join(''):'<p>暂无已删除账号。</p>');
  }
  if(act==='purge'&&isAdmin()&&data.deletedAccounts.includes(id)){
    ask('确认彻底清除','清除后可再次使用该登录账号。',()=>{
      data.deletedAccounts=data.deletedAccounts.filter(name=>name!==id);
      data.deletedUsers=data.deletedUsers.filter(user=>user.account!==id);
      storeData('已彻底清除账号。','清除账号',[id]);
    });
  }
  if(act==='copy'){
    if(navigator.clipboard)navigator.clipboard.writeText(item.mobile).then(()=>notify('已复制联系电话。'),()=>open('复制联系电话',details([['联系电话',item.mobile]])));
    else open('复制联系电话',details([['联系电话',item.mobile]]));
  }
  if(act==='product-state')switchProduct(item);
  if(act==='delete')deleteItems([id]);
  if(act==='bulk-delete')deleteItems([...selection]);
  if(act==='mark-handled'||act==='bulk-handled'||act==='bulk-ignore'){
    const ids=act==='mark-handled'?[id]:[...selection];
    const records=data.messages.filter(message=>ids.includes(message.id));
    if(!records.length||records.some(record=>!allows('handle',record)))return notify('所选记录包含无权处理的留言。');
    const next=act==='bulk-ignore'?'已忽略':'已处理';
    ask('确认更新留言状态','将 '+ids.length+' 条留言标记为'+next+'。',()=>{
      records.filter(message=>message.status!==next).forEach(message=>Object.assign(message,{status:next,handledAt:now(),handledBy:actor.name}));
      selection.clear(); storeData('已更新处理状态。','留言标记为'+next,ids);
    });
  }
  if(act==='toggle'||act==='bulk-disable'){
    const ids=act==='bulk-disable'?[...selection]:[id];
    const status=act==='bulk-disable'||item.status==='启用'?'停用':'启用';
    const records=data[route].filter(row=>ids.includes(row.id));
    if(!records.length||records.some(record=>!allows('toggle',record)))return notify('所选记录包含无权更新的项目。');
    if(route==='users'&&records.some(record=>record.account==='admin'||record.id===actor.id)) return notify('内置管理员或当前账号不可停用。');
    if(route==='roles'&&records.some(isAdminRole))return notify('超级管理员角色不可停用。');
    ask('确认'+status,'将'+status+' '+ids.length+' 条记录。',()=>{
      records.forEach(row=>{
        row.status=status;
        if(route==='users') row.updated=now();
      });
      selection.clear(); storeData('状态已更新。',status,ids);
    });
  }
  if(act==='tree') { if(collapsed.has(id))collapsed.delete(id); else collapsed.add(id); render(); }
  if(act==='expand-tree'){collapsed.clear(); render();}
  if(act==='collapse-tree'){collapsed=new Set(data[route].filter(row=>row.parent).map(row=>row.parent)); render();}
  if(act==='password')ask('确认重置密码','重置为演示初始密码，用户下次登录时须修改。',()=>{
    delete item.credential;
    item.requirePasswordChange=true; item.updated=now();
    if(item.account===account)clearSession();
    storeData('已重置为演示初始密码。','重置密码',[id]);
  });
  if(act==='import')open('导入用户',formBody('<div class="full"><p>上传包含账号、姓名、部门和角色的模板 CSV。</p>'+button('下载导入模板','template')+'</div>'+label('上传文件',input('csv','','type="file" accept=".csv" required'),'full'),'导入','import'));
  if(act==='template')download('用户导入模板.csv',[['登录账号','用户姓名','所属部门','角色'],['editor01','演示编辑','运营部','客服专员']]);
  if(act==='remove-cover'){
    draft.image='';
    editor.querySelector('[name="cover"]').value='';
    editor.querySelector('[name="sample-cover"]').value='';
    renderDraftImages();
  }
  if(act==='image-sample'){
    if(draftImages.length>=20)return setError('最多可添加 20 张详情图片。');
    draftImages.push(draft.image||'assets/plant.webp'); renderDraftImages();
  }
  if(act==='image-up'||act==='image-down'||act==='image-remove'){
    const index=Number(id);
    if(act==='image-remove')draftImages.splice(index,1);
    else{
      const next=index+(act==='image-up'?-1:1);
      [draftImages[index],draftImages[next]]=[draftImages[next],draftImages[index]];
    }
    renderDraftImages();
  }
});
document.addEventListener('change',async event=>{
  const target=event.target;
  if(target.name==='demo-account'){
    target.form.elements.account.value=target.value;
    target.form.elements.password.value=initialPassword;
    return;
  }
  if(target.matches('[data-select]')){
    if(target.checked)selection.add(target.dataset.select);
    else selection.delete(target.dataset.select);
    updateSelection();
  }
  if(target.matches('[data-all]')){
    document.querySelectorAll('[data-select]').forEach(checkbox=>{
      if(target.checked)selection.add(checkbox.dataset.select);
      else selection.delete(checkbox.dataset.select);
      checkbox.checked=target.checked;
    });
    updateSelection();
  }
  if(target.name==='page-size'){page=1;pageSize=Number(target.value);render();}
  if(target.name==='scope') document.querySelector('#department-checks').hidden=target.value!=='自定义数据';
  if(target.matches('[data-permission]')){
    editor.querySelectorAll('[data-permission]').forEach(child=>{
      if(lineage(data.menus,child.value).slice(0,-1).some(node=>node.id===target.value))child.checked=target.checked;
    });
  }
  if(route!=='products'||!editor.open)return;
  try {
    if(target.name==='sample-cover'&&target.value){draft.image=target.value; renderDraftImages();}
    if(target.name==='cover'&&target.files.length){draft.image=await getImage(target.files[0]); renderDraftImages();}
    if(target.name==='replace-image'&&target.files.length){draftImages[Number(target.dataset.index)]=await getImage(target.files[0]);renderDraftImages();}
    if(target.name==='detail-files'){
      if(draftImages.length+target.files.length>20)return setError('详情图片总数不能超过 20 张。');
      draftImages.push(...await Promise.all([...target.files].map(file=>getImage(file))));
      target.value='';renderDraftImages();
    }
  } catch(error){setError(error.message);}
});
document.addEventListener('dragstart',event=>{
  const tile=event.target.closest('[data-image-index]');
  if(tile){draggedIndex=Number(tile.dataset.imageIndex);event.dataTransfer.setData('text/plain',tile.dataset.imageIndex);}
  const treeRow=event.target.closest('tr[data-node][draggable]');
  if(treeRow){draggedNode=treeRow.dataset.node;event.dataTransfer.setData('text/plain',draggedNode);}
});
const dropPosition=(event,row)=>{
  const bounds=row.getBoundingClientRect();
  const fraction=(event.clientY-bounds.top)/bounds.height;
  return fraction<.29?'before':fraction>.71?'after':'inside';
};
document.addEventListener('dragover',event=>{
  if(event.target.closest('[data-image-index]'))event.preventDefault();
  const row=event.target.closest('tr[data-node]');
  if(!row||!draggedNode)return;
  event.preventDefault();
  document.querySelector('tr[data-drop]')?.removeAttribute('data-drop');
  row.dataset.drop=dropPosition(event,row);
});
document.addEventListener('drop',event=>{
  const row=event.target.closest('tr[data-node]');
  if(row&&draggedNode){
    event.preventDefault(); row.removeAttribute('data-drop');
    moveNode(draggedNode,row.dataset.node,dropPosition(event,row));
    draggedNode=undefined;
    return;
  }
  const tile=event.target.closest('[data-image-index]');
  if(!tile||!Number.isInteger(draggedIndex))return;
  event.preventDefault();
  draftImages.splice(Number(tile.dataset.imageIndex),0,...draftImages.splice(draggedIndex,1));
  draggedIndex=undefined;renderDraftImages();
});
document.addEventListener('dragend',()=>{
  draggedNode=undefined; draggedIndex=undefined;
  document.querySelector('tr[data-drop]')?.removeAttribute('data-drop');
});
window.addEventListener('hashchange',()=>{
  if(editor.open)editor.close();
  render('',true);
});
window.addEventListener('storage',()=>{
  if(editor.open){
    editor.close();
    notify('演示数据已在其他页面更新，请重新打开操作。');
  }
  render();
});
render();
