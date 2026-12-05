import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '@/i18n'
import GruposOrcamentariosView from '../views/GruposOrcamentariosView.vue'

const rota = '/api/grupos-orcamentarios'
const mercado = { id: 7, nome: 'Mercado', ativa: true }
const transporte = { id: 8, nome: 'Transporte', ativa: false }
const essenciais = { id: 1, nome: 'Essenciais', categorias: [mercado] }
const requisitar = vi.fn<typeof fetch>()
const cabecalhos = expect.objectContaining({
  'Accept-Language': 'pt-BR',
  'X-CSRF-TOKEN': 'token-teste',
})
let wrapper: VueWrapper | undefined

async function montar() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/grupos-orcamentarios', component: GruposOrcamentariosView },
      { path: '/categorias', component: { template: '<div />' } },
    ],
  })
  await router.push('/grupos-orcamentarios')
  wrapper = mount(GruposOrcamentariosView, {
    attachTo: document.body,
    global: { plugins: [i18n, router] },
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
  requisitar.mockReset().mockImplementation(async (url, opcoes) => {
    if (url === '/api/sessao/csrf')
      return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' })
    if (url === '/api/categorias') return Response.json([mercado, transporte])
    if (url === rota && opcoes?.method === 'POST') {
      return Response.json(
        { id: 2, nome: 'Contas', categorias: [mercado, transporte] },
        { status: 201 },
      )
    }
    if (url === rota) return Response.json([essenciais])
    if (url === `${rota}/1` && opcoes?.method === 'PUT')
      return Response.json({ ...essenciais, categorias: [transporte] })
    if (url === `${rota}/1` && opcoes?.method === 'DELETE')
      return new Response(null, { status: 204 })
    return Response.json(essenciais)
  })
  vi.stubGlobal('fetch', requisitar)
})

afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  vi.unstubAllGlobals()
})

describe('Grupo Orçamentário', () => {
  it('lista os vínculos e cadastra um grupo com várias categorias', async () => {
    const pagina = await montar()
    expect(pagina.get('.category-list').text()).toContain('Mercado')
    await pagina.get('.page-heading button').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    expect(formulario.get('legend').text()).toBe('Categorias vinculadas')
    await formulario.get('input[name="nome"]').setValue(' Contas ')
    await formulario.get('input[value="7"]').setValue(true)
    await formulario.get('input[value="8"]').setValue(true)
    await formulario.trigger('submit')
    await flushPromises()

    expect(requisitar).toHaveBeenCalledWith(
      rota,
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ nome: 'Contas', categoriaIds: [7, 8] }),
        headers: cabecalhos,
      }),
    )
    expect(pagina.find('dialog').exists()).toBe(false)
    expect(pagina.get('.category-list').text()).toContain('Contas')
    expect(pagina.get('.category-list').text()).toContain('Transporte (inativa)')
  })

  it('pré-marca as categorias na edição e pede confirmação para excluir o grupo', async () => {
    const pagina = await montar()
    await pagina.get('[aria-label="Editar Essenciais"]').trigger('click')
    await flushPromises()
    const formulario = pagina.get('dialog form')
    const opcaoMercado = formulario.get<HTMLInputElement>('input[value="7"]')
    expect(opcaoMercado.element.checked).toBe(true)
    await opcaoMercado.setValue(false)
    await formulario.get('input[value="8"]').setValue(true)
    await formulario.trigger('submit')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/1`,
      expect.objectContaining({
        method: 'PUT',
        body: JSON.stringify({ nome: 'Essenciais', categoriaIds: [8] }),
        headers: cabecalhos,
      }),
    )
    expect(pagina.get('.category-list').text()).not.toContain('Mercado')

    await pagina.get('[aria-label="Excluir Essenciais"]').trigger('click')
    expect(requisitar).not.toHaveBeenCalledWith(
      `${rota}/1`,
      expect.objectContaining({ method: 'DELETE' }),
    )
    await pagina.get('dialog button.danger').trigger('click')
    await flushPromises()
    expect(requisitar).toHaveBeenCalledWith(
      `${rota}/1`,
      expect.objectContaining({ method: 'DELETE', headers: cabecalhos }),
    )
    expect(pagina.text()).toContain('Nenhum grupo orçamentário cadastrado.')
  })
})
