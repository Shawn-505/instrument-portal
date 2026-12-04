import { createApp } from 'vue'
import { RouterView, createRouter, createWebHistory } from 'vue-router'
import PublicLayout from './public/PublicLayout.vue'
import Home from './public/Home.vue'
import Catalog from './public/Catalog.vue'
import Product from './public/Product.vue'
import Company from './public/Company.vue'
import Contact from './public/Contact.vue'
import './styles/portal.css'
import './styles/frontend.css'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/', component: PublicLayout, children: [
        { path: '', name: 'home', component: Home, meta: { title: '首页' } },
        { path: 'products', name: 'catalog', component: Catalog, meta: { title: '产品中心' } },
        { path: 'products/:id([1-9]\\d{0,18})', name: 'product', component: Product, meta: { title: '产品详情' } },
        { path: 'about', name: 'about', component: Company, meta: { title: '公司简介' } },
        { path: 'contact', name: 'contact', component: Contact, meta: { title: '联系我们' } },
        { path: ':pathMatch(.*)*', component: () => import('./public/NotFound.vue'), meta: { title: '页面不存在' } },
      ],
    },
    {
      path: '/admin/:pathMatch(.*)*', name: 'admin',
      component: () => import('./admin/AdminApp.vue'), meta: { title: '管理后台' },
    },
  ],
  scrollBehavior(to, from, saved) {
    if (saved) return saved
    if (to.hash) return { el: to.hash }
    if (to.fullPath !== from.fullPath) return { top: 0 }
  },
})

router.afterEach((to) => { document.title = to.meta.title + ' | 仪表门户' })
createApp(RouterView).use(router).mount('#app')
