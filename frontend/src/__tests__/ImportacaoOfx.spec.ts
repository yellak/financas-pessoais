import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, expect, it, vi } from 'vitest'
import { RouterView, createMemoryHistory, createRouter } from 'vue-router'
import { revisaoOfx, resultadoImportacaoOfx } from '../importacaoOfx'
import { i18n } from '../i18n'
import type { TransacaoPendenteOfx } from '../services/importacaoOfx'
import DashboardView from '../views/DashboardView.vue'
import TransacoesAInserirView from '../views/TransacoesAInserirView.vue'
import TransacoesView from '../views/TransacoesView.vue'

const importacao = '/api/transacoes/importacao'
const requisitar = vi.fn<typeof fetch>()
const mostrarCalendario = vi.fn<() => void>()
let wrapper: VueWrapper | undefined
let transacoesDoExtrato: TransacaoPendenteOfx[]

beforeAll(() => {
  Object.defineProperty(HTMLInputElement.prototype, 'showPicker', {
    configurable: true,
    value: mostrarCalendario,
  })
  Object.defineProperties(HTMLDialogElement.prototype, {
    showModal: {
      configurable: true,
      value(this: HTMLDialogElement) {
        this.open = true
      },
    },
    close: {
      configurable: true,
      value(this: HTMLDialogElement) {
        this.open = false
      },
    },
  })
})

beforeEach(() => {
  transacoesDoExtrato = [{ data: '2026-12-10', descricao: 'Padaria', valor: '-25.00' }]
  requisitar.mockReset()
  requisitar.mockImplementation(async (url, opcoes) => {
    if (url === '/api/sessao/csrf') {
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' })
    }
    if (url === '/api/categorias') {
      return Response.json([
        { id: 8, nome: 'Transporte', ativa: true, descricao: null },
        { id: 7, nome: 'Alimentação', ativa: true, descricao: null },
        { id: 9, nome: 'Água', ativa: false, descricao: null },
      ])
    }
    if (typeof url === 'string' && url.startsWith('/api/orcamentos-mensais/acompanhamento?')) {
      return Response.json({ competencia: '2026-12', orcamentoId: null, itens: [] })
    }
    if (typeof url === 'string' && url.startsWith('/api/transacoes/resumo-mensal?')) {
      return Response.json({
        competencia: '2026-12',
        saldoAtual: { data: '2026-12-10', valor: '0.00' },
        entradas: '0.00',
        saidas: '0.00',
        resultado: '0.00',
        gastosPorCategoria: [],
      })
    }
    if (url === '/api/capital-reservado') {
      return Response.json({
        propositos: [],
        reservasPendentes: [],
        resumo: { propositos: { totalReservado: '0.00' } },
      })
    }
    if (url === importacao) {
      return Response.json({
        id: 'lote-teste',
        transacoes: transacoesDoExtrato,
      })
    }
    if (url === `${importacao}/lote-teste/finalizar`) {
      return Response.json({ inseridas: 1, ignoradas: 0 })
    }
    if (url === `${importacao}/lote-teste` && opcoes?.method === 'DELETE') {
      return new Response(null, { status: 204 })
    }
    return Response.json({
      itens: [],
      pagina: 0,
      tamanho: 20,
      totalPaginas: 0,
      totalElementos: 0,
      saldo: null,
    })
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  wrapper?.unmount()
  revisaoOfx.value = null
  resultadoImportacaoOfx.value = null
  vi.unstubAllGlobals()
})

async function abrirRevisao(origem = '/transacoes') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/dashboard', name: 'dashboard', component: DashboardView },
      { path: '/transacoes', name: 'transacoes', component: TransacoesView },
      {
        path: '/transacoes/importacao',
        name: 'transacoes-a-inserir',
        component: TransacoesAInserirView,
      },
    ],
  })
  await router.push(origem)
  const pagina = mount(RouterView, { attachTo: document.body, global: { plugins: [router, i18n] } })
  wrapper = pagina
  await flushPromises()
  const campo = pagina.get<HTMLInputElement>('input[type=file]')
  const arquivo = new File(['<OFX>'], 'meu-extrato.ofx')
  Object.defineProperty(campo.element, 'files', { value: { item: () => arquivo } })
  await campo.trigger('change')
  await flushPromises()
  return { pagina, router }
}

it('abre a revisão ao selecionar um extrato no dashboard', async () => {
  const { pagina, router } = await abrirRevisao('/dashboard')
  expect(router.currentRoute.value.name).toBe('transacoes-a-inserir')
  expect(pagina.get('h1').text()).toBe('Transações a inserir')
})

it('abre e recolhe a edição ao clicar no resumo do lançamento', async () => {
  const { pagina } = await abrirRevisao()
  const resumo = pagina.get('button[aria-controls="ofx-edicao-0"]')
  const indicador = resumo.get('.indicador-edicao')
  expect(resumo.attributes('aria-expanded')).toBe('true')
  expect(indicador.attributes('aria-hidden')).toBe('true')
  expect(resumo.text()).not.toMatch(/Editar|Recolher/)

  await resumo.get('.resumo-titulo').trigger('click')
  expect(resumo.attributes('aria-expanded')).toBe('false')
  expect(pagina.find('#ofx-edicao-0').exists()).toBe(false)

  await resumo.get('.valor').trigger('click')
  expect(resumo.attributes('aria-expanded')).toBe('true')
  expect(document.activeElement).toBe(pagina.get('select').element)

  await pagina.get('textarea').setValue('Padaria revisada')
  await pagina.get('textarea').trigger('click')
  expect(resumo.attributes('aria-expanded')).toBe('true')

  await indicador.trigger('click')
  await resumo.get('time').trigger('click')
  expect(pagina.get<HTMLTextAreaElement>('textarea').element.value).toBe('Padaria revisada')
})

it('envia o OFX, permite editar os dados e finaliza depois de informar a categoria', async () => {
  const { pagina, router } = await abrirRevisao()
  const envio = requisitar.mock.calls.find(([url]) => url === importacao)?.[1]
  expect(envio?.headers).toMatchObject({
    'X-CSRF-TOKEN': 'token-teste',
    'Accept-Language': 'pt-BR',
  })
  expect(envio?.headers).not.toHaveProperty('Content-Type')
  expect(envio?.body).toBeInstanceOf(FormData)
  expect((envio?.body as FormData | undefined)?.get('arquivo')).toBeInstanceOf(File)
  expect(pagina.get('h1').text()).toBe('Transações a inserir')
  expect(pagina.text()).toContain('meu-extrato.ofx')
  expect(pagina.text()).not.toContain('Filtros')
  expect(pagina.get<HTMLButtonElement>('button[type=submit]').element.disabled).toBe(true)

  const seletorCategoria = pagina.get('select')
  expect(seletorCategoria.findAll('option').map((opcao) => opcao.text())).toEqual([
    'Selecione uma categoria',
    'Água (inativa)',
    'Alimentação',
    'Transporte',
  ])
  await seletorCategoria.setValue(7)
  const campoData = pagina.get<HTMLInputElement>('#ofx-data-0')
  expect(campoData.element.value).toBe('10/12/2026')
  await pagina.get('[aria-label="Abrir calendário"]').trigger('click')
  expect(mostrarCalendario).toHaveBeenCalledOnce()
  await pagina.get('input[type="date"]').setValue('2026-12-11')
  expect(campoData.element.value).toBe('11/12/2026')
  await campoData.setValue('31/02/2026')
  await campoData.trigger('blur')
  expect(campoData.attributes('aria-invalid')).toBe('true')
  expect(pagina.get<HTMLButtonElement>('button[type=submit]').element.disabled).toBe(true)
  await campoData.setValue('09122026')
  await campoData.trigger('blur')
  expect(campoData.element.value).toBe('09/12/2026')
  expect(pagina.get('time[datetime="2026-12-09"]').text()).toBe('09/12/2026')
  await pagina.get('textarea').setValue('Padaria revisada')
  await pagina.get('input[inputmode=decimal]').setValue('20,40')
  expect(pagina.get<HTMLButtonElement>('button[type=submit]').element.disabled).toBe(false)
  await pagina.get('form').trigger('submit')
  await flushPromises()

  const gravacao = requisitar.mock.calls.find(
    ([url]) => url === `${importacao}/lote-teste/finalizar`,
  )?.[1]
  expect(JSON.parse(String(gravacao?.body))).toEqual({
    transacoes: [
      { data: '2026-12-09', categoriaId: 7, descricao: 'Padaria revisada', valor: '-20.40' },
    ],
  })
  expect(revisaoOfx.value).toBeNull()
  expect(router.currentRoute.value.name).toBe('transacoes')
  expect(pagina.text()).toContain('Uma transação importada.')
  expect(pagina.find('dialog').exists()).toBe(false)
})

it('remove uma transação pendente e mantém os dados revisados das restantes', async () => {
  transacoesDoExtrato.push({ data: '2026-12-11', descricao: 'Mercado', valor: '-50.00' })
  const { pagina, router } = await abrirRevisao()
  await pagina.get('[aria-controls="ofx-edicao-1"]').trigger('click')
  await pagina.get('select').setValue(7)
  await pagina.get('textarea').setValue('Mercado revisado')

  await pagina.get('[aria-label="Remover lançamento Padaria"]').trigger('click')
  expect(pagina.findAll('.revisao-lista > li')).toHaveLength(1)
  expect(pagina.get<HTMLTextAreaElement>('textarea').element.value).toBe('Mercado revisado')
  expect(document.activeElement).toBe(pagina.get('#ofx-remover-1').element)
  expect(pagina.get('.revisao-rodape [role="status"]').text()).toBe('1 de 1 transações prontas')
  expect(pagina.get<HTMLButtonElement>('button[type=submit]').element.disabled).toBe(false)

  await pagina.get('form').trigger('submit')
  await flushPromises()
  const gravacao = requisitar.mock.calls.find(
    ([url]) => url === `${importacao}/lote-teste/finalizar`,
  )?.[1]
  expect(JSON.parse(String(gravacao?.body))).toEqual({
    transacoes: [
      { data: '2026-12-11', categoriaId: 7, descricao: 'Mercado revisado', valor: '-50.00' },
    ],
    indicesRemovidos: [0],
  })
  expect(router.currentRoute.value.name).toBe('transacoes')
})

it('mostra a revisão vazia ao remover a última transação', async () => {
  const { pagina } = await abrirRevisao()

  await pagina.get('[aria-label="Remover lançamento Padaria"]').trigger('click')

  expect(pagina.get('[role="status"]').text()).toBe('Nenhuma transação para inserir.')
  expect(pagina.find('button[type=submit]').exists()).toBe(false)
  expect(pagina.get('a.voltar').text()).toContain('Voltar para Transações')
})

it('mantém os dados ao cancelar a volta e limpa a revisão ao confirmar', async () => {
  const { pagina, router } = await abrirRevisao()
  await pagina.get('textarea').setValue('Alteração em andamento')
  await pagina.get('a.voltar').trigger('click')
  await flushPromises()
  expect(pagina.get('dialog').text()).toContain('Descartar as transações a inserir?')

  await pagina.get('dialog .form-actions .secondary').trigger('click')
  expect(pagina.get<HTMLTextAreaElement>('textarea').element.value).toBe('Alteração em andamento')
  expect(router.currentRoute.value.name).toBe('transacoes-a-inserir')

  await pagina.get('a.voltar').trigger('click')
  await flushPromises()
  await pagina.get('dialog .form-actions .danger').trigger('click')
  await flushPromises()

  expect(requisitar).toHaveBeenCalledWith(
    `${importacao}/lote-teste`,
    expect.objectContaining({ method: 'DELETE' }),
  )
  expect(requisitar.mock.calls.some(([url]) => String(url).endsWith('/finalizar'))).toBe(false)
  expect(revisaoOfx.value).toBeNull()
  expect(router.currentRoute.value.name).toBe('transacoes')
})
