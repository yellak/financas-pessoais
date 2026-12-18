import { Capacitor } from '@capacitor/core'
import { ref } from 'vue'
import { createRouter, createWebHashHistory, createWebHistory, START_LOCATION } from 'vue-router'
import { sessaoApi } from '@/services/sessao'
import CapitalReservadoView from '../views/CapitalReservadoView.vue'
import CategoriasView from '../views/CategoriasView.vue'
import ConexaoServidorView from '../views/ConexaoServidorView.vue'
import DashboardView from '../views/DashboardView.vue'
import DistribuicaoValorView from '../views/DistribuicaoValorView.vue'
import GruposOrcamentariosView from '../views/GruposOrcamentariosView.vue'
import LoginView from '../views/LoginView.vue'
import OrcamentoMensalView from '../views/OrcamentoMensalView.vue'
import OrcamentosMensaisView from '../views/OrcamentosMensaisView.vue'
import PrevisoesGastosView from '../views/PrevisoesGastosView.vue'
import TransacoesView from '../views/TransacoesView.vue'

export const conectandoServidor = ref(false)
let consultaInicial: ReturnType<typeof sessaoApi.aguardarDisponibilidade> | undefined

function aguardarSessao() {
  if (!consultaInicial) {
    conectandoServidor.value = true
    consultaInicial = sessaoApi.aguardarDisponibilidade().finally(() => {
      conectandoServidor.value = false
      consultaInicial = undefined
    })
  }
  return consultaInicial
}

const router = createRouter({
  history: Capacitor.isNativePlatform()
    ? createWebHashHistory(import.meta.env.BASE_URL)
    : createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: { name: 'dashboard' } },
    { path: '/login', name: 'login', component: LoginView },
    {
      path: '/conexao',
      name: 'conexao',
      component: ConexaoServidorView,
      meta: { tituloPagina: 'autenticacao.conexao.tituloPagina' },
    },
    {
      path: '/dashboard',
      name: 'dashboard',
      component: DashboardView,
      meta: { requerSessao: true, tituloPagina: 'dashboard.tituloPagina' },
    },
    {
      path: '/categorias',
      name: 'categorias',
      component: CategoriasView,
      meta: { requerSessao: true, tituloPagina: 'categorias.tituloPagina' },
    },
    {
      path: '/transacoes',
      name: 'transacoes',
      component: TransacoesView,
      meta: { requerSessao: true, tituloPagina: 'transacoes.tituloPagina' },
    },
    {
      path: '/transacoes/importacao',
      name: 'transacoes-a-inserir',
      component: () => import('../views/TransacoesAInserirView.vue'),
      meta: { requerSessao: true, tituloPagina: 'transacoes.importacao.tituloPagina' },
    },
    {
      path: '/previsoes-gastos',
      name: 'previsoes-gastos',
      component: PrevisoesGastosView,
      meta: { requerSessao: true, tituloPagina: 'previsoes.tituloPagina' },
    },
    {
      path: '/distribuicao-valor',
      name: 'distribuicao-valor',
      component: DistribuicaoValorView,
      meta: { requerSessao: true, tituloPagina: 'distribuicao.tituloPagina' },
    },
    {
      path: '/orcamentos-mensais',
      name: 'orcamentos-mensais',
      component: OrcamentosMensaisView,
      meta: { requerSessao: true, tituloPagina: 'orcamentos.tituloPagina' },
    },
    {
      path: '/grupos-orcamentarios',
      name: 'grupos-orcamentarios',
      component: GruposOrcamentariosView,
      meta: { requerSessao: true, tituloPagina: 'grupos.tituloPagina' },
    },
    {
      path: '/capital-reservado',
      name: 'capital-reservado',
      component: CapitalReservadoView,
      meta: { requerSessao: true, tituloPagina: 'capitalReservado.tituloPagina' },
    },
    {
      path: '/capital-reservado/reservar',
      name: 'capital-reservado-reservar',
      component: CapitalReservadoView,
      props: { reservando: true },
      meta: { requerSessao: true, tituloPagina: 'capitalReservado.reservar.tituloPagina' },
    },
    {
      path: '/orcamentos-mensais/:id',
      name: 'orcamento-mensal',
      component: OrcamentoMensalView,
      meta: { requerSessao: true, tituloPagina: 'orcamentos.tituloPagina' },
    },
  ],
})

router.beforeEach(async (destino, origem) => {
  const aguardarServidor = origem === START_LOCATION || origem.name === 'conexao'
  const loginDireto = destino.name === 'login' && !destino.redirectedFrom && aguardarServidor
  if (!destino.meta.requerSessao && !loginDireto) return

  try {
    const sessao = await (aguardarServidor ? aguardarSessao() : sessaoApi.atual())
    if (!sessao && destino.meta.requerSessao) return { name: 'login' }
  } catch {
    return { name: 'conexao', query: { destino: destino.fullPath } }
  }
})

export default router
