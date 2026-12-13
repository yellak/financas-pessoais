import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { i18n } from '@/i18n'
import type {
  OrcamentoDespesa,
  OrcamentoMensal,
  OrcamentoMensalResumo,
} from '../services/orcamentos'
import OrcamentoMensalView from '../views/OrcamentoMensalView.vue'
import OrcamentosMensaisView from '../views/OrcamentosMensaisView.vue'

const rota = '/api/orcamentos-mensais'
const caminho = '/orcamentos-mensais'
const detalhe = rota + '/7'
const leitura = vi.fn<typeof fetch>()
const gravar = vi.fn<(url: string, opcoes: RequestInit) => Response>()
const resumo: OrcamentoMensalResumo = {
  id: 7,
  competencia: '2099-01',
  totalEntradas: '100.05',
  totalDespesas: '0.00',
  saldoPrevisto: '100.05',
}
const categoria = { id: 5, nome: 'Outros', descricao: null, ativa: true }
const grupo = { id: 5, nome: 'Essenciais', categorias: [categoria] }
const entrada = { id: 4, categoriaId: categoria.id, categoriaNome: categoria.nome, valor: '100.05' }
const despesaImportada: OrcamentoDespesa = {
  id: 18,
  categoriaId: categoria.id,
  categoriaNome: categoria.nome,
  grupoOrcamentarioId: null,
  grupoOrcamentarioNome: null,
  tipo: 'FIXO',
  valor: '20.00',
  percentual: null,
  valorInformado: '20.00',
  percentualInformado: null,
  itens: null,
}
let orcamento: OrcamentoMensal
let wrapper: VueWrapper | undefined

async function montar(pagina = caminho + '/7') {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: caminho, name: 'orcamentos-mensais', component: OrcamentosMensaisView },
      { path: caminho + '/:id', name: 'orcamento-mensal', component: OrcamentoMensalView },
      { path: '/login', name: 'login', component: { template: '<div />' } },
    ],
  })
  await router.push(pagina)
  wrapper = mount(RouterView, { attachTo: document.body, global: { plugins: [i18n, router] } })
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
  orcamento = { ...resumo, entradas: [entrada], despesas: [] }
  gravar.mockReset().mockImplementation(() => new Response(null, { status: 204 }))
  leitura.mockReset().mockImplementation(async (url, opcoes) => {
    if (url === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'csrf-teste' })
    if (typeof url !== 'string') throw new Error('Rota de teste inválida')
    if (opcoes?.method) return gravar(url, opcoes)
    if (url === '/api/categorias') {
      return Response.json([categoria, { ...categoria, id: 9, nome: 'Água' }])
    }
    if (url === '/api/grupos-orcamentarios') {
      return Response.json([grupo, { ...grupo, id: 9, nome: 'Água e luz' }])
    }
    if (url === rota) return Response.json([resumo, { ...resumo, id: 6, competencia: '2020-12' }])
    if (url === detalhe) return Response.json(orcamento)
    return new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', leitura)
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.unstubAllGlobals()
})

describe('Orçamento Mensal', () => {
  it('filtra por ano, abre a competência futura e conserva o filtro ao voltar', async () => {
    const { pagina, router } = await montar(caminho)
    expect(pagina.findAll('.orcamento')).toHaveLength(2)
    await pagina.get('select[name="ano"]').setValue('2099')
    await flushPromises()
    expect(pagina.findAll('.orcamento')).toHaveLength(1)
    expect(pagina.get('.orcamento').text()).toContain('Janeiro de 2099')
    expect(pagina.get('.orcamento').text()).toContain('Futuro')
    await pagina.get('.orcamento').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe(caminho + '/7?ano=2099')
    expect(pagina.get('h1').text()).toBe('Janeiro de 2099')
    await pagina.get('.voltar').trigger('click')
    await flushPromises()
    expect(pagina.get<HTMLSelectElement>('select[name="ano"]').element.value).toBe('2099')
    expect(pagina.findAll('.orcamento')).toHaveLength(1)
  })

  it('mantém o formulário aberto durante um conflito e navega após criar outro mês', async () => {
    const { pagina, router } = await montar(caminho)
    gravar.mockImplementationOnce(() =>
      Response.json(
        { detail: 'Já existe um orçamento para a competência 2099-01.' },
        { status: 409 },
      ),
    )
    await pagina.get('button[aria-haspopup="dialog"]').trigger('click')
    const formulario = pagina.get('dialog form')
    const seletorMes = formulario.get('select[name="mes"]')
    expect(seletorMes.findAll('option').map((opcao) => opcao.text())).toEqual([
      'Janeiro',
      'Fevereiro',
      'Março',
      'Abril',
      'Maio',
      'Junho',
      'Julho',
      'Agosto',
      'Setembro',
      'Outubro',
      'Novembro',
      'Dezembro',
    ])
    await seletorMes.setValue('01')
    await formulario.get('input[name="ano"]').setValue('2099')
    await formulario.trigger('submit')
    await flushPromises()
    expect(pagina.get('dialog [role="alert"]').text()).toContain('Já existe um orçamento')

    gravar.mockImplementationOnce(() => Response.json(orcamento, { status: 201 }))
    await seletorMes.setValue('02')
    await formulario.trigger('submit')
    await flushPromises()
    expect(gravar).toHaveBeenLastCalledWith(
      rota,
      expect.objectContaining({
        method: 'POST',
        body: '{"competencia":"2099-02"}',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'csrf-teste' }),
      }),
    )
    expect(router.currentRoute.value.fullPath).toBe(caminho + '/7')
  })

  it('cria um orçamento com os gastos previstos em uma única requisição', async () => {
    const { pagina, router } = await montar(caminho)
    gravar.mockImplementationOnce(() => {
      orcamento = { ...orcamento, totalDespesas: '20.00', despesas: [despesaImportada] }
      return Response.json(orcamento, { status: 201 })
    })
    await pagina.get('button[aria-haspopup="dialog"]').trigger('click')
    const formulario = pagina.get('dialog form')
    await formulario.get('select[name="mes"]').setValue('01')
    await formulario.get('input[name="ano"]').setValue('2099')
    const importar = formulario
      .findAll('button')
      .find((botao) => botao.text() === 'Criar e importar gastos previstos')
    await importar!.trigger('click')
    await flushPromises()

    expect(gravar).toHaveBeenCalledExactlyOnceWith(
      rota,
      expect.objectContaining({
        method: 'POST',
        body: '{"competencia":"2099-01","importarGastosPrevistos":true}',
      }),
    )
    expect(router.currentRoute.value.fullPath).toBe(caminho + '/7')
    const despesa = pagina.get('section:last-child tbody tr')
    expect(despesa.text()).toContain('Valor fixo')
    expect(despesa.text()).toContain('20,00')
  })

  it('importa despesas no orçamento aberto e mostra o resultado e os totais retornados pela API', async () => {
    const anterior: OrcamentoDespesa = {
      ...despesaImportada,
      id: 17,
      tipo: 'FIXO',
      valor: '10.00',
      valorInformado: '10.00',
      itens: null,
    }
    orcamento = { ...orcamento, despesas: [anterior], totalDespesas: '10.00' }
    const { pagina } = await montar()
    gravar.mockImplementationOnce(() => {
      orcamento = {
        ...orcamento,
        despesas: [anterior, despesaImportada],
        totalDespesas: '30.00',
        saldoPrevisto: '70.05',
      }
      return Response.json({ quantidadeImportada: 1, orcamento })
    })
    const importar = pagina.get('section:last-child .acoes-painel button.secondary')
    expect(importar.text()).toBe('Importar gastos previstos')
    await importar.trigger('click')
    await flushPromises()

    expect(gravar).toHaveBeenCalledExactlyOnceWith(
      detalhe + '/despesas/importar-previsoes',
      expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({ 'X-CSRF-TOKEN': 'csrf-teste' }),
      }),
    )
    expect(pagina.get('[role="status"]').text()).toBe('1 despesa importada.')
    const despesas = pagina.findAll('section:last-child tbody tr')
    expect(despesas).toHaveLength(2)
    expect(despesas[0]!.text()).toContain('10,00')
    expect(despesas[1]!.text()).toContain('Valor fixo')
    expect(despesas[1]!.text()).toContain('20,00')
    expect(pagina.get('.saldo dd').text()).toContain('70,05')

    gravar.mockImplementationOnce(() => Response.json({ quantidadeImportada: 0, orcamento }))
    await importar.trigger('click')
    await flushPromises()
    expect(pagina.get('[role="status"]').text()).toBe(
      'Nenhum gasto previsto cadastrado para importar.',
    )
  })

  it('soma os itens com centavos exatos e permite cadastrar a despesa para um grupo', async () => {
    const { pagina } = await montar()
    await pagina.get('section:last-child .panel-heading button').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    const classificacao = formulario.get('select[name="classificacao"]')
    expect(classificacao.findAll('optgroup').map((item) => item.attributes('label'))).toEqual([
      'Categorias',
      'Grupos orçamentários',
    ])
    await classificacao.setValue('grupo:5')
    await formulario.get('select[name="tipo"]').setValue('LISTA_VALORES')
    await formulario.get('input[name="itemValor"]').setValue('0,10')
    await formulario.get('input[name="itemComentario"]').setValue('Primeiro item')
    await formulario.get('button.secondary').trigger('click')
    await formulario.findAll('input[name="itemValor"]')[1]!.setValue('0,20')
    expect(formulario.get('.total-itens strong').text()).toContain('0,30')
    await formulario.get('[aria-label="Remover item 2"]').trigger('click')
    expect(formulario.get('.total-itens strong').text()).toContain('0,10')

    gravar.mockImplementationOnce(() => {
      const despesa = {
        id: 11,
        categoriaId: null,
        categoriaNome: null,
        grupoOrcamentarioId: grupo.id,
        grupoOrcamentarioNome: grupo.nome,
        tipo: 'LISTA_VALORES' as const,
        valor: '0.10',
        valorInformado: null,
        percentualInformado: null,
        percentual: null,
        itens: [{ valor: '0.10', comentario: 'Primeiro item' }],
      }
      orcamento = {
        ...orcamento,
        totalDespesas: '0.10',
        saldoPrevisto: '99.95',
        despesas: [despesa],
      }
      return Response.json(despesa, { status: 201 })
    })
    await formulario.trigger('submit')
    await flushPromises()
    expect(gravar).toHaveBeenCalledWith(
      detalhe + '/despesas',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({
          grupoOrcamentarioId: 5,
          tipo: 'LISTA_VALORES',
          itens: [{ valor: '0.10', comentario: 'Primeiro item' }],
        }),
      }),
    )
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(pagina.get('.saldo dd').text()).toContain('99,95')
    expect(pagina.text()).toContain('Essenciais (grupo)')
    await pagina.get('[aria-label="Editar despesa de Essenciais (grupo)"]').trigger('click')
    await flushPromises()
    const editor = pagina.get('dialog form')
    const vinculo = editor.get<HTMLSelectElement>('select[name="classificacao"]')
    expect(
      vinculo
        .findAll('optgroup')
        .map((secao) => secao.findAll('option').map((item) => item.text())),
    ).toEqual([
      ['Água', 'Outros'],
      ['Água e luz', 'Essenciais'],
    ])
    expect(vinculo.element.value).toBe('grupo:5')
    await vinculo.setValue('categoria:5')
    await editor.trigger('submit')
    await flushPromises()
    expect(gravar).toHaveBeenLastCalledWith(
      detalhe + '/despesas/11',
      expect.objectContaining({
        method: 'PUT',
        body: JSON.stringify({
          categoriaId: 5,
          tipo: 'LISTA_VALORES',
          itens: [{ valor: '0.10', comentario: 'Primeiro item' }],
        }),
      }),
    )
  })

  it('recalcula parcela nos dois sentidos e envia somente o último campo editado', async () => {
    const { pagina } = await montar()
    await pagina.get('section:last-child .panel-heading button').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    await formulario.get('select[name="classificacao"]').setValue('categoria:5')
    await formulario.get('select[name="tipo"]').setValue('PARCELA')
    await formulario.get('input[name="percentual"]').setValue('10')
    expect(formulario.get<HTMLInputElement>('input[name="valor"]').element.value).toBe('10,01')
    await formulario.get('input[name="valor"]').setValue('20,01')
    expect(formulario.get<HTMLInputElement>('input[name="percentual"]').element.value).toBe('20')
    await formulario.trigger('submit')
    await flushPromises()
    expect(gravar).toHaveBeenCalledWith(
      detalhe + '/despesas',
      expect.objectContaining({
        method: 'POST',
        body: '{"categoriaId":5,"tipo":"PARCELA","valorInformado":"20.01"}',
      }),
    )
  })

  it('edita uma entrada e pede confirmação antes de excluir', async () => {
    const { pagina } = await montar()
    await pagina.get('[aria-label="Editar entrada de Outros"]').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    expect(formulario.find('optgroup').exists()).toBe(false)
    expect(leitura.mock.calls.map(([url]) => url)).not.toContain('/api/grupos-orcamentarios')
    expect(formulario.get<HTMLInputElement>('input[name="valor"]').element.value).toBe('100,05')
    await formulario.get('input[name="valor"]').setValue('99999999999999999,99')
    await formulario.trigger('submit')
    await flushPromises()
    expect(gravar).toHaveBeenCalledWith(
      detalhe + '/entradas/4',
      expect.objectContaining({
        method: 'PUT',
        body: '{"categoriaId":5,"valor":"99999999999999999.99"}',
      }),
    )
    await pagina.get('[aria-label="Excluir entrada de Outros"]').trigger('click')
    expect(gravar).toHaveBeenCalledTimes(1)
    await pagina.get('dialog button.danger').trigger('click')
    await flushPromises()
    expect(gravar).toHaveBeenLastCalledWith(
      detalhe + '/entradas/4',
      expect.objectContaining({ method: 'DELETE' }),
    )
  })
})
