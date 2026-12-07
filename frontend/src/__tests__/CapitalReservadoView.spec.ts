import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '@/i18n'
import type { CapitalReservado, PropositoReserva } from '../services/capitalReservado'
import CapitalReservadoView from '../views/CapitalReservadoView.vue'

const rota = '/api/capital-reservado'
const viagem: PropositoReserva = {
  id: 1,
  nome: 'Viagem',
  localReserva: 'RENDA_FIXA',
  valorEstimado: null,
  valorReservado: '20.05',
}
const compra: PropositoReserva = {
  id: 2,
  nome: 'Compra',
  localReserva: 'POUPANCA',
  valorEstimado: '400.00',
  valorReservado: '0.00',
}
const saldoInicial = {
  totalReservado: '20.05',
  totaisPorLocal: { RENDA_FIXA: '20.05', POUPANCA: '0.00' },
}
const saldoZerado = {
  totalReservado: '0.00',
  totaisPorLocal: { RENDA_FIXA: '0.00', POUPANCA: '0.00' },
}
const lista: CapitalReservado = {
  propositos: [viagem, compra],
  reservasPendentes: [{ id: 3, propositoId: 1, valorReservado: '-20.05' }],
  resumo: {
    propositos: saldoInicial,
    reservasPendentes: {
      totalReservado: '-20.05',
      totaisPorLocal: { RENDA_FIXA: '-20.05', POUPANCA: '0.00' },
    },
    valorEsperado: '0.00',
    valorEsperadoAtingido: false,
  },
}
const requisitar = vi.fn<typeof fetch>()
const responderLista = vi.fn<() => Response>()
const cabecalhos = expect.objectContaining({
  'Accept-Language': 'pt-BR',
  'X-CSRF-TOKEN': 'token-teste',
})
let wrapper: VueWrapper | undefined

async function montar(reservando = false) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/capital-reservado', name: 'capital-reservado', component: CapitalReservadoView },
      {
        path: '/capital-reservado/reservar',
        name: 'capital-reservado-reservar',
        component: CapitalReservadoView,
      },
    ],
  })
  await router.push('/capital-reservado')
  wrapper = mount(CapitalReservadoView, {
    props: { reservando },
    attachTo: document.body,
    global: { plugins: [router, i18n] },
  })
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
  responderLista.mockReset().mockImplementation(() => Response.json(lista))
  requisitar.mockReset().mockImplementation(async (url, opcoes) => {
    if (url === rota) return responderLista()
    if (url === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' })
    if (opcoes?.method === 'POST' && url === `${rota}/propositos`)
      return Response.json(compra, { status: 201 })
    if (opcoes?.method === 'PUT' && url === `${rota}/propositos/1`) return Response.json(viagem)
    if (opcoes?.method === 'PUT' && url === `${rota}/valor-esperado`)
      return new Response(null, { status: 204 })
    if (opcoes?.method === 'POST' && url === `${rota}/reservas/aplicar`)
      return new Response(null, { status: 204 })
    return new Response(null, { status: 404 })
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.unstubAllGlobals()
})

describe('Capital Reservado', () => {
  it('mostra o percentual e a intensidade do verde na lista e na janela do propósito', async () => {
    responderLista.mockReturnValueOnce(
      Response.json({
        ...lista,
        propositos: [
          viagem,
          { ...compra, valorReservado: '100.00' },
          { ...compra, id: 4, nome: 'Cafeteira', valorReservado: '351.25' },
          { ...compra, id: 5, nome: 'Estimativa zero', valorEstimado: '0.00' },
        ],
      }),
    )
    const pagina = await montar()
    const indicadores = pagina.findAll('.registro .percentual-proposito')
    expect(indicadores.map((item) => item.text())).toEqual(['25,00% da meta', '87,81% da meta'])
    expect(indicadores[0]!.attributes('style')).toContain('--intensidade-progresso: 25%')
    expect(indicadores[1]!.attributes('style')).toContain('--intensidade-progresso: 87.81%')
    expect(indicadores[1]!.classes()).toContain('escuro')

    await pagina.get('[aria-label="Visualizar propósito Cafeteira"]').trigger('click')
    expect(pagina.get('dialog .percentual-proposito').text()).toBe('87,81% da meta')
    await pagina.get('dialog .form-actions .secondary').trigger('click')
    await pagina.get('[aria-label="Editar propósito Cafeteira"]').trigger('click')
    await pagina.get('dialog input[inputmode="decimal"]').setValue('200,00')
    const percentualEditado = pagina.get('dialog .percentual-proposito')
    expect(percentualEditado.text()).toBe('175,63% da meta')
    expect(percentualEditado.attributes('style')).toContain('--intensidade-progresso: 100%')
  })

  it('usa o saldo inicial no cadastro, mantém o campo protegido na edição e bloqueia exclusão com saldo', async () => {
    const pagina = await montar()
    expect(
      pagina.get('[aria-label="Excluir propósito Viagem"]').attributes('disabled'),
    ).toBeDefined()
    expect(
      pagina.get('[aria-label="Excluir propósito Compra"]').attributes('disabled'),
    ).toBeUndefined()

    await pagina.get('[aria-label="Editar propósito Viagem"]').trigger('click')
    const edicao = pagina.get('dialog')
    const saldo = edicao.get('input[readonly]')
    expect((saldo.element as HTMLInputElement).value).toBe('20,05')
    await edicao.get('input[maxlength="100"]').setValue('Viagem em família')
    await edicao.get('form').trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/propositos/1`,
      expect.objectContaining({
        method: 'PUT',
        body: '{"nome":"Viagem em família","localReserva":"RENDA_FIXA","valorEstimado":null}',
        headers: cabecalhos,
      }),
    )

    await pagina.get('.panel-heading button').trigger('click')
    const cadastro = pagina.get('dialog')
    await cadastro.get('input[maxlength="100"]').setValue('Cafeteira')
    await cadastro.get('select').setValue('POUPANCA')
    await cadastro.get('input[placeholder="0,00"]').setValue('1.100,25')
    await cadastro.get('form').trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/propositos`,
      expect.objectContaining({
        method: 'POST',
        body: '{"nome":"Cafeteira","localReserva":"POUPANCA","valorEstimado":null,"valorReservado":"1100.25"}',
        headers: cabecalhos,
      }),
    )
  })

  it('confere e salva um valor negativo e zera o campo ao confirmar o processamento', async () => {
    const pagina = await montar(true)
    expect(pagina.get('#capital-conferencia').text()).toBe('Total diferente')
    await pagina.get('#capital-valor-esperado').setValue('-020,05')
    expect(pagina.get('#capital-conferencia').text()).toBe('Total confere')
    expect(pagina.get('.campo-esperado').classes()).toContain('confere')
    await pagina.get('form.conferencia').trigger('submit')
    await flushPromises()
    expect(pagina.get('form.conferencia').attributes('aria-busy')).toBe('false')
    expect(
      pagina.get('form.conferencia button[type="submit"]').attributes('disabled'),
    ).toBeDefined()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/valor-esperado`,
      expect.objectContaining({
        method: 'PUT',
        body: '{"valorEsperado":"-20.05"}',
        headers: cabecalhos,
      }),
    )

    await pagina.get('form.conferencia button[aria-haspopup="dialog"]').trigger('click')
    expect(pagina.get('dialog h2').text()).toBe('Processar reservas?')
    await pagina.get('dialog .form-actions .secondary').trigger('click')
    expect(requisitar).not.toHaveBeenCalledWith(`${rota}/reservas/aplicar`, expect.anything())
    await pagina.get('#capital-valor-esperado').setValue('123,00')
    responderLista.mockReturnValueOnce(
      Response.json({
        propositos: [{ ...viagem, valorReservado: '0.00' }, compra],
        reservasPendentes: [],
        resumo: {
          propositos: saldoZerado,
          reservasPendentes: saldoZerado,
          valorEsperado: '0.00',
          valorEsperadoAtingido: true,
        },
      }),
    )
    await pagina.get('form.conferencia button[aria-haspopup="dialog"]').trigger('click')
    await pagina.get('dialog .form-actions .primary').trigger('click')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/reservas/aplicar`,
      expect.objectContaining({ method: 'POST', headers: cabecalhos }),
    )
    expect(pagina.text()).toContain('Nenhuma reserva pendente.')
    expect(pagina.get('#capital-conferencia').text()).toBe('Total confere')
    expect((pagina.get('#capital-valor-esperado').element as HTMLInputElement).value).toBe('0,00')
  })
})
