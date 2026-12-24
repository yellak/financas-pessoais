import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '@/i18n'
import type { PaginaTransacoes, Transacao } from '../services/transacoes'
import TransacoesView from '../views/TransacoesView.vue'

const compra: Transacao = {
  id: 2,
  usuarioId: 1,
  descricao: 'Compra no mercado',
  categoriaId: 7,
  data: '2026-11-30',
  valor: -125.9,
}
const receita: Transacao = {
  id: 1,
  usuarioId: 1,
  descricao: 'Pagamento recebido',
  categoriaId: 8,
  data: '2026-11-29',
  valor: 1500,
}
const categorias = [
  { id: 7, nome: 'Mercado', descricao: null, ativa: true },
  { id: 8, nome: 'Trabalho', descricao: null, ativa: false },
]
const requisitar = vi.fn<typeof fetch>()
let wrapper: VueWrapper | undefined

function rotaPagina(pagina: number) {
  return `/api/transacoes?pagina=${pagina}&ordenarPor=DATA&direcao=DESC`
}

function respostaPagina(
  itens: Transacao[],
  pagina = 0,
  totalPaginas = 1,
  saldo: PaginaTransacoes['saldo'] = { data: '2026-11-30', valor: '1374.10', atual: true },
  variacaoSaldo: PaginaTransacoes['variacaoSaldo'] = null,
) {
  return Response.json({
    itens,
    pagina,
    tamanho: 20,
    totalElementos: itens.length,
    totalPaginas,
    saldo,
    variacaoSaldo,
  })
}

async function montar(caminho = '/transacoes') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/transacoes', component: TransacoesView },
      { path: '/categorias', component: { template: '<div />' } },
      { path: '/login', name: 'login', component: { template: '<div />' } },
    ],
  })
  await router.push(caminho)
  wrapper = mount(TransacoesView, { attachTo: document.body, global: { plugins: [router, i18n] } })
  await flushPromises()
  return wrapper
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
  requisitar.mockReset()
  requisitar.mockImplementation(async (rota, opcoes) => {
    if (rota === '/api/categorias') return Response.json(categorias)
    if (rota === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' })
    if (rota === rotaPagina(0)) return respostaPagina([compra, receita])
    if (rota === '/api/transacoes/2') return Response.json(compra)
    if (rota === '/api/transacoes/1') return Response.json(receita)
    if (rota === '/api/transacoes' && opcoes?.method === 'POST') {
      return Response.json(compra, { status: 201 })
    }
    return new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('Transações', () => {
  it('abre o cadastro quando recebe a ação do dashboard', async () => {
    const pagina = await montar('/transacoes?acao=nova')
    expect(pagina.get('dialog[open] h2').text()).toBe('Nova transação')
    expect(pagina.find('dialog form').exists()).toBe(true)
    expect(pagina.vm.$router.currentRoute.value.fullPath).toBe('/transacoes')
  })

  it('agrupa os lançamentos do mesmo dia e mantém a ordem, as categorias e os sinais', async () => {
    const outraCompra = { ...compra, id: 3, descricao: 'Compra na padaria', valor: -25 }
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === rotaPagina(0)) return respostaPagina([outraCompra, compra, receita])
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()
    expect(requisitar).toHaveBeenCalledWith(rotaPagina(0), expect.any(Object))
    const dias = pagina.findAll('.transaction-day')
    expect(dias.map((dia) => dia.get('h3 time').text())).toEqual(['30/11/2026', '29/11/2026'])
    expect(dias[0]!.findAll('.transaction-item h4').map((item) => item.text())).toEqual([
      outraCompra.descricao,
      compra.descricao,
    ])
    expect(dias[1]!.get('.transaction-item h4').text()).toBe(receita.descricao)
    expect(dias[0]!.get('.transaction-list').text()).toContain('Mercado')
    expect(dias[0]!.get('time').attributes('datetime')).toBe('2026-11-30')
    expect(pagina.findAll('.transaction-amount.negative')[1]!.text()).toMatch(/^-R\$\s*125,90$/)
    expect(pagina.get('.transaction-amount:not(.negative)').text()).toMatch(/^\+R\$\s*1\.500,00$/)
  })

  it('aplica vários filtros, mantém as condições na paginação e permite limpar a busca', async () => {
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === '/api/transacoes/busca') {
        const { pagina } = JSON.parse(String(opcoes?.body))
        return respostaPagina(pagina === 0 ? [compra] : [receita], pagina, 2)
      }
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    const adicionar = filtros.get('button[type="button"]')

    await adicionar.trigger('click')
    const primeira = filtros.get('[aria-label="Filtro 1"]')
    expect(primeira.find('input[type="date"]').exists()).toBe(true)
    await primeira.findAll('select')[0]!.setValue('CATEGORIA')
    expect(
      primeira
        .findAll('select')[1]!
        .findAll('option')
        .map((option) => option.text()),
    ).toEqual(['Igual', 'Contém'])
    await primeira.findAll('select')[1]!.setValue('CONTEM')
    await primeira.get('input[type="text"]').setValue('Mercado')

    await adicionar.trigger('click')
    const segunda = filtros.get('[aria-label="Filtro 2"]')
    await segunda.findAll('select')[0]!.setValue('VALOR')
    await segunda.findAll('select')[1]!.setValue('MAIOR_OU_IGUAL')
    await segunda.get('input[type="checkbox"]').setValue(true)
    await segunda.get('input[type="text"]').setValue('-25,50')

    const esperado = [
      { campo: 'CATEGORIA', negar: false, operacao: 'CONTEM', valor: 'Mercado' },
      { campo: 'VALOR', negar: true, operacao: 'MAIOR_OU_IGUAL', valor: '-25.50' },
    ]
    await filtros.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/busca',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token-teste' }),
        body: JSON.stringify({ pagina: 0, ordenarPor: 'DATA', direcao: 'DESC', filtros: esperado }),
      }),
    )
    expect(pagina.findAll('.transaction-item')).toHaveLength(1)
    expect(pagina.get('.transaction-day-heading time').attributes('datetime')).toBe(compra.data)

    await pagina.get('nav button:last-child').trigger('click')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/busca',
      expect.objectContaining({
        body: JSON.stringify({ pagina: 1, ordenarPor: 'DATA', direcao: 'DESC', filtros: esperado }),
      }),
    )
    expect(pagina.get('.transaction-day-heading time').attributes('datetime')).toBe(receita.data)

    await filtros.get('[aria-label="Remover filtro 2"]').trigger('click')
    await filtros.get('[aria-label="Remover filtro 1"]').trigger('click')
    await filtros.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenLastCalledWith(rotaPagina(0), expect.any(Object))
    expect(pagina.findAll('.transaction-item')).toHaveLength(2)
  })

  it('sugere todas as categorias em Igual, busca pelo meio do nome e aplica a opção escolhida', async () => {
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === '/api/transacoes/busca') return respostaPagina([compra])
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    await filtros.get('button[type="button"]').trigger('click')
    await filtros.get('select').setValue('CATEGORIA')

    const campo = filtros.get<HTMLInputElement>('[role="combobox"]')
    await campo.trigger('focus')
    expect(filtros.findAll('[role="option"]').map((item) => item.text())).toEqual([
      'Mercado',
      'Trabalho',
    ])
    await filtros.findAll('[role="option"]')[1]!.trigger('click')
    expect(campo.element.value).toBe('Trabalho')
    await campo.trigger('click')
    expect(filtros.findAll('[role="option"]')).toHaveLength(2)
    await campo.setValue('xyz')
    expect(filtros.get('[role="status"]').text()).toBe('Nenhuma categoria encontrada.')

    await campo.setValue('ADO')
    expect(filtros.findAll('[role="option"]').map((item) => item.text())).toEqual(['Mercado'])
    await filtros.trigger('submit')
    expect(filtros.get('[role="alert"]').text()).toBe(
      'Selecione uma categoria ou digite seu nome completo.',
    )
    expect(requisitar).not.toHaveBeenCalledWith('/api/transacoes/busca', expect.anything())

    await campo.trigger('keydown', { key: 'ArrowDown' })
    expect(campo.attributes('aria-activedescendant')).toBe(
      filtros.get('[role="option"]').attributes('id'),
    )
    await campo.trigger('keydown', { key: 'Enter' })
    expect(campo.element.value).toBe('Mercado')
    expect(campo.attributes('aria-expanded')).toBe('false')
    expect(filtros.find('[role="alert"]').exists()).toBe(false)

    await filtros.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/busca',
      expect.objectContaining({
        body: JSON.stringify({
          pagina: 0,
          ordenarPor: 'DATA',
          direcao: 'DESC',
          filtros: [{ campo: 'CATEGORIA', negar: false, operacao: 'IGUAL', valor: 'Mercado' }],
        }),
      }),
    )
  })

  it('lista grupos orçamentários, busca pelo meio do nome e envia o grupo escolhido', async () => {
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === '/api/grupos-orcamentarios') {
        return Response.json([
          { id: 7, nome: 'Fixos', categorias: [] },
          { id: 8, nome: 'Diversos', categorias: [] },
        ])
      }
      if (rota === '/api/transacoes/busca') return respostaPagina([compra])
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    expect(requisitar).not.toHaveBeenCalledWith('/api/grupos-orcamentarios', expect.anything())
    await filtros.get('button[type="button"]').trigger('click')
    await filtros.get('select').setValue('GRUPO_ORCAMENTARIO')
    await flushPromises()

    const campo = filtros.get<HTMLInputElement>('[role="combobox"]')
    await campo.trigger('focus')
    const lista = filtros.get('[aria-label="Grupos orçamentários disponíveis"]')
    expect(lista.findAll('[role="option"]').map((item) => item.text())).toEqual([
      'Diversos',
      'Fixos',
    ])
    await campo.setValue('VERS')
    const opcao = lista.get('[role="option"]')
    expect(lista.findAll('[role="option"]')).toHaveLength(1)
    expect(opcao.text()).toBe('Diversos')
    await opcao.trigger('click')
    await filtros.trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/busca',
      expect.objectContaining({
        body: JSON.stringify({
          pagina: 0,
          ordenarPor: 'DATA',
          direcao: 'DESC',
          filtros: [
            { campo: 'GRUPO_ORCAMENTARIO', negar: false, operacao: 'IGUAL', valor: 'Diversos' },
          ],
        }),
      }),
    )
  })

  it('pede o valor de um filtro vazio antes de consultar a API', async () => {
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    await filtros.get('button[type="button"]').trigger('click')
    await filtros.trigger('submit')

    expect(filtros.get('[role="alert"]').text()).toBe('Preencha o valor do filtro.')
    expect(filtros.get('input[aria-invalid="true"]').element).toBe(document.activeElement)
    expect(requisitar).not.toHaveBeenCalledWith('/api/transacoes/busca', expect.anything())
  })

  it('exibe o saldo retornado pela API e troca a data de referência com os filtros', async () => {
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === rotaPagina(0)) {
        return respostaPagina([compra, receita], 0, 1, {
          data: '2026-11-30',
          valor: '99999999999999999.91',
          atual: true,
        })
      }
      if (rota === '/api/transacoes/busca') {
        return respostaPagina(
          [],
          0,
          0,
          { data: '2026-11-28', valor: '-0.05', atual: false },
          {
            inicio: '2026-11-28',
            fim: '2026-11-28',
            valor: '0.00',
          },
        )
      }
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()

    expect(pagina.get('#titulo-saldo').text()).toBe('Saldo atual')
    expect(pagina.find('#titulo-variacao-saldo').exists()).toBe(false)
    expect(pagina.get<HTMLButtonElement>('.balance-panel button').element.disabled).toBe(false)
    expect(pagina.get('.balance-value.positive').text()).toMatch(
      /^R\$\s*99\.999\.999\.999\.999\.999,91$/,
    )

    const filtros = pagina.get('form.filters')
    await filtros.get('button[type="button"]').trigger('click')
    await filtros.get('input[type="date"]').setValue('2026-11-28')
    await filtros.trigger('submit')
    await flushPromises()

    expect(pagina.get('#titulo-saldo').text()).toBe('Saldo em 28/11/2026')
    expect(pagina.get('.balance-value.negative').text()).toMatch(/^-R\$\s*0,05$/)
    const variacao = pagina.get('[aria-labelledby="titulo-variacao-saldo"]')
    expect(variacao.get('h2').text()).toBe('Variação de saldo no período')
    expect(variacao.get('.balance-value').text()).toMatch(/^R\$\s*0,00$/)
    expect(variacao.get('.balance-note').text()).toBe('Em 28/11/2026')
    const editar = pagina.get<HTMLButtonElement>('.balance-panel button')
    expect(editar.element.disabled).toBe(true)
    await editar.trigger('click')
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(pagina.text()).toContain('Nenhuma transação atende aos filtros')

    await filtros.get('[aria-label="Remover filtro 1"]').trigger('click')
    await filtros.trigger('submit')
    await flushPromises()
    expect(pagina.get<HTMLButtonElement>('.balance-panel button').element.disabled).toBe(false)
    expect(pagina.find('#titulo-variacao-saldo').exists()).toBe(false)
  })

  it('usa a variação do período da API mesmo quando o extrato mostra apenas uma página', async () => {
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota !== '/api/transacoes/busca') return responderPadrao(rota, opcoes)
      const { pagina, filtros } = JSON.parse(String(opcoes?.body))
      return respostaPagina(
        pagina === 0 ? [compra] : [receita],
        pagina,
        2,
        undefined,
        filtros.length === 2 ? { inicio: '2026-11-29', fim: '2026-11-30', valor: '1374.10' } : null,
      )
    })
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    const adicionar = filtros.get('button[type="button"]')
    await adicionar.trigger('click')
    const primeiro = filtros.get('[aria-label="Filtro 1"]')
    await primeiro.findAll('select')[1]!.setValue('MAIOR')
    await primeiro.get('input[type="date"]').setValue('2026-11-28')
    await filtros.trigger('submit')
    await flushPromises()
    expect(pagina.find('#titulo-variacao-saldo').exists()).toBe(false)

    await adicionar.trigger('click')
    const segundo = filtros.get('[aria-label="Filtro 2"]')
    await segundo.findAll('select')[1]!.setValue('MENOR_OU_IGUAL')
    await segundo.get('input[type="date"]').setValue('2026-11-30')
    await filtros.trigger('submit')
    await flushPromises()
    const variacao = pagina.get('[aria-labelledby="titulo-variacao-saldo"]')
    expect(variacao.get('.balance-note').text()).toBe('De 29/11/2026 a 30/11/2026')
    expect(variacao.get('.balance-value.positive').text()).toMatch(/^\+R\$\s*1\.374,10$/)

    await pagina.get('nav button:last-child').trigger('click')
    await flushPromises()
    expect(pagina.get('.transaction-item h4').text()).toBe(receita.descricao)
    expect(variacao.get('.balance-value.positive').text()).toMatch(/^\+R\$\s*1\.374,10$/)
  })

  it('edita o saldo atual com centavos exatos e mantém filtros que não mudam a data de referência', async () => {
    let saldoAtual = '330.27'
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === '/api/transacoes/saldo-atual') {
        if (opcoes?.method === 'PUT') saldoAtual = JSON.parse(String(opcoes.body)).valor
        return Response.json({ valor: saldoAtual })
      }
      if (rota === '/api/transacoes/busca') {
        return respostaPagina([], 0, 0, { data: '2026-11-30', valor: saldoAtual, atual: true })
      }
      return responderPadrao(rota, opcoes)
    })
    const pagina = await montar()
    const filtros = pagina.get('form.filters')
    await filtros.get('button[type="button"]').trigger('click')
    await filtros.get('select').setValue('CATEGORIA')
    await filtros.get('input[type="text"]').setValue('Mercado')
    await filtros.trigger('submit')
    await flushPromises()

    await pagina.get('.balance-panel button').trigger('click')
    await flushPromises()
    const campo = pagina.get<HTMLInputElement>('dialog input')
    expect(campo.element.value).toBe('330,27')
    await campo.setValue('12,005')
    await pagina.get('dialog form').trigger('submit')
    expect(pagina.get('dialog [role="alert"]').text()).toContain('duas casas decimais')
    expect(requisitar).not.toHaveBeenCalledWith(
      '/api/transacoes/saldo-atual',
      expect.objectContaining({ method: 'PUT' }),
    )

    await campo.setValue('-12345678901234567,89')
    await pagina.get('dialog form').trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/saldo-atual',
      expect.objectContaining({
        method: 'PUT',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token-teste' }),
        body: '{"valor":"-12345678901234567.89"}',
      }),
    )
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(requisitar.mock.calls.filter(([rota]) => rota === '/api/transacoes/busca')).toHaveLength(
      2,
    )
    expect(pagina.get('#titulo-saldo').text()).toBe('Saldo atual')
    expect(pagina.get('.balance-value.negative').text()).toMatch(
      /^-R\$\s*12\.345\.678\.901\.234\.567,89$/,
    )
  })

  it('cadastra uma despesa por padrão e ignora o sinal digitado no campo', async () => {
    const pagina = await montar()
    await pagina.get('.page-heading button.primary').trigger('click')
    await pagina.get('#transacao-data').setValue(compra.data)
    await pagina.get('#transacao-categoria').setValue('7')
    await pagina.get('#transacao-descricao').setValue(compra.descricao)
    const sinal = pagina.get('.value-sign')
    expect(sinal.text()).toBe('-')
    expect(sinal.attributes('aria-pressed')).toBe('false')
    const valor = pagina.get<HTMLInputElement>('#transacao-valor')
    await valor.setValue('+125,90')
    expect(valor.element.value).toBe('125,90')
    expect(sinal.text()).toBe('-')
    await pagina.get('dialog form').trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token-teste' }),
        body: JSON.stringify({
          data: compra.data,
          categoriaId: 7,
          descricao: compra.descricao,
          valor: -125.9,
        }),
      }),
    )
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(pagina.get('.notice.success').text()).toBe('Transação cadastrada com sucesso.')
    expect(requisitar.mock.calls.filter(([rota]) => rota === rotaPagina(0))).toHaveLength(2)
  })

  it('consulta os detalhes da transação e preenche o formulário de edição', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Visualizar Compra no mercado"]').trigger('click')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith('/api/transacoes/2', expect.any(Object))
    expect(pagina.get('dialog dl').text()).toContain('Mercado')
    expect(pagina.get('dialog dl').text()).toContain('30/11/2026')
    await pagina.get('dialog [aria-label="Fechar janela"]').trigger('click')
    await pagina.get('[aria-label="Editar Compra no mercado"]').trigger('click')
    await flushPromises()

    const valor = pagina.get<HTMLInputElement>('#transacao-valor')
    const sinal = pagina.get('.value-sign')
    expect(valor.element.value).toBe('125,90')
    expect(pagina.find('.signed-value.negative').exists()).toBe(true)
    await sinal.trigger('click')
    expect(sinal.text()).toBe('+')
    expect(sinal.attributes('aria-pressed')).toBe('true')
    expect(valor.element.value).toBe('125,90')
    expect(pagina.find('.signed-value.negative').exists()).toBe(false)
    await valor.setValue('-20.50')
    expect(valor.element.value).toBe('20.50')
    await pagina.get('#transacao-categoria').setValue('8')
    await pagina.get('dialog form').trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/2',
      expect.objectContaining({
        method: 'PUT',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token-teste' }),
        body: JSON.stringify({
          data: compra.data,
          categoriaId: 8,
          descricao: compra.descricao,
          valor: 20.5,
        }),
      }),
    )
    expect(pagina.get('.notice.success').text()).toBe('Transação atualizada com sucesso.')
  })

  it('abre uma receita com sinal positivo e permite voltar para negativo', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Editar Pagamento recebido"]').trigger('click')
    await flushPromises()

    const sinal = pagina.get('.value-sign')
    expect(sinal.text()).toBe('+')
    await sinal.trigger('click')
    expect(sinal.text()).toBe('-')
    expect(pagina.get<HTMLInputElement>('#transacao-valor').element.value).toBe('1500,00')
  })

  it('confirma a exclusão, recarrega a lista e volta quando a última página fica vazia', async () => {
    let excluida = false
    const responderPadrao = requisitar.getMockImplementation()!
    requisitar.mockImplementation(async (rota, opcoes) => {
      if (rota === rotaPagina(0)) return respostaPagina([compra], 0, excluida ? 1 : 2)
      if (rota === rotaPagina(1))
        return respostaPagina(excluida ? [] : [receita], 1, excluida ? 1 : 2)
      if (rota === '/api/transacoes/1' && opcoes?.method === 'DELETE') {
        excluida = true
        return new Response(null, { status: 204 })
      }
      return responderPadrao(rota, opcoes)
    })

    const pagina = await montar()
    await pagina.get('nav button:last-child').trigger('click')
    await flushPromises()
    expect(pagina.get('nav [aria-live]').text()).toBe('Página 2 de 2')
    await pagina.get('[aria-label="Excluir Pagamento recebido"]').trigger('click')
    expect(excluida).toBe(false)
    await pagina.get('.delete-confirmation .danger').trigger('click')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      '/api/transacoes/1',
      expect.objectContaining({
        method: 'DELETE',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'token-teste' }),
      }),
    )
    expect(pagina.find('nav').exists()).toBe(false)
    expect(pagina.get('.transaction-item').text()).toContain(compra.descricao)
    expect(pagina.get('.notice.success').text()).toBe('Transação excluída com sucesso.')
  })
})
