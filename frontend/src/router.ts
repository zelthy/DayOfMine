import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from './stores/auth'
import AppShell from './layouts/AppShell.vue'
import LoginView from './views/LoginView.vue'
import DashboardView from './views/DashboardView.vue'
import StudyView from './views/StudyView.vue'
import SupplementsView from './views/SupplementsView.vue'
import NotesView from './views/NotesView.vue'
import JobsView from './views/JobsView.vue'
import InterviewsView from './views/InterviewsView.vue'
import NotFoundView from './views/NotFoundView.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: LoginView, meta: { public: true } },
    {
      path: '/',
      component: AppShell,
      children: [
        { path: '', redirect: '/dashboard' },
        { path: 'dashboard', component: DashboardView },
        { path: 'study/:section(directions|plans)', component: StudyView },
        { path: 'life/supplements', component: SupplementsView },
        { path: 'life/notes', component: NotesView },
        { path: 'jobs/list', component: JobsView },
        { path: 'jobs/board', redirect: '/jobs/list' },
        { path: 'jobs/interviews', component: InterviewsView },
      ],
    },
    { path: '/:pathMatch(.*)*', component: NotFoundView, meta: { public: true } },
  ],
})

router.beforeEach(async to => {
  const auth = useAuthStore()
  if (!auth.ready) await auth.restore()
  if (!to.meta.public && !auth.authenticated) return { path: '/login', query: { redirect: to.fullPath } }
  if (to.path === '/login' && auth.authenticated) return '/dashboard'
})

export default router
