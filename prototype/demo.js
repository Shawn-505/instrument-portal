const Demo = (() => {
  const key = 'hengyuan-prototype-v1';
  const roots = [
    ['temperature','温度仪表','热电阻','热电偶'],
    ['pressure','压力仪表','机械压力表','压力变送器'],
    ['flow','流量仪表','电磁流量计','涡街流量计'],
    ['level','物位仪表','雷达物位计','浮球液位计'],
    ['control','显示控制仪表','显示调节仪','巡检仪'],
    ['accessories','仪表配套设备','仪表阀组','安装配件']
  ];
  const categories = roots.flatMap(([id,name,a,b], i) => [
    {id,name,parent:'',type:'目录',status:'启用',sort:(i+1)*10},
    {id:id+'-a',name:a,parent:id,type:'分类',status:'启用',sort:10},
    {id:id+'-b',name:b,parent:id,type:'分类',status:'启用',sort:20}
  ]);
  const names = [
    ['装配式铂热电阻','防爆热电阻','铠装热电偶','高温热电偶'],
    ['不锈钢耐震压力表','隔膜压力表','智能压力变送器','差压变送器'],
    ['分体式电磁流量计','一体式电磁流量计','法兰式涡街流量计','插入式涡街流量计'],
    ['高频雷达物位计','紧凑型雷达液位计','浮球液位开关','浮球液位变送器'],
    ['数字显示调节仪','多功能温控仪','多通道巡检仪','温度巡检记录仪'],
    ['三阀组','五阀组','仪表安装支架','不锈钢接头']
  ];
  const descriptions = ['面向工业现场温度测量与过程监控。','适用于工业管路压力监测与工况检查。','用于工艺管线中的流量测量。','面向储罐及过程容器的物位监测。','用于过程信号显示、记录与调节。','适用于仪表连接、隔离与现场安装。'];
  const products = roots.flatMap(([id], i) => names[i].map((name,j) => ({
    id:id+'-'+(j+1), name, category:id+(j<2?'-a':'-b'), image:'assets/'+id+'.webp',
    images:j===3?[]:['assets/'+id+'-detail.webp'], description:descriptions[i], status:'已上架', sort:(j+1)*10,
    created:'2026-11-29 09:00:00', updated:'2026-11-29 09:00:00', publishedAt:'2026-11-29 09:00:00'
  })));
  const departments = [
    {name:'运营部',parent:''},{name:'内容组',parent:'运营部'},
    {name:'销售部',parent:''},{name:'客服组',parent:'销售部'},{name:'技术部',parent:''}
  ];
  const operations = {
    users:{create:'新增用户',edit:'编辑用户',delete:'删除用户',password:'重置密码',toggle:'启停用户',import:'导入用户',export:'导出用户'},
    roles:{create:'新增角色',edit:'编辑角色',delete:'删除角色',permissions:'分配权限',toggle:'启停角色'},
    menus:{create:'新增菜单',edit:'编辑菜单',delete:'删除菜单',toggle:'启停菜单'},
    categories:{create:'新增分类',edit:'编辑分类',delete:'删除分类',toggle:'启停分类'},
    products:{create:'新增产品',edit:'编辑产品',delete:'删除产品',publish:'上架产品',unpublish:'下架产品'},
    messages:{handle:'处理留言',delete:'删除留言',export:'导出留言'}
  };
  const permissionPrefixes={users:'system:user',roles:'system:role',menus:'system:menu',categories:'portal:category',products:'portal:product',messages:'portal:message'};
  const permissionCode=(module,action)=>permissionPrefixes[module]+':'+({create:'add',delete:'remove'}[action]||action);
  const page = (id,name,parent,sort) => ({id,name,parent,type:'菜单',status:'启用',sort,route:'/'+id,component:id,code:permissionCode(id,'list')});
  const menuSeed = [
    {id:'system',name:'系统管理',parent:'',type:'目录',route:'/system',sort:10,status:'启用'},
    page('users','用户管理','system',10),page('roles','角色管理','system',20),page('menus','菜单管理','system',30),
    {id:'catalog',name:'产品管理',parent:'',type:'目录',route:'/catalog',sort:20,status:'启用'},
    page('categories','产品分类管理','catalog',10),page('products','产品管理','catalog',20),
    page('messages','访客管理','',30),
    ...Object.entries(operations).flatMap(([parent,actions])=>Object.entries(actions).map(([action,name],i)=>({
      id:parent+'-'+action,parent,name,type:'按钮',status:'启用',code:permissionCode(parent,action),sort:(i+1)*10
    })))
  ];
  const demoAccounts = [
    ['admin','演示管理员','运营部','超级管理员'],
    ['operator','演示运营','运营部','运营管理员'],
    ['editor','演示编辑','内容组','内容编辑'],
    ['service','演示客服','客服组','客服专员'],
    ['viewer','演示只读用户','技术部','只读访客']
  ];
  const roleSeed = [
    {id:'r1',name:'超级管理员',code:'admin',scope:'全部数据',permissions:menuSeed.map(node=>node.id)},
    {id:'r2',name:'客服专员',code:'service',scope:'全部数据',permissions:['messages','messages-handle','messages-delete','messages-export']},
    {id:'r3',name:'运营管理员',code:'operator',scope:'全部数据',permissions:menuSeed.filter(node=>['categories','products'].includes(node.id)||['categories','products'].includes(node.parent)).map(node=>node.id)},
    {id:'r4',name:'内容编辑',code:'editor',scope:'全部数据',permissions:['products','products-edit']},
    {id:'r5',name:'只读访客',code:'viewer',scope:'全部数据',permissions:menuSeed.filter(node=>node.type==='菜单').map(node=>node.id)}
  ].map((role,index)=>({...role,sort:(index+1)*10,status:'启用'}));
  const seed = {
    categories, products:[
      {id:'draft-pressure',name:'扩散硅压力变送器',category:'pressure-b',image:'assets/pressure.webp',images:[],description:'面向工业管路的压力测量与信号输出。',status:'草稿',sort:50,created:'2026-11-29',updated:'2026-11-29'},
      ...products
    ],
    messages:[
      {id:'demo-1',name:'示例访客',mobile:'13800000000',company:'演示工程公司',product:'分体式电磁流量计',content:'希望了解电磁流量计在水处理管线中的安装要求。',source:'产品详情',created:'2026-11-29 09:30',status:'待处理',remark:''},
      {id:'demo-2',name:'示例客户',mobile:'021-00000000',company:'',product:'不锈钢耐震压力表',content:'请提供耐震压力表的选型和安装资料。',source:'联系我们',created:'2026-11-28 14:20',status:'已处理',remark:'模拟已回访。'}
    ],
    users:[
      {id:'u1',account:'admin',name:'演示管理员',department:'运营部',role:'超级管理员',status:'启用',mobile:'',mail:'admin@example.com',sex:'未知',remark:'用于评审管理端流程。',created:'2026-11-29 09:00:00',updated:'2026-11-29 09:00:00'},
      {id:'u2',account:'service',name:'演示客服',department:'销售部',role:'客服专员',status:'启用',mobile:'',mail:'service@example.com',sex:'未知',created:'2026-11-29 09:30:00',updated:'2026-11-29 09:30:00'}
    ],
    roles:roleSeed,
    menus:menuSeed
  };
  let memory;
  const clone = value => JSON.parse(JSON.stringify(value));
  const initialTime='2026-11-29 09:00:00';
  const fullTime=value=>String(value).replace(/^(\d{4}-\d{2}-\d{2})$/,'$1 00:00:00').replace(/^(\d{4}-\d{2}-\d{2} \d\d:\d\d)$/,'$1:00');
  function upgrade(data) {
    if(data.version===2){data.deletedUsers||=[];return data;}
    const oldMenus=new Map(data.menus.map(node=>[node.id,node]));
    const restoredMenus=menuSeed.map(node=>{
      const old=oldMenus.get(node.id);
      return old ? {...old,...node,name:old.id==='catalog'&&old.name==='产品维护'?node.name:old.name,status:old.status,sort:old.sort} : node;
    });
    const legacyButtons=['product-create','product-edit','product-publish','message-handle','message-export'];
    data.menus=[...restoredMenus,...data.menus.filter(node=>!restoredMenus.some(item=>item.id===node.id)&&!legacyButtons.includes(node.id))];
    data.roles=[...roleSeed.map(role=>{
      const old=data.roles.find(item=>item.id===role.id);
      return {...old,...role};
    }),...data.roles.filter(role=>!roleSeed.some(item=>item.id===role.id))];
    for(const role of data.roles) {
      role.permissions=(role.permissions||[]).flatMap(id=>({
        'product-create':['products-create'],'product-edit':['products-edit'],'product-publish':['products-publish','products-unpublish'],
        'message-handle':['messages-handle'],'message-export':['messages-export']
      })[id]||[id]);
    }
    demoAccounts.forEach(([account,name,department,role],index)=>{
      const old=data.users.find(item=>item.account===account);
      if(old) {
        if(account==='admin') Object.assign(old,{role:'超级管理员',status:'启用'});
        if(account==='service'&&old.department==='销售部') old.department=department;
      } else data.users.push({id:'demo-user-'+index,account,name,department,role,status:'启用'});
    });
    for(const kind of ['menus','roles','users','categories','products','messages']){
      for(const row of data[kind]){
        row.created=fullTime(row.created||initialTime);
        if(row.updated)row.updated=fullTime(row.updated);
        row.owner||='admin';
        row.team||=row.department||(kind==='messages'?'客服组':'运营部');
      }
    }
    data.messages.forEach((item,i)=>{
      item.submitIp||='192.0.2.'+(10+i)+'（演示）';
      if(item.id==='demo-2'&&item.status==='已处理'){
        item.handledBy||='演示客服';
        item.handledAt||='2026-11-28 14:45:00';
      }
    });
    Object.assign(data,{version:2,logs:[],deletedAccounts:[],deletedUsers:[]});
    return data;
  }
  function read() {
    try { return upgrade(JSON.parse(localStorage.getItem(key)) || clone(seed)); }
    catch { return memory || upgrade(clone(seed)); }
  }
  function save(data) {
    try { localStorage.setItem(key, JSON.stringify(data)); }
    catch { return false; }
    memory = clone(data);
    return true;
  }
  function visible(categories, id) {
    let node = categories.find(item => item.id === id);
    const visited = new Set();
    while (node && node.status === '启用' && !visited.has(node.id)) {
      visited.add(node.id);
      if (!node.parent) return true;
      node = categories.find(item => item.id === node.parent);
    }
    return false;
  }
  function lineage(categories, id) {
    const path = [];
    let node = categories.find(item => item.id === id);
    while (node && !path.some(part => part.id === node.id)) {
      path.unshift(node);
      node = categories.find(item => item.id === node.parent);
    }
    return path;
  }
  const escape = value => String(value ?? '').replace(/[&<>"']/g, char => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'})[char]);
  const sorted = list => [...list].sort((a,b) => Number(a.sort) - Number(b.sort) || (a.created || '').localeCompare(b.created || ''));
  const uid = prefix => prefix + '-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2,7);
  return {read,save,visible,lineage,escape,sorted,uid,departments,demoAccounts,permissionCode};
})();

