import { createRouter, createWebHashHistory } from 'vue-router'
import Dashboard from './views/Dashboard.vue'
import ModelList from './views/ModelList.vue'
import RecordForm from './views/RecordForm.vue'
import RecordDetail from './views/RecordDetail.vue'
import Account from './views/Account.vue'

export default createRouter({
  // Hash history: works behind any context path, no server-side fallback needed.
  history: createWebHashHistory(),
  routes: [
    { path: '/', name: 'dashboard', component: Dashboard },
    { path: '/account', name: 'account', component: Account },
    { path: '/m/:model', name: 'list', component: ModelList, props: true },
    { path: '/m/:model/new', name: 'create', component: RecordForm, props: true },
    { path: '/m/:model/:id', name: 'detail', component: RecordDetail, props: true },
    { path: '/m/:model/:id/edit', name: 'edit', component: RecordForm, props: true },
    { path: '/:rest(.*)*', redirect: '/' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})
