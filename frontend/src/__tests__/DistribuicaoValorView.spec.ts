import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '../i18n'
import type { DistribuicaoValor } from '../services/distribuicaoValor'
import DistribuicaoValorView from '../views/DistribuicaoValorView.vue'

const rota = '/api/distribuicao-valor'
const transporte = { id: 1, nome: 'Transporte', valor: '0.06' }
const inicial: DistribuicaoValor = {
  valorDistribuir: '1800.00',
  considerarDizimo: false,
  dizimo: '0.00',
  totalGastos: '0.06',
  restante: '1799.94',
  gastos: [transporte],
}
const zerada: DistribuicaoValor = {
  valorDistribuir: '0.00',
  considerarDizimo: false,
  dizimo: '0.00',
  totalGastos: '0.00',
  restante: '0.00',
  gastos: [{ ...transporte, valor: '0.00' }],
}
const requisitar = vi.fn<typeof fetch>()
let pagina: VueWrapper | undefined
let distribuicao: DistribuicaoValor

function responderEscrita(resposta: Response) {
  requisitar
    .mockResolvedValueOnce(Response.json({ headerName: 'X-CSRF-TOKEN', token: 'teste' }))
    .mockResolvedValueOnce(resposta)
}

async function montar() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/distribuicao-valor', component: DistribuicaoValorView },
      { path: '/login', name: 'login', component: { template: '<div />' } },
    ],
  })
  await router.push('/distribuicao-valor')
  pagina = mount(DistribuicaoValorView, {
    attachTo: document.body,
    global: { plugins: [i18n, router] },
  })
  await flushPromises()
  return { tela: pagina, router }
}

beforeAll(() => {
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
  distribuicao = inicial
  requisitar.mockReset().mockImplementation(async (url, opcoes) => {
    if (url === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'teste' })
    if (url === rota && !opcoes?.method) return Response.json(distribuicao)
    return new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  pagina?.unmount()
  pagina = undefined
  vi.unstubAllGlobals()
})

it('mostra a prévia arredondada aos centavos e salva a configuração com a sessão atual', async () => {
  const { tela } = await montar()
  const campo = tela.get<HTMLInputElement>('#valor-distribuir')
  expect(campo.element.value).toBe('1.800,00')
  await campo.setValue('0,05')
  await tela.get('input[type="checkbox"]').setValue(true)
  expect(tela.get('.total').text()).toMatch(/Dízimo.*0,01/)
  expect(tela.get('.total-restante .negativo').text()).toMatch(/-R\$\s*0,02/)

  responderEscrita(
    Response.json({
      ...inicial,
      valorDistribuir: '0.05',
      considerarDizimo: true,
      dizimo: '0.01',
      restante: '-0.02',
    }),
  )
  await tela.get('form').trigger('submit')
  await flushPromises()

  expect(requisitar).toHaveBeenCalledWith(
    rota,
    expect.objectContaining({
      method: 'PUT',
      headers: expect.objectContaining({ 'Accept-Language': 'pt-BR', 'X-CSRF-TOKEN': 'teste' }),
      body: JSON.stringify({ valorDistribuir: '0.05', considerarDizimo: true }),
    }),
  )
  expect(tela.get('[role="status"]').text()).toBe('Distribuição salva.')
})

it('salva e edita gastos sem descartar a alteração local do valor a distribuir', async () => {
  const { tela } = await montar()
  await tela.get('#valor-distribuir').setValue('2.000,10')
  await tela.get('.novo-gasto').trigger('click')
  const novo = tela.get('dialog form')
  const nome = novo.get('input[maxlength="100"]')
  const valor = novo.get('input[inputmode="decimal"]')
  await nome.setValue('  Cursos  ')
  await valor.setValue('0,001')
  await novo.trigger('submit')
  expect(tela.get('dialog [role="alert"]').text()).toContain('duas casas decimais')
  expect(requisitar).not.toHaveBeenCalledWith(`${rota}/gastos`, expect.anything())

  const cursos = { id: 2, nome: 'Cursos', valor: '12.50' }
  distribuicao = {
    ...inicial,
    gastos: [transporte, cursos],
    totalGastos: '12.56',
    restante: '1787.44',
  }
  responderEscrita(Response.json(cursos, { status: 201 }))
  await valor.setValue('12,50')
  await novo.trigger('submit')
  await flushPromises()
  expect(requisitar).toHaveBeenCalledWith(
    `${rota}/gastos`,
    expect.objectContaining({
      method: 'POST',
      body: JSON.stringify({ nome: 'Cursos', valor: '12.50' }),
    }),
  )
  expect(tela.get<HTMLInputElement>('#valor-distribuir').element.value).toBe('2.000,10')
  expect(tela.get('.total-restante').text()).toMatch(/1\.987,54/)

  await tela.get('[aria-label="Editar Cursos"]').trigger('click')
  const editar = tela.get('dialog form')
  expect(editar.get<HTMLInputElement>('input').element.value).toBe('Cursos')
  await editar.get<HTMLInputElement>('input[inputmode="decimal"]').setValue('10,50')
  const editado = { ...cursos, valor: '10.50' }
  distribuicao = {
    ...distribuicao,
    gastos: [transporte, editado],
    totalGastos: '10.56',
    restante: '1789.44',
  }
  responderEscrita(Response.json(editado))
  await editar.trigger('submit')
  await flushPromises()
  expect(requisitar).toHaveBeenCalledWith(
    `${rota}/gastos/2`,
    expect.objectContaining({
      method: 'PUT',
      body: JSON.stringify({ nome: 'Cursos', valor: '10.50' }),
    }),
  )
  expect(tela.get('tbody').text()).toMatch(/Cursos.*10,50/)
})

it('pede confirmação no zeramento, mantém os gastos e permite excluir um item', async () => {
  const { tela } = await montar()
  await tela.get('#valor-distribuir').setValue('12,50')
  await tela.get('input[type="checkbox"]').setValue(true)
  await tela.get('.botao-zerar').trigger('click')
  expect(tela.get('dialog[open] h2').text()).toBe('Zerar tudo?')
  await tela.get('dialog .form-actions .secondary').trigger('click')
  expect(requisitar).not.toHaveBeenCalledWith(`${rota}/zerar-tudo`, expect.anything())

  await tela.get('.botao-zerar').trigger('click')
  distribuicao = zerada
  responderEscrita(new Response(null, { status: 204 }))
  await tela.get('dialog .danger').trigger('click')
  await flushPromises()
  expect(requisitar).toHaveBeenCalledWith(
    `${rota}/zerar-tudo`,
    expect.objectContaining({ method: 'POST' }),
  )
  expect(tela.get<HTMLInputElement>('#valor-distribuir').element.value).toBe('0,00')
  expect(tela.get<HTMLInputElement>('input[type="checkbox"]').element.checked).toBe(false)
  expect(tela.get('tbody').text()).toMatch(/Transporte.*0,00/)

  await tela.get('[aria-label="Excluir Transporte"]').trigger('click')
  expect(tela.get('dialog').text()).toContain('Excluir o gasto “Transporte”?')
  distribuicao = { ...zerada, gastos: [] }
  responderEscrita(new Response(null, { status: 204 }))
  await tela.get('dialog .danger').trigger('click')
  await flushPromises()
  expect(requisitar).toHaveBeenCalledWith(
    `${rota}/gastos/1`,
    expect.objectContaining({ method: 'DELETE' }),
  )
  expect(tela.text()).toContain('Nenhum gasto cadastrado.')
})

it('oferece nova tentativa após erro de leitura e redireciona quando a sessão expira', async () => {
  requisitar.mockResolvedValueOnce(
    Response.json({ detail: 'Distribuição indisponível.' }, { status: 404 }),
  )
  const { tela, router } = await montar()
  expect(tela.get('[role="alert"]').text()).toBe('Distribuição indisponível.')
  await tela.get('.falha-carregamento button').trigger('click')
  await flushPromises()
  expect(tela.get<HTMLInputElement>('#valor-distribuir').element.value).toBe('1.800,00')

  await tela.get('#valor-distribuir').setValue('1,00')
  requisitar.mockResolvedValueOnce(Response.json({ detail: 'Sessão expirada.' }, { status: 401 }))
  await tela.get('form').trigger('submit')
  await flushPromises()
  expect(router.currentRoute.value.fullPath).toBe('/login?sessao=expirada')
})
