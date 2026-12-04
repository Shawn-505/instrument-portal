const {escape: e, sorted, visible, lineage} = Demo;
const main = document.querySelector('main');
const header = document.querySelector('header');
const dialog = document.querySelector('dialog');
const topButton = document.querySelector('.to-top');
const paths = {
  mark:'M3 17a9 9 0 1 1 18 0M12 13l4-4M6 15h2m8 0h2M3 20h18',
  search:'m21 21-4.5-4.5m2-5.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 0 1 15 0Z',
  down:'m6 9 6 6 6-6', phone:'M4 4h4l2 5-3 2a14 14 0 0 0 6 6l2-3 5 2v4a2 2 0 0 1-2 2A17 17 0 0 1 2 6a2 2 0 0 1 2-2Z',
  qr:'M3 3h6v6H3zM15 3h6v6h-6zM3 15h6v6H3zM12 12h5v5h-5zM21 13v3m0 3v2m-6 0h2M3 12h4m5 7v2',
  menu:'M4 6h16M4 12h16M4 18h16',
  factory:'M3 21V10l6 4V8l6 4V5h4l2 16ZM7 17v1m5-1v1m5-1v1',
  water:'M12 3c-3 5-7 8-7 12a7 7 0 0 0 14 0c0-4-4-7-7-12Z',
  power:'m13 2-8 12h6l-1 8 9-12h-6z',
  flask:'M9 3h6m-5 0v7L4 20h16l-6-10V3M7 15h10',
  award:'M8 15l-2 6 6-2 6 2-2-6M18 9a6 6 0 1 1-12 0 6 6 0 0 1 12 0Z'
};
const icon = name => '<svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="'+paths[name]+'"/></svg>';
const url = (route, params = {}) => '#'+route+(Object.keys(params).length?'?'+new URLSearchParams(params):'');
const catalogUrl = (cat = '', q = '', page = 1) => url('products', {...(cat?{cat}:{}), ...(q?{q}:{}), ...(page>1?{page}:{})});
const link = (text, href, cls = '') => '<a class="'+cls+'" href="'+e(href)+'">'+text+'</a>';
const photo = (src, alt, lazy = true) => '<img src="'+e(src || 'assets/placeholder.webp')+'" alt="'+e(alt)+'" '+(lazy?'loading="lazy"':'')+'>';
const brand = () => link('<span class="brand-mark">'+icon('mark')+'</span><span><strong>XX仪表</strong><small>INSTRUMENTS</small></span>', '#home', 'brand');
const search = (value='', kind='site') => '<form class="search" role="search" data-search="'+kind+'"><input type="search" name="q" aria-label="按产品名称搜索" placeholder="搜索产品名称" value="'+e(value)+'"><button aria-label="搜索">'+icon('search')+'</button></form>';
const certificateNames = ['质量管理体系证书','产品检测报告','知识产权证书'];
const industries = [['石油','factory','pressure'],['化工','flask','temperature'],['电力','power','temperature'],['冶金','factory','control'],['水处理','water','flow'],['制药','flask','level'],['食品','water','flow']];
const gallery = ['assets/plant.webp','assets/temperature.webp','assets/flow.webp'];
const treeOpen = new Set();
let state, categories, products, activeRoute, activeQuery, slide = null, captchaCode = '';

let mobilePage = 1;
const categoryName = id => categories.find(item=>item.id===id)?.name || '';
const children = parent => sorted(categories.filter(item=>item.parent===parent));
const filtered = (cat, q = '') => products.filter(product => (!cat || lineage(categories,product.category).some(node => node.id === cat)) && product.name.toLowerCase().includes(q.toLowerCase()))
  .sort((a,b)=>Number(a.sort)-Number(b.sort)||(b.publishedAt||b.updated||'').localeCompare(a.publishedAt||a.updated||''));
const categoryTitle = node => (paths[node.icon]?icon(node.icon)+' ':'')+e(node.name);
const scrollBehavior = () => matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
const jump = (id, behavior='auto') => document.getElementById(id)?.scrollIntoView({block:'start',behavior});
const consult = product => url('contact',{section:'message', ...(product?{product:product.name, source:product.id}:{})});
function banner(label, title, description) {
  return '<section class="page-banner"><div class="wrap"><p class="eyebrow">'+label+'</p><h1>'+title+'</h1><p>'+description+'</p></div></section>';
}
function heading(label, title, description='', action='') {
  return '<div class="section-head"><div><p class="eyebrow">'+label+'</p><h2>'+title+'</h2>'+(description?'<p>'+description+'</p>':'')+'</div>'+action+'</div>';
}
function crumbs(parts) {
  return '<nav class="wrap crumbs" aria-label="面包屑">'+[link('首页','#home'), ...parts].join('<span aria-hidden="true">/</span>')+'</nav>';
}
function renderHeader(nav) {
  const items = [['home','首页'],['products','产品中心'],['about','公司简介'],['contact','联系我们']];
  const menu = '<div class="mega">'+children('').map(group=>'<div>'+link(categoryTitle(group),catalogUrl(group.id))+children(group.id).map(child=>link(categoryTitle(child),catalogUrl(child.id))).join('')+'</div>').join('')+'</div>';
  header.innerHTML = '<div class="wrap header-row">'+brand()+'<nav class="nav" id="site-nav" aria-label="主要导航">'+items.map(([id,name])=>{
    const active = nav===id;
    const anchor = '<a href="#'+id+'"'+(active?' class="active" aria-current="page"':'')+'>'+name+(id==='products'?icon('down'):'')+'</a>';
    return id==='products'?'<div class="nav-product">'+anchor+menu+'</div>':anchor;
  }).join('')+'</nav><div class="utilities">'+search()+
  '<a class="button hotline" href="tel:4000000000" aria-label="服务电话示例">'+icon('phone')+'<span>服务热线</span></a><button class="icon-button qr-button" data-action="qr" aria-label="联系方式二维码">'+icon('qr')+'</button><button class="icon-button menu-toggle" data-action="menu" aria-controls="site-nav" aria-expanded="false" aria-label="展开导航">'+icon('menu')+'</button></div></div>';
}
function renderFooter() {
  document.querySelector('footer').innerHTML = '<div class="wrap"><div class="footer-grid"><div>'+brand()+'<p>工业自动化仪表研发、生产与销售</p></div><div><h3>快速导航</h3>'+link('产品中心','#products')+link('公司简介','#about')+link('在线留言',consult())+'</div><div><h3>联系信息</h3>'+link('400-000-0000（示例）','tel:4000000000')+link('sales@example.com','mailto:sales@example.com')+'</div><div><button type="button" class="button outline" data-action="qr">'+icon('qr')+' 联系二维码</button></div></div><div class="footnote"><span>© 2026 XX仪表（示例品牌）</span><span>备案信息待提供</span><span>原型演示 · 企业信息、产品与图片为占位示例</span>'+link('打开后台原型','admin.html','text-link footer-admin')+'</div></div>';
}
function card(product, mini=false) {
  const content = photo(product.image, product.name)+(mini?
    '<strong>'+e(product.name)+'</strong><span>'+e(product.description)+'</span>':
    '<div class="card-body"><h3>'+e(product.name)+'</h3><p>'+e(product.description)+'</p></div>');
  return '<a class="'+(mini?'mini-product':'card')+'" href="'+e(url('product',{id:product.id}))+'" title="'+e(product.name+' · '+product.description)+'">'+content+'</a>';
}
function fieldIndustries(home=false) {
  return '<div class="industry-grid">'+industries.map(([name, symbol, category]) =>
    link(icon(symbol)+name,home?url('about',{section:'applications'}):catalogUrl(categories.some(item=>item.id===category)?category:''),'industry')).join('')+'</div>';
}
function certs() {
  return '<div class="gallery">'+certificateNames.map((name,index)=>'<button type="button" class="cert" data-action="cert" data-index="'+index+'">'+icon('award')+'<strong>'+name+'</strong><span class="hint">证书占位</span></button>').join('')+'</div>';
}
const aboutSummary = 'XX仪表专注于工业自动化仪表的研发、生产与销售。产品覆盖温度、压力、流量、物位与显示控制，为过程测量和现场选型提供支持。';
function cta() {
  return '<section class="cta"><div class="wrap"><div><h2>联系技术与销售团队</h2><p>服务热线 <a href="tel:4000000000">400-000-0000（示例）</a></p></div>'+link('在线留言',consult(),'button')+'</div></section>';
}
function home() {
  const blocks = children('').map(category=>{
    const items=filtered(category.id).slice(0,4);
    return items.length?'<article class="direction"><div class="direction-head"><h3>'+link(categoryTitle(category),catalogUrl(category.id))+'</h3></div>'+
      (category.cover?link(photo(category.cover,category.name),catalogUrl(category.id),'category-cover'):'')+
      '<div class="mini-products">'+items.map(item=>card(item,true)).join('')+'</div></article>':'';
  }).join('');
  const strengths = [['12','年','成长年限'],['08','项','资质认证'],['16','项','知识产权'],['300','+','服务客户']];
  return '<section class="hero"><div class="wrap hero-content"><p class="eyebrow">Industrial instrumentation</p><h1>工业测量<br>与过程控制仪表</h1><p class="description">面向温度、压力、流量与物位测量，提供仪表选型、显示控制及配套设备。</p><div class="hero-actions">'+link('浏览产品中心','#products','button')+link('联系我们','#contact','button outline')+'</div></div><span class="hero-caption">工业场景示意 · 原型演示</span></section>'+
    '<section class="section tint"><div class="wrap">'+heading('Products','主营产品方向','按测量对象浏览仪表及配套产品。',link('查看全部产品','#products','button outline'))+(blocks?'<div class="directions">'+blocks+'</div>':'<p class="empty">暂无公开产品。</p>')+'</div></section>'+
    '<section class="section"><div class="wrap">'+heading('Capabilities','企业实力','以下数字为排版示例。')+'<div class="strengths">'+strengths.map(([value,unit,label])=>'<div class="strength"><strong>'+value+' <small>'+unit+'</small></strong><span>'+label+'</span></div>').join('')+'</div></div></section>'+
    '<section class="section tint"><div class="wrap">'+heading('Applications','应用领域')+fieldIndustries(true)+'</div></section>'+
    '<section class="section"><div class="wrap split">'+photo('assets/plant.webp','工业车间示意图')+'<div><p class="eyebrow">About us</p><h2>关于XX仪表</h2><p>'+aboutSummary+'</p>'+link('了解更多','#about','button outline')+'</div></div></section>'+
    '<section class="section tint"><div class="wrap">'+heading('Credentials','资质荣誉与合作客户')+certs()+'<div class="clients"><span>工程合作伙伴（占位）</span><span>制造业客户（占位）</span><span>水处理客户（占位）</span></div></div></section>'+cta();
}
function tree(cat, q) {
  function draw(parent) {
    return children(parent).map(node=>{
      const hasChildren = children(node.id).length;
      const expanded=treeOpen.has(node.id);
      return '<li><div class="tree-row">'+link(categoryTitle(node),catalogUrl(node.id,q),cat===node.id?'current':'')+(hasChildren?'<button type="button" class="tree-toggle" data-action="tree" data-id="'+e(node.id)+'" aria-label="展开或收起'+e(node.name)+'" aria-expanded="'+expanded+'">'+icon('down')+'</button>':'')+'</div>'+
      (hasChildren?'<ul class="tree" data-tree="'+e(node.id)+'" '+(expanded?'':'hidden')+'>'+draw(node.id)+'</ul>':'')+'</li>';
    }).join('');
  }
  return '<ul class="tree"><li><div class="tree-row">'+link('全部产品','#products',cat?'':'current')+'</div></li>'+draw('')+'</ul>';
}
function empty(title, description, action) {
  return '<div class="empty">'+icon('search')+'<h2>'+title+'</h2><p>'+description+'</p>'+action+'</div>';
}
function catalog() {
  const cat=activeQuery.get('cat') || '';
  const q=activeQuery.get('q') || '';
  const current=categories.find(node=>node.id===cat);
  const list=filtered(cat,q);
  const totalPages=Math.max(1, Math.ceil(list.length/12));
  const page=Math.max(1, Math.min(Number(activeQuery.get('page'))||1,totalPages));
  const slice=window.matchMedia('(max-width: 767px)').matches ? list.slice(0,12*Math.max(page,mobilePage)) : list.slice((page-1)*12,page*12);
  if (cat && !categoryName(cat)) return crumbs([link('产品中心','#products'),'分类不存在'])+'<section class="wrap section">'+empty('该分类不存在','请选择其他产品分类。',link('返回产品中心','#products','button'))+'</section>';
  if (cat) lineage(categories,cat).slice(0,-1).forEach(node=>treeOpen.add(node.id));
  const pages=Array.from({length:totalPages},(_,i)=>link(String(i+1),catalogUrl(cat,q,i+1),'button outline'+(i+1===page?' current':''))).join('');
  return crumbs([cat?link('产品中心','#products'):'产品中心',...lineage(categories,cat).map(node=>link(e(node.name),catalogUrl(node.id,q)))])+banner('Product catalog','产品中心','按产品分类或名称查找所需仪表。')+
    '<div class="wrap catalog-layout"><aside class="category-panel"><h2>产品分类</h2>'+tree(cat,q)+'</aside><section>'+(current?.cover?'<div class="category-cover">'+photo(current.cover,current.name)+'</div>':'')+'<div class="list-controls"><div><h2>'+(current?categoryTitle(current):'全部产品')+'</h2><p class="hint">共 '+list.length+' 款产品</p></div><button type="button" class="button outline mobile-filter" data-action="categories">全部分类 '+icon('down')+'</button>'+search(q,'catalog')+'</div>'+
    (list.length?'<div class="cards">'+slice.map(item=>card(item)).join('')+'</div>':empty(q?'未找到相关产品':'该分类暂无产品',q?'可以换一个产品关键词试试。':'请选择其他分类。',link('查看全部产品','#products','button outline')))+
    (totalPages>1?'<nav class="pagination" aria-label="页码">'+pages+'</nav>':'')+(list.length>slice.length?'<div class="load-more"><button class="button outline" data-action="more">加载更多</button></div>':'')+'</section></div>';
}
function productPage() {
  const product = products.find(item=>item.id===activeQuery.get('id'));
  if (!product) return crumbs([link('产品中心','#products'),'产品详情'])+'<section class="wrap section">'+empty('该产品已下架','可以返回产品中心查看其他在售产品。',link('返回产品中心','#products','button'))+'</section>';
  const family = lineage(categories,product.category);
  const related = filtered(product.category).filter(item=>item.id!==product.id).slice(0,4);
  const picture = (src,index) => '<button type="button" class="image-button" data-action="product-image" data-id="'+e(product.id)+'" data-index="'+index+'" aria-label="放大'+e(product.name)+'图片">'+photo(src,product.name,index!==0)+'</button>';
  return crumbs([link('产品中心','#products'),...family.map(node=>link(e(node.name),catalogUrl(node.id))),e(product.name)])+
    '<div class="wrap"><section class="detail-head split">'+picture(product.image,0)+'<div><p class="eyebrow">'+e(categoryName(product.category))+'</p><h1>'+e(product.name)+'</h1><p>'+e(product.description)+'</p>'+link('立即咨询',consult(product),'button')+'</div></section>'+
    '<div class="detail-cta"><strong>'+e(product.name)+'</strong>'+link('立即咨询',consult(product),'button')+'</div>'+
    (product.images.length?'<section class="section detail-images">'+heading('Product details','产品详情')+product.images.map((src,index)=>picture(src,index+1)).join('')+'</section>':'')+
    (related.length?'<section class="section">'+heading('Related products','相关产品')+'<div class="cards">'+related.map(item=>card(item)).join('')+'</div></section>':'')+'</div>';
}
function about() {
  const anchors=[['overview','企业概况'],['history','发展历程'],['credentials','资质荣誉'],['applications','应用领域']];
  return crumbs(['公司简介'])+banner('About us','公司简介','了解XX仪表的主营业务、发展历程及应用方向。')+
    '<nav class="wrap anchors" aria-label="公司简介目录">'+anchors.map(([id,label])=>link(label,url('about',{section:id}))).join('')+'</nav>'+
    '<section id="overview" class="wrap section split anchor-section"><div><p class="eyebrow">Company overview</p><h2>企业概况</h2><p>'+aboutSummary+'</p></div>'+photo('assets/plant.webp','厂区示意图')+'</section>'+
    '<section id="history" class="section tint anchor-section"><div class="wrap">'+heading('Milestones','发展历程','年份与事件为占位示例。')+'<ol class="timeline"><li><strong>2014</strong>建立工业仪表业务</li><li><strong>2019</strong>扩展流量与物位仪表产品线</li><li><strong>2026</strong>完善面向工程选型的产品目录</li></ol></div></section>'+
    '<section id="credentials" class="section anchor-section"><div class="wrap">'+heading('Credentials','资质荣誉')+certs()+'</div></section>'+
    '<section id="applications" class="section tint anchor-section"><div class="wrap">'+heading('Applications','应用领域')+fieldIndustries()+'</div></section>'+
    '<section class="section"><div class="wrap">'+heading('Facility','企业文化与厂区实景','注重过程测量的可靠性、可维护性与工程适配。')+'<div class="gallery">'+gallery.map((src,i)=>'<button class="image-button" data-action="gallery" data-index="'+i+'" aria-label="放大场景示意图">'+photo(src,'场景示意图')+'</button>').join('')+'</div></div></section>'+cta();
}
function messageField(name,label,placeholder,max,required=false,type='text',value='') {
  return '<div class="field"><label for="m-'+name+'">'+label+(required?' <span class="required">*</span>':'')+'</label><input id="m-'+name+'" name="'+name+'" type="'+type+'" placeholder="'+placeholder+'" maxlength="'+max+'" value="'+e(value)+'" '+(required?'required':'')+' aria-describedby="err-'+name+'"><span class="field-error" id="err-'+name+'"></span></div>';
}
function contact() {
  return crumbs(['联系我们'])+banner('Contact','联系我们','获取选型支持、询价与到访信息。')+
    '<section class="wrap section contact-layout"><div><h2>联系方式</h2><dl><div><dt>服务热线</dt><dd>'+link('400-000-0000（示例）','tel:4000000000','text-link')+'</dd></div><div><dt>销售邮箱</dt><dd>'+link('sales@example.com','mailto:sales@example.com','text-link')+'</dd></div><div><dt>公司地址</dt><dd>公司地址待提供</dd></div><div><dt>工作时间</dt><dd>周一至周五 09:00–17:30（示例）</dd></div></dl><h3>到访与交通</h3><p>到访前请与销售团队预约，确认接待时间与入厂路线。</p></div>'+
    '<div class="map" aria-label="公司位置示意"><div class="map-grid"></div><div class="map-marker">厂区位置示意</div><div class="map-controls"><button type="button" data-action="zoom-in" aria-label="放大地图">+</button><button type="button" data-action="zoom-out" aria-label="缩小地图">−</button></div></div></section>'+
    '<section id="message" class="section tint anchor-section"><div class="wrap message-shell"><h2>在线留言</h2><p>说明产品及工况需求，方便销售团队跟进。原型仅保存演示留言，请填写虚构联系方式。</p><form class="message-form" novalidate>'+
    messageField('name','姓名','请输入姓名',20,true)+messageField('mobile','联系电话','手机号或座机',20,true,'tel')+
    messageField('company','公司名称','选填',50)+messageField('product','咨询产品','选填',100,false,'text',activeQuery.get('product')||'')+
    '<div class="field full"><label for="m-content">留言内容 <span class="required">*</span></label><textarea id="m-content" name="content" required maxlength="500" aria-describedby="err-content" placeholder="可填写应用场景、规格或选型问题"></textarea><span class="hint" id="message-count">0 / 500</span><span class="field-error" id="err-content"></span></div>'+
    '<div class="field full"><label for="m-captcha">图形验证码 <span class="required">*</span></label><div class="captcha-row"><input id="m-captcha" name="captcha" required maxlength="6" aria-describedby="err-captcha" autocomplete="off"><button class="captcha" data-action="captcha" type="button" aria-label="刷新验证码"></button></div><span class="field-error" id="err-captcha"></span></div>'+
    '<div class="full"><label><input type="checkbox" name="privacy" required aria-describedby="err-privacy"> 我同意联系方式仅用于本次业务联系。</label><div class="field-error" id="err-privacy"></div></div><div class="full"><button class="button">提交留言</button><p class="message-status" role="status"></p></div></form></div></section>';
}
function refreshCaptcha() {
  const chars='23456789ABCDEFGHJKLMNPQRSTUVWXYZ';
  captchaCode=Array.from({length:4},()=>chars[Math.floor(Math.random()*chars.length)]).join('');
  const button = document.querySelector('.captcha');
  if(button) { button.textContent=captchaCode; button.setAttribute('aria-label','验证码 '+captchaCode.split('').join(' ')+'，点击刷新'); }
}
function render({preserveScroll=false}={}) {
  const [name, params=''] = (location.hash.slice(1)||'home').split('?');
  if (name==='main') return;
  const oldRoute=activeRoute;
  const views={home,products:catalog,product:productPage,about,contact};
  activeRoute=Object.hasOwn(views,name)?name:'home';
  activeQuery=new URLSearchParams(params);
  state=Demo.read();
  categories=state.categories.filter(node=>visible(state.categories,node.id));
  products=state.products.filter(item=>item.status==='已上架' && visible(categories,item.category));
  const nav=activeRoute==='product'?'products':activeRoute;
  const query=preserveScroll?header.querySelector('input[name="q"]')?.value:'';
  const navWasOpen=preserveScroll&&header.querySelector('.nav')?.classList.contains('open');
  renderHeader(nav);
  if(query)header.querySelector('input[name="q"]').value=query;
  if(navWasOpen){
    header.querySelector('.nav').classList.add('open');
    header.querySelector('.menu-toggle').setAttribute('aria-expanded','true');
  }
  main.innerHTML=views[activeRoute]();
  if (activeRoute==='contact') refreshCaptcha();
  document.title=({home:'官网',products:'产品中心',product:'产品详情',about:'公司简介',contact:'联系我们'}[activeRoute])+' · XX仪表原型';
  const section=activeQuery.get('section');
  if (!preserveScroll) {
    if (dialog.open) dialog.close();
    if(section) requestAnimationFrame(()=>jump(section));
    else window.scrollTo({top:0,behavior:'instant'});
    if(oldRoute && oldRoute!==activeRoute && !section) main.focus({preventScroll:true});
  }
  onScroll();
}
function openDialog(title, html) {
  document.querySelector('#dialog-title').textContent=title;
  document.querySelector('#dialog-body').innerHTML=html;
  if (!dialog.open) dialog.showModal();
}
function showSlide() {
  const {files, index, title}=slide;
  const content=files[index];
  openDialog(title, /^(assets\/|data:image\/)/.test(content)?photo(content,title,false):'<div class="cert">'+icon('award')+'<strong>'+e(content)+'</strong><span class="hint">证书占位</span></div>');
  if(files.length>1) document.querySelector('#dialog-body').insertAdjacentHTML('beforeend','<div class="dialog-actions"><button type="button" class="button outline" data-action="previous">上一张</button><span>'+String(index+1)+' / '+files.length+'</span><button type="button" class="button outline" data-action="next">下一张</button></div>');
}
function galleryOpen(title, files, index) { slide={title,files,index}; showSlide(); }
function moveSlide(delta) { if(slide) { slide.index=(slide.index+delta+slide.files.length)%slide.files.length; showSlide(); document.querySelector('[data-action="'+(delta>0?'next':'previous')+'"]')?.focus(); } }
function onScroll() {
  topButton.hidden=window.scrollY<window.innerHeight;
  const anchors=[...document.querySelectorAll('.anchors a')];
  let focused=anchors[0];
  for(const anchor of anchors) {
    const target=document.getElementById(new URLSearchParams(anchor.hash.split('?')[1]).get('section'));
    if(target?.getBoundingClientRect().top<150) focused=anchor;
    anchor.removeAttribute('aria-current');
  }
  focused?.setAttribute('aria-current','location');
}
function validateMessage(form) {
  const values=Object.fromEntries([...new FormData(form)].map(([key,value])=>[key,value.trim()]));
  const errors={};
  if(!/^[\p{L}· .'-]{2,20}$/u.test(values.name)) errors.name='请输入 2–20 个字符的姓名。';
  if(!/^(?:1[3-9]\d{9}|0\d{2,3}-?\d{7,8}(?:-\d{1,6})?)$/.test(values.mobile)) errors.mobile='请输入有效的手机号码或带区号的座机号码。';
  if(values.company.length>50) errors.company='公司名称最多 50 个字符。';
  if(values.product.length>100) errors.product='咨询产品最多 100 个字符。';
  if(values.content.length<10 || values.content.length>500 || !/[\p{L}\p{N}]/u.test(values.content)) errors.content='请输入 10–500 个字符，并描述咨询事项。';
  if(values.captcha.toUpperCase()!==captchaCode) errors.captcha='验证码不正确，请重新输入。';
  if(!values.privacy) errors.privacy='请勾选隐私说明。';
  for(const name of ['name','mobile','company','product','content','captcha','privacy']) {
    document.getElementById('err-'+name).textContent=errors[name]||'';
    form.elements[name].setAttribute('aria-invalid',String(Boolean(errors[name])));
  }
  const first=Object.keys(errors)[0];
  if(first) {
    if(errors.captcha) { refreshCaptcha(); form.elements.captcha.value=''; }
    form.elements[first].focus();
    return null;
  }
  return values;
}
document.addEventListener('submit', event=>{
  const form=event.target;
  if(form.matches('[data-search]')) {
    event.preventDefault();
    const q=new FormData(form).get('q').trim();
    const cat=form.dataset.search==='catalog'?activeQuery.get('cat')||'':'';
    location.hash=catalogUrl(cat,q);
  }
  if(!form.matches('.message-form')) return;
  event.preventDefault();
  const values=validateMessage(form);
  if(!values) return;
  const source=activeQuery.get('source')?'产品详情':'联系我们';
  const status=form.querySelector('.message-status');
  const button=form.querySelector('button[type="submit"], button:not([type])');
  button.disabled=true; button.textContent='正在提交…';
  status.textContent='';
  setTimeout(()=>{
    const data=Demo.read();
    const recent=data.messages.filter(item=>item.mobile===values.mobile && item.timestamp && Date.now()-item.timestamp<3600000);
    const duplicate=recent.some(item=>item.content===values.content && Date.now()-item.timestamp<60000);
    status.classList.add('error');
    if(duplicate || recent.length>=5 || recent.some(item=>Date.now()-item.timestamp<60000)) {
      status.textContent=duplicate?'请勿重复提交。':'提交过于频繁，请稍后再试。';
    } else {
      const {name,mobile,company,product,content}=values;
      data.messages.unshift({id:Demo.uid('msg'),name,mobile,company,product,content,source,submitIp:'192.0.2.10（演示）',status:'待处理',remark:'',team:'客服组',timestamp:Date.now(),created:new Date().toLocaleString('sv-SE',{timeZone:'Asia/Shanghai'})});
      if(Demo.save(data)) {
        form.reset();
        form.elements.name.value=name;
        form.elements.mobile.value=mobile;
        form.elements.product.value='';
        form.querySelector('#message-count').textContent='0 / 500';
        status.classList.remove('error');
        status.textContent='留言提交成功，可在后台原型的访客管理中查看。';
      } else status.textContent='浏览器未允许保存演示数据，已保留你的填写内容。';
    }
    form.elements.captcha.value='';
    if(form.isConnected) refreshCaptcha();
    button.disabled=false; button.textContent='提交留言';
  },450);
});
document.addEventListener('input',event=>{
  if(event.target.id==='m-content') document.getElementById('message-count').textContent=event.target.value.length+' / 500';
});
document.addEventListener('click', event=>{
  if(event.target.closest('.skip-link')) { event.preventDefault(); main.focus(); main.scrollIntoView(); return; }
  if(event.target.closest('[data-close]')) { dialog.close(); return; }
  if(event.target===dialog) { dialog.close(); return; }
  if(dialog.open && event.target.closest('a[href^="#"]')) dialog.close();
  const button=event.target.closest('[data-action]');
  if(!button) return;
  const {action,id,index}=button.dataset;
  if(action==='menu') button.setAttribute('aria-expanded',String(header.querySelector('.nav').classList.toggle('open')));
  if(action==='qr') openDialog('联系二维码','<div class="empty">'+icon('qr')+'<p>企业二维码待提供</p></div>');
  if(action==='tree') {
    const enabled=!treeOpen.has(id);
    if(enabled) treeOpen.add(id); else treeOpen.delete(id);
    button.setAttribute('aria-expanded',String(enabled));
    button.closest('li').querySelector('ul').hidden=!enabled;
  }
  if(action==='categories') { openDialog('产品分类',tree(activeQuery.get('cat')||'',activeQuery.get('q')||'')); }
  if(action==='more') { mobilePage=Math.max(mobilePage,Number(activeQuery.get('page'))||1)+1; render({preserveScroll:true}); document.querySelector('.load-more button')?.focus({preventScroll:true}); }
  if(action==='cert') galleryOpen('资质荣誉',certificateNames,Number(index));
  if(action==='gallery') galleryOpen('厂区和设备示意',gallery,Number(index));
  if(action==='product-image') {
    const p=products.find(item=>item.id===id);
    if(p) galleryOpen(p.name,[p.image||'assets/placeholder.webp',...p.images],Number(index));
  }
  if(action==='next') moveSlide(1);
  if(action==='previous') moveSlide(-1);
  if(action==='captcha') refreshCaptcha();
  if(action==='zoom-in'||action==='zoom-out') {
    const map=document.querySelector('.map-grid');
    const zoom=Math.min(2.5,Math.max(.6,Number(map.dataset.zoom||1)+(action==='zoom-in'?.2:-.2)));
    map.dataset.zoom=zoom; map.style.transform='scale('+zoom+')';
  }
});
dialog.addEventListener('close',()=>{ slide=null; });
dialog.addEventListener('keydown',event=>{ if(event.key==='ArrowRight') moveSlide(1); if(event.key==='ArrowLeft') moveSlide(-1); });
topButton.addEventListener('click',()=>window.scrollTo({top:0,behavior:scrollBehavior()}));
window.addEventListener('scroll',onScroll,{passive:true});
window.addEventListener('hashchange',()=>{
  mobilePage=1;
  if(activeRoute==='about' && location.hash.startsWith('#about?section=')) {
    activeQuery=new URLSearchParams(location.hash.split('?')[1]);
    jump(activeQuery.get('section'),scrollBehavior());
    return;
  }
  render();
});
window.matchMedia('(max-width: 767px)').addEventListener('change',()=>{ if(activeRoute==='products') render({preserveScroll:true}); });
window.addEventListener('storage',()=>{ if(activeRoute!=='contact') render({preserveScroll:true}); });
renderFooter();
render();

