import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '@/i18n'
import type { ListaPrevisoes, PrevisaoGasto } from '../services/previsoes'
import PrevisoesGastosView from '../views/PrevisoesGastosView.vue'

const rota = '/api/previsoes-gastos'
const compra: PrevisaoGasto = {
  id: 2,
  descricao: 'Compra no mercado',
  categoriaId: 7,
  categoriaNome: 'Mercado',
  grupoOrcamentarioId: null,
  grupoOrcamentarioNome: null,
  valorEstimado: '12.10',
}
const gasolina: PrevisaoGasto = {
  id: 3,
  descricao: 'Gasolina',
  categoriaId: 8,
  categoriaNome: 'Transporte',
  grupoOrcamentarioId: null,
  grupoOrcamentarioNome: null,
  valorEstimado: '20.20',
}
const lista: ListaPrevisoes = {
  itens: [compra, gasolina],
  totalEstimado: '32.30',
  totaisPorCategoria: [
    { categoriaId: 8, nome: 'Transporte', totalEstimado: '20.20' },
    { categoriaId: 7, nome: 'Mercado', totalEstimado: '12.10' },
  ],
  totaisPorGrupoOrcamentario: [],
}
const vazia: ListaPrevisoes = {
  itens: [],
  totalEstimado: '0.00',
  totaisPorCategoria: [],
  totaisPorGrupoOrcamentario: [],
}
const grupo = { id: 7, nome: 'Essenciais', categorias: [] }
const categorias = [
  { id: 7, nome: 'Mercado', descricao: null, ativa: true },
  { id: 8, nome: 'Transporte', descricao: null, ativa: false },
]
const requisitar = vi.fn<typeof fetch>()
const responderLista = vi.fn<() => Response>()
const cabecalhosEscrita = expect.objectContaining({
  'Accept-Language': 'pt-BR',
  'X-CSRF-TOKEN': 'token-teste',
})
let wrapper: VueWrapper | undefined

async function montar() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/previsoes-gastos', component: PrevisoesGastosView },
      { path: '/categorias', component: { template: '<div />' } },
      { path: '/grupos-orcamentarios', component: { template: '<div />' } },
      { path: '/login', name: 'login', component: { template: '<div />' } },
    ],
  })
  await router.push('/previsoes-gastos')
  wrapper = mount(PrevisoesGastosView, {
    attachTo: document.body,
    global: { plugins: [i18n, router] },
  })
  await flushPromises()
  return { pagina: wrapper, router }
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
  responderLista.mockReset().mockImplementation(() => Response.json(lista))
  requisitar.mockReset().mockImplementation(async (url, opcoes) => {
    if (url === rota && !opcoes?.method) return responderLista()
    if (url === '/api/categorias') return Response.json(categorias)
    if (url === '/api/grupos-orcamentarios') return Response.json([grupo])
    if (url === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' })
    if (url === `${rota}/2` && opcoes?.method === 'DELETE')
      return new Response(null, { status: 204 })
    if (url === `${rota}/2`) return Response.json(compra)
    if (url === `${rota}/zerar-valores`) return new Response(null, { status: 204 })
    if (url === rota && opcoes?.method === 'POST') return Response.json(compra, { status: 201 })
    return new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.unstubAllGlobals()
})

describe('Previsão de Gastos', () => {
  it('usa os valores exatos da API na lista e abre os totais em uma popup acessível', async () => {
    const valor = '99999999999999999.99'
    responderLista.mockReturnValueOnce(
      Response.json({
        ...vazia,
        itens: [{ ...compra, valorEstimado: valor }],
        totalEstimado: valor,
        totaisPorCategoria: [{ categoriaId: 7, nome: 'Mercado', totalEstimado: valor }],
      }),
    )
    const { pagina } = await montar()
    expect(requisitar).toHaveBeenCalledWith(
      rota,
      expect.objectContaining({
        headers: expect.objectContaining({ 'Accept-Language': 'pt-BR' }),
      }),
    )
    expect(pagina.get('tbody').text()).toContain('99.999.999.999.999.999,99')
    expect(pagina.find('dialog').exists()).toBe(false)

    const verTotais = pagina.get('button[aria-haspopup="dialog"].secondary:not(.botao-zerar)')
    const botao = verTotais.element as HTMLButtonElement
    botao.focus()
    await verTotais.trigger('click')
    const popup = pagina.get('dialog[open]')
    const titulo = popup.get('h2')
    expect(titulo.text()).toBe('Totais da previsão')
    expect(popup.attributes('aria-labelledby')).toBe(titulo.attributes('id'))
    expect(titulo.element).toBe(document.activeElement)
    expect(popup.get('li').text()).toMatch(/Mercado.*99\.999\.999\.999\.999\.999,99/)
    expect(popup.get('.barra').attributes('style')).toContain('width: 100%')
    await popup.trigger('cancel')
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(document.activeElement).toBe(verTotais.element)
  })

  it('valida o formulário e envia o valor decimal como texto com CSRF', async () => {
    const { pagina } = await montar()
    await pagina.get('.novo-gasto').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    await formulario.get('textarea').setValue('  Nova compra  ')
    await formulario.get('select').setValue('categoria:7')
    await formulario.get('input').setValue('-1,00')
    await formulario.trigger('submit')
    expect(pagina.get('dialog [role="alert"]').text()).toContain('maior ou igual a zero')
    expect(requisitar).not.toHaveBeenCalledWith(rota, expect.objectContaining({ method: 'POST' }))

    await formulario.get('input').setValue('99999999999999999,99')
    await formulario.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      rota,
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({
          descricao: 'Nova compra',
          categoriaId: 7,
          valorEstimado: '99999999999999999.99',
        }),
        headers: cabecalhosEscrita,
      }),
    )
    expect(responderLista).toHaveBeenCalledTimes(2)
    expect(pagina.find('dialog').exists()).toBe(false)
  })

  it('consulta o item na edição, aceita zero e confirma a exclusão', async () => {
    const { pagina } = await montar()
    await pagina.get('[aria-label="Editar Compra no mercado"]').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    expect(formulario.get('input').element.value).toBe('12,10')
    expect(formulario.get('select option[value="categoria:8"]').text()).toBe('Transporte (inativa)')
    await formulario.get('input').setValue('0,00')
    await formulario.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/2`,
      expect.objectContaining({
        method: 'PUT',
        body: JSON.stringify({
          descricao: compra.descricao,
          categoriaId: 7,
          valorEstimado: '0.00',
        }),
        headers: cabecalhosEscrita,
      }),
    )

    await pagina.get('[aria-label="Excluir Compra no mercado"]').trigger('click')
    expect(pagina.get('dialog').text()).toContain('Excluir “Compra no mercado”?')
    responderLista.mockReturnValueOnce(Response.json(vazia))
    await pagina.get('dialog button.danger').trigger('click')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/2`,
      expect.objectContaining({
        method: 'DELETE',
        headers: cabecalhosEscrita,
      }),
    )
    expect(pagina.text()).toContain('Nenhum gasto previsto cadastrado')
    expect(pagina.find('tbody').exists()).toBe(false)
  })

  it('permite trocar uma categoria por um grupo com o mesmo ID e exibe totais separados', async () => {
    const despesaDoGrupo: PrevisaoGasto = {
      ...compra,
      categoriaId: null,
      categoriaNome: null,
      grupoOrcamentarioId: grupo.id,
      grupoOrcamentarioNome: grupo.nome,
    }
    const { pagina } = await montar()
    await pagina.get('[aria-label="Editar Compra no mercado"]').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    const seletor = formulario.get('select')
    expect(seletor.element.value).toBe('categoria:7')
    expect(seletor.findAll('optgroup').map((opcao) => opcao.attributes('label'))).toEqual([
      'Categorias',
      'Grupos orçamentários',
    ])
    await seletor.setValue('grupo:7')
    responderLista.mockReturnValueOnce(
      Response.json({
        ...lista,
        itens: [despesaDoGrupo, gasolina],
        totaisPorCategoria: [lista.totaisPorCategoria[0]],
        totaisPorGrupoOrcamentario: [
          { grupoOrcamentarioId: grupo.id, nome: grupo.nome, totalEstimado: '12.10' },
        ],
      }),
    )
    await formulario.trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/2`,
      expect.objectContaining({
        method: 'PUT',
        body: JSON.stringify({
          descricao: compra.descricao,
          grupoOrcamentarioId: 7,
          valorEstimado: '12.10',
        }),
      }),
    )
    expect(pagina.get('tbody').text()).toContain('Essenciais (grupo)')
    await pagina.get('.resumo button:last-child').trigger('click')
    const popup = pagina.get('dialog[open]')
    expect(popup.get('[aria-labelledby="previsao-totais-categorias"] li').text()).toContain(
      'Transporte',
    )
    expect(popup.get('[aria-labelledby="previsao-totais-grupos"] li').text()).toContain(
      'Essenciais',
    )
    expect(popup.get('.total-popup-valor').text()).toMatch(/32,30$/)
  })

  it('permite cadastrar em um grupo quando a conta ainda não tem categorias', async () => {
    const responder = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (url, opcoes) =>
      url === '/api/categorias' ? Response.json([]) : responder(url, opcoes),
    )
    const { pagina } = await montar()
    await pagina.get('.novo-gasto').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    expect(formulario.get('optgroup').attributes('label')).toBe('Grupos orçamentários')
    await formulario.get('textarea').setValue('Compras da semana')
    await formulario.get('select').setValue('grupo:7')
    await formulario.get('input').setValue('40,50')
    await formulario.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      rota,
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({
          descricao: 'Compras da semana',
          grupoOrcamentarioId: 7,
          valorEstimado: '40.50',
        }),
      }),
    )
  })

  it('zera valores após confirmação e recarrega itens e totais sem barras preenchidas', async () => {
    const { pagina } = await montar()
    await pagina.get('.botao-zerar').trigger('click')
    expect(requisitar).not.toHaveBeenCalledWith(`${rota}/zerar-valores`, expect.anything())
    responderLista.mockReturnValueOnce(
      Response.json({
        ...lista,
        itens: lista.itens.map((item) => ({ ...item, valorEstimado: '0.00' })),
        totalEstimado: '0.00',
        totaisPorCategoria: lista.totaisPorCategoria.map((total) => ({
          ...total,
          totalEstimado: '0.00',
        })),
      }),
    )
    await pagina.get('dialog button.danger').trigger('click')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/zerar-valores`,
      expect.objectContaining({
        method: 'POST',
        headers: cabecalhosEscrita,
      }),
    )
    expect(pagina.get('tbody').text()).toContain('Compra no mercado')
    expect(pagina.get('tbody').text()).toContain('Transporte')
    expect(pagina.findAll('.gasto-valor').every((celula) => celula.text().endsWith('0,00'))).toBe(
      true,
    )
    await pagina.get('.resumo button:last-child').trigger('click')
    const totais = pagina.findAll('dialog li')
    expect(totais).toHaveLength(2)
    expect(totais.every((total) => total.text().endsWith('0,00'))).toBe(true)
    expect(
      pagina
        .findAll('dialog .barra')
        .every((barra) => barra.attributes('style')?.includes('width: 0%')),
    ).toBe(true)
  })

  it('permite repetir a consulta e encaminha para o login quando a sessão expira', async () => {
    responderLista
      .mockReturnValueOnce(Response.json({ detail: 'Consulta indisponível.' }, { status: 400 }))
      .mockReturnValueOnce(new Response(null, { status: 401 }))
    const { pagina, router } = await montar()
    expect(pagina.get('[role="alert"]').text()).toBe('Consulta indisponível.')
    await pagina.get('.erro-lista button').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.sessao).toBe('expirada')
  })
})
