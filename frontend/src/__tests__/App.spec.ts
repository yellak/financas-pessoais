import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { createI18n } from 'vue-i18n'
import type { Plugin } from 'vue'
import App from '../App.vue'
import CapitalReservadoView from '../views/CapitalReservadoView.vue'
import CategoriasView from '../views/CategoriasView.vue'
import DashboardView from '../views/DashboardView.vue'
import DistribuicaoValorView from '../views/DistribuicaoValorView.vue'
import GruposOrcamentariosView from '../views/GruposOrcamentariosView.vue'
import OrcamentosMensaisView from '../views/OrcamentosMensaisView.vue'
import PrevisoesGastosView from '../views/PrevisoesGastosView.vue'
import TransacoesView from '../views/TransacoesView.vue'
import { inicializarTema } from '../theme'
import { i18n } from '@/i18n'
import type { PropositoReserva } from '../services/capitalReservado'
import type { AcompanhamentoOrcamento } from '../services/orcamentos'

let wrapper: VueWrapper | undefined

async function montar(
  caminho = '/',
  propositos: PropositoReserva[] = [],
  orcamentos: AcompanhamentoOrcamento[] = [],
  tradutor: Plugin = i18n,
) {
  vi.stubGlobal(
    'fetch',
    vi.fn((rota: string) => {
      if (rota.startsWith('/api/orcamentos-mensais/acompanhamento?')) {
        const competencia = new URLSearchParams(rota.split('?')[1]).get('competencia') ?? ''
        return Promise.resolve(
          Response.json(
            orcamentos.find((orcamento) => orcamento.competencia === competencia) ?? {
              competencia,
              orcamentoId: null,
              itens: [],
            },
          ),
        )
      }
      if (rota === '/api/orcamentos-mensais/7/acompanhamento/GRUPO_ORCAMENTARIO/1/transacoes') {
        return Promise.resolve(
          Response.json([
            {
              id: 1,
              data: '2026-11-12',
              descricao: 'Reembolso',
              categoriaNome: 'Mercado',
              valor: '10.50',
            },
            {
              id: 2,
              data: '2026-11-09',
              descricao: 'Compra',
              categoriaNome: 'Mercado',
              valor: '-120.50',
            },
          ]),
        )
      }
      if (rota.startsWith('/api/transacoes/resumo-mensal?')) {
        return Promise.resolve(
          Response.json({
            competencia: new URLSearchParams(rota.split('?')[1]).get('competencia'),
            saldoAtual: { data: '2026-12-10', valor: '35.00' },
            entradas: '25.00',
            saidas: '25.50',
            resultado: '-0.50',
            gastosPorCategoria: [{ id: 1, nome: 'Mercado', valor: '25.50' }],
          }),
        )
      }
      if (rota === '/api/distribuicao-valor') {
        return Promise.resolve(
          Response.json({
            valorDistribuir: '0.00',
            considerarDizimo: false,
            dizimo: '0.00',
            totalGastos: '0.00',
            restante: '0.00',
            gastos: [],
          }),
        )
      }
      return Promise.resolve(
        Response.json(
          rota.startsWith('/api/transacoes')
            ? { itens: [], pagina: 0, tamanho: 20, totalElementos: 0, totalPaginas: 0 }
            : rota === '/api/previsoes-gastos'
              ? {
                  itens: [],
                  totalEstimado: '0.00',
                  totaisPorCategoria: [],
                  totaisPorGrupoOrcamentario: [],
                }
              : rota === '/api/capital-reservado'
                ? {
                    propositos,
                    reservasPendentes: [],
                    resumo: {
                      propositos: {
                        totalReservado: '0.00',
                        totaisPorLocal: { RENDA_FIXA: '0.00', POUPANCA: '0.00' },
                      },
                      reservasPendentes: {
                        totalReservado: '0.00',
                        totaisPorLocal: { RENDA_FIXA: '0.00', POUPANCA: '0.00' },
                      },
                      valorEsperado: '0.00',
                    },
                  }
                : [],
        ),
      )
    }),
  )
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', redirect: '/dashboard' },
      { path: '/dashboard', name: 'dashboard', component: DashboardView },
      { path: '/categorias', component: CategoriasView },
      { path: '/transacoes', name: 'transacoes', component: TransacoesView },
      { path: '/previsoes-gastos', component: PrevisoesGastosView },
      { path: '/distribuicao-valor', name: 'distribuicao-valor', component: DistribuicaoValorView },
      { path: '/orcamentos-mensais', name: 'orcamentos-mensais', component: OrcamentosMensaisView },
      { path: '/grupos-orcamentarios', component: GruposOrcamentariosView },
      { path: '/capital-reservado', name: 'capital-reservado', component: CapitalReservadoView },
      {
        path: '/capital-reservado/reservar',
        name: 'capital-reservado-reservar',
        component: CapitalReservadoView,
        props: { reservando: true },
      },
    ],
  })
  await router.push(caminho)
  await router.isReady()
  wrapper = mount(App, { attachTo: document.body, global: { plugins: [router, tradutor] } })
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
  localStorage.clear()
  inicializarTema()
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  document.body.innerHTML = ''
  localStorage.clear()
  delete document.documentElement.dataset.tema
  vi.unstubAllGlobals()
})

describe('App', () => {
  it('abre categorias a partir da página inicial', async () => {
    const pagina = await montar()

    expect(pagina.get('h1').text()).toBe('Dashboard')
    expect(pagina.get('.brand + .brand-tagline').text()).toBe('SEU DINHEIRO, MAIS ORGANIZADO')
    expect(pagina.find('nav').exists()).toBe(false)
    const botao = pagina.get('[aria-label="Menu principal"]')
    expect(botao.attributes('aria-expanded')).toBe('false')

    await botao.trigger('click')
    expect(botao.attributes('aria-expanded')).toBe('true')
    expect(pagina.get('nav').attributes('id')).toBe(botao.attributes('aria-controls'))
    const categorias = pagina.get('nav a[href="/categorias"]')
    expect(categorias.text()).toBe('Categorias')
    await categorias.trigger('click')
    await flushPromises()

    expect(pagina.find('nav').exists()).toBe(false)
    expect(botao.element).toBe(document.activeElement)
    expect(pagina.get('h1').text()).toBe('Categorias')
    expect(pagina.text().match(/SEU DINHEIRO, MAIS ORGANIZADO/g)).toHaveLength(1)
  })

  it('volta para o dashboard pelo nome do aplicativo', async () => {
    const pagina = await montar('/categorias')
    await pagina.get('a.brand').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Dashboard')
    expect(pagina.text()).toContain('Resumo financeiro')
  })

  it('atualiza as métricas mensais ao mudar o mês e mostra o saldo de hoje', async () => {
    const pagina = await montar()
    const buscar = vi.mocked(fetch)
    const mes = pagina.get('input[type="month"]')

    await mes.setValue('2026-11')
    await flushPromises()

    expect(buscar).toHaveBeenCalledWith(
      '/api/transacoes/resumo-mensal?competencia=2026-11',
      expect.anything(),
    )
    expect(pagina.get('.saldo').text()).toContain('10/12/2026')
    expect(pagina.get('.metrica:last-child .negativo').text()).toBe('-R$\u00a00,50')
    expect(pagina.get('.lista-barras').text()).toContain('Mercado')
    expect(buscar.mock.calls.filter(([rota]) => rota === '/api/capital-reservado')).toHaveLength(1)
  })

  it('ordena o capital reservado do maior para o menor percentual de preenchimento', async () => {
    const localReserva = 'RENDA_FIXA'
    const pagina = await montar('/', [
      { id: 1, nome: 'Viagem', valorReservado: '500.00', valorEstimado: '1000.00', localReserva },
      { id: 2, nome: 'Curso', valorReservado: '240.00', valorEstimado: '200.00', localReserva },
      { id: 3, nome: 'Reserva', valorReservado: '130.00', valorEstimado: '100.00', localReserva },
      { id: 4, nome: 'Saúde', valorReservado: '-10.00', valorEstimado: '100.00', localReserva },
      { id: 5, nome: 'Sem meta', valorReservado: '500.00', valorEstimado: null, localReserva },
      { id: 6, nome: 'Meta zero', valorReservado: '500.00', valorEstimado: '0.00', localReserva },
    ])

    const reservado = pagina.get('[aria-labelledby="titulo-reservado"]')
    expect(reservado.findAll('.lista-barras li strong').map((item) => item.text())).toEqual([
      'Reserva',
      'Curso',
      'Viagem',
      'Saúde',
    ])
  })

  it('mostra os quatro limites mais usados do mês filtrado e abre todos no diálogo', async () => {
    const nomes = ['Essenciais', 'Mercado', 'Moradia', 'Transporte', 'Lazer']
    const itens: AcompanhamentoOrcamento['itens'] = nomes.map((nome, indice) => ({
      classificacao: {
        tipo: indice === 0 ? 'GRUPO_ORCAMENTARIO' : 'CATEGORIA',
        id: indice + 1,
        nome,
      },
      previsto: '100.00',
      realizado: `${110 - indice * 10}.00`,
      percentualUtilizado: `${110 - indice * 10}.00`,
      excedido: indice === 0,
    }))
    const pagina = await montar('/', [], [{ competencia: '2026-11', orcamentoId: 7, itens }])
    const mes = pagina.get('input[type="month"]')
    await mes.setValue('2026-11')
    await flushPromises()
    const orcamento = pagina.get('.orcamento-dashboard')
    expect(orcamento.findAll('.acompanhamento-lista li strong').map((item) => item.text())).toEqual(
      nomes.slice(0, 4),
    )
    expect(orcamento.text()).toContain('Limite excedido')
    expect(orcamento.text()).toContain('110,00%')
    expect(orcamento.get('button').text()).toBe('Ver todos')

    await orcamento.get('button').trigger('click')
    const janela = orcamento.get('dialog[open]')
    expect(janela.get('h2').text()).toBe('Orçamento de Novembro de 2026')
    expect(janela.findAll('.acompanhamento-lista li strong').map((item) => item.text())).toEqual(
      nomes,
    )
    expect(vi.mocked(fetch).mock.calls.some(([url]) => String(url).endsWith('/transacoes'))).toBe(
      false,
    )
    const primeiro = janela.get('button[aria-expanded="false"]')
    await primeiro.trigger('click')
    expect(primeiro.attributes('aria-expanded')).toBe('true')
    const detalhes = janela.get('.transacoes-orcamento')
    expect(detalhes.text()).toContain('Carregando transações')
    await flushPromises()
    expect(detalhes.get('time').text()).toBe('12/11/2026')
    expect(detalhes.findAll('li strong').map((item) => item.text())).toEqual([
      'Reembolso',
      'Compra',
    ])
    expect(detalhes.findAll('.valor').map((item) => item.text().replace(/\s/g, ''))).toEqual([
      '+R$10,50',
      '-R$120,50',
    ])
    expect(detalhes.find('button').exists()).toBe(false)
    const segundo = janela.get('button[aria-expanded="false"]')
    await segundo.trigger('click')
    await flushPromises()
    expect(primeiro.attributes('aria-expanded')).toBe('false')
    expect(segundo.attributes('aria-expanded')).toBe('true')
    expect(janela.get('.transacoes-orcamento').text()).toContain('Nenhuma transação neste mês')
    await segundo.trigger('click')
    expect(janela.find('.transacoes-orcamento').exists()).toBe(false)
    await janela.get('[aria-label="Fechar janela"]').trigger('click')

    await mes.setValue('2026-12')
    await flushPromises()
    expect(orcamento.text()).toContain('Nenhum orçamento cadastrado para este mês.')
    expect(orcamento.find('.acompanhamento-lista').exists()).toBe(false)
    expect(orcamento.find('dialog').exists()).toBe(false)
  })

  it('permite fechar o menu pelo próprio botão', async () => {
    const pagina = await montar()
    const botao = pagina.get('[aria-label="Menu principal"]')

    await botao.trigger('click')
    await botao.trigger('click')

    expect(pagina.find('nav').exists()).toBe(false)
    expect(botao.attributes('aria-expanded')).toBe('false')
  })

  it('fecha com Esc e devolve o foco ao botão', async () => {
    const pagina = await montar()
    const botao = pagina.get('[aria-label="Menu principal"]')
    await botao.trigger('click')
    expect(pagina.get('nav a').element).toBe(document.activeElement)

    await pagina.get('nav a').trigger('keydown', { key: 'Escape' })

    expect(pagina.find('nav').exists()).toBe(false)
    expect(botao.element).toBe(document.activeElement)
  })

  it('fecha ao clicar fora do menu', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')

    document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }))
    await flushPromises()

    expect(pagina.find('nav').exists()).toBe(false)
    expect(pagina.get('[aria-label="Menu principal"]').attributes('aria-expanded')).toBe('false')
  })

  it('fecha quando o teclado leva o foco para fora do menu', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    const importar = pagina.get('.acoes-dashboard button')

    ;(importar.element as HTMLButtonElement).focus()
    await flushPromises()

    expect(pagina.find('nav').exists()).toBe(false)
    expect(importar.element).toBe(document.activeElement)
  })

  it('separa Dashboard no topo, ordena as demais telas e expande as escolhas de Tema', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')

    const opcoes = pagina.findAll('nav > ul > li').map((item) => item.get('a, button').text())
    expect(opcoes).toEqual([
      'Dashboard',
      'Capital Reservado',
      'Categorias',
      'Distribuição de valor',
      'Grupo Orçamentário',
      'Orçamento Mensal',
      'Previsão de Gastos',
      'Transações',
      'Tema',
    ])
    expect(pagina.get('nav > ul > li:first-child').classes()).toContain('app-menu-dashboard')
    expect(pagina.get('nav > ul > li:last-child').classes()).toContain('app-menu-theme')
    expect(pagina.find('fieldset').exists()).toBe(false)
    const tema = pagina.get('nav button')
    await tema.trigger('click')

    expect(tema.attributes('aria-expanded')).toBe('true')
    expect(pagina.get('fieldset').attributes('id')).toBe(tema.attributes('aria-controls'))
    expect(pagina.get('fieldset').attributes('aria-label')).toBe('Tema da aplicação')
    expect(pagina.findAll('fieldset label').map((opcao) => opcao.text())).toEqual([
      'Azul bebê',
      'Azul bebê escuro',
      'Verde',
      'Chumbo',
    ])
    expect((pagina.get('input[value="azul-bebe"]').element as HTMLInputElement).checked).toBe(true)
    expect(pagina.get('input[value="azul-bebe"]').element).toBe(document.activeElement)

    await tema.trigger('click')
    expect(pagina.find('fieldset').exists()).toBe(false)
    expect(pagina.find('nav').exists()).toBe(true)
  })

  it('reordena os links pelos rótulos e pela colação do idioma ativo', async () => {
    const portugues = i18n.global.getLocaleMessage('pt-BR')
    const tradutor = createI18n<typeof portugues, 'pt-BR' | 'sv-SE', false>({
      legacy: false,
      locale: 'pt-BR',
      messages: {
        'pt-BR': portugues,
        'sv-SE': {
          ...portugues,
          dashboard: { ...portugues.dashboard, titulo: 'Översikt' },
          categorias: { ...portugues.categorias, titulo: 'Zoner' },
          previsoes: { ...portugues.previsoes, titulo: 'Årsöversikt' },
        },
      },
    })
    const pagina = await montar('/', [], [], tradutor)
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    tradutor.global.locale.value = 'sv-SE'
    await flushPromises()

    expect(pagina.get('nav a').text()).toBe('Översikt')
    expect(
      pagina
        .findAll('nav a')
        .slice(-2)
        .map((link) => link.text()),
    ).toEqual(['Zoner', 'Årsöversikt'])
    expect(pagina.get('nav li:last-child button').text()).toBe('Tema')
  })

  it('abre a previsão de gastos pelo menu principal', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav a[href="/previsoes-gastos"]').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Previsão de Gastos')
    expect(pagina.find('nav').exists()).toBe(false)
  })

  it('abre o orçamento mensal pelo menu principal', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav a[href="/orcamentos-mensais"]').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Orçamento Mensal')
    expect(pagina.text()).toContain('Nenhum orçamento cadastrado.')
  })

  it('abre a distribuição de valor pelo menu principal', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav a[href="/distribuicao-valor"]').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Distribuição de valor')
    expect(pagina.text()).toContain('Nenhum gasto cadastrado.')
  })

  it('abre os grupos orçamentários pelo menu principal', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav a[href="/grupos-orcamentarios"]').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Grupo Orçamentário')
    expect(pagina.text()).toContain('Nenhum grupo orçamentário cadastrado.')
  })

  it('abre Capital Reservado pelo menu e navega para Reservar e de volta', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav a[href="/capital-reservado"]').trigger('click')
    await flushPromises()

    expect(pagina.get('h1').text()).toBe('Capital Reservado')
    expect(pagina.text()).toContain('Nenhum propósito cadastrado.')
    await pagina.get('main a[href="/capital-reservado/reservar"]').trigger('click')
    await flushPromises()
    expect(pagina.get('h1').text()).toBe('Reservar')
    expect(pagina.text()).toContain('Cadastre um propósito antes de criar uma reserva.')
    await pagina.get('main a[href="/capital-reservado"]').trigger('click')
    await flushPromises()
    expect(pagina.get('h1').text()).toBe('Capital Reservado')
  })

  it.each(['verde', 'azul-bebe-escuro', 'chumbo'] as const)(
    'aplica o tema %s e conserva a seleção ao reabrir o menu',
    async (tema) => {
      const pagina = await montar()
      const menu = pagina.get('[aria-label="Menu principal"]')
      await menu.trigger('click')
      await pagina.get('nav button').trigger('click')
      const opcaoTema = `input[value="${tema}"]`
      await pagina.get(opcaoTema).setValue(true)

      expect(document.documentElement.dataset.tema).toBe(tema)
      expect(localStorage.getItem('financas-pessoais:tema')).toBe(tema)
      expect((pagina.get('input[value="azul-bebe"]').element as HTMLInputElement).checked).toBe(
        false,
      )
      expect(pagina.find('nav').exists()).toBe(true)
      expect(pagina.get('h1').text()).toBe('Dashboard')

      await pagina.get(opcaoTema).trigger('keydown', { key: 'Escape' })
      await menu.trigger('click')
      expect(pagina.find('fieldset').exists()).toBe(false)
      await pagina.get('nav button').trigger('click')
      expect((pagina.get(opcaoTema).element as HTMLInputElement).checked).toBe(true)
      await pagina.get('input[value="azul-bebe"]').setValue(true)

      expect(document.documentElement.dataset.tema).toBe('azul-bebe')
      expect(localStorage.getItem('financas-pessoais:tema')).toBe('azul-bebe')
    },
  )

  it('não fecha antes de registrar o clique no texto da opção de tema', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Menu principal"]').trigger('click')
    await pagina.get('nav button').trigger('click')
    const azul = pagina.get('input[value="azul-bebe"]').element as HTMLInputElement
    const textoVerde = pagina.get('input[value="verde"]').element.nextElementSibling as HTMLElement

    // O clique no label pode tirar o foco do radio antes de ativar a nova opção.
    azul.blur()
    await flushPromises()
    expect(pagina.find('nav').exists()).toBe(true)
    textoVerde.click()
    await flushPromises()

    expect(document.documentElement.dataset.tema).toBe('verde')
    expect(localStorage.getItem('financas-pessoais:tema')).toBe('verde')
    expect((pagina.get('input[value="verde"]').element as HTMLInputElement).checked).toBe(true)
    expect(pagina.find('nav').exists()).toBe(true)
  })
})
