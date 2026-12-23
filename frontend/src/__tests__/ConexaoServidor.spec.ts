import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'

let wrapper: VueWrapper | undefined

beforeEach(() => {
  vi.resetModules()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] })
  vi.spyOn(console, 'error').mockImplementation(() => {})
})

afterEach(() => {
  wrapper?.unmount()
  history.replaceState(null, '', '/')
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

async function abrirApp(caminho: string) {
  history.replaceState(null, '', caminho)
  const [{ default: App }, { default: router }, { i18n }] = await Promise.all([
    import('../App.vue'),
    import('../router'),
    import('@/i18n'),
  ])
  const pagina = mount(App, { global: { plugins: [router, i18n] } })
  wrapper = pagina
  await flushPromises()
  return { pagina, router }
}

it('aguarda o servidor e abre a página solicitada quando a sessão responde', async () => {
  let disponivel = false
  const buscar = vi.fn<typeof fetch>(async (rota) => {
    if (rota === '/api/sessao') {
      return disponivel
        ? Response.json({ id: 1 })
        : new Response('<html><title>Starting service</title></html>')
    }
    return Response.json([])
  })
  vi.stubGlobal('fetch', buscar)
  const { pagina, router } = await abrirApp('/categorias?filtro=mercado')

  expect(pagina.get('[role="status"]').text()).toContain('Conectando ao servidor…')
  await vi.advanceTimersByTimeAsync(59_000)
  expect(pagina.get('h1').text()).toBe('Conectando ao servidor…')
  disponivel = true
  await vi.advanceTimersByTimeAsync(5_000)
  await flushPromises()

  expect(router.currentRoute.value.fullPath).toBe('/categorias?filtro=mercado')
  expect(pagina.get('h1').text()).toBe('Categorias')
  expect(buscar.mock.calls.every(([, opcoes]) => !opcoes?.method)).toBe(true)
})

it('limita chamadas sem resposta e oferece nova tentativa antes de pedir login', async () => {
  const buscar = vi.fn<typeof fetch>(() => new Promise<Response>(() => {}))
  vi.stubGlobal('fetch', buscar)
  const { pagina, router } = await abrirApp('/categorias')

  await vi.advanceTimersByTimeAsync(75_000)
  await flushPromises()
  expect(router.currentRoute.value.name).toBe('conexao')
  expect(pagina.get('h1').text()).toBe('Servidor indisponível')
  expect(buscar.mock.calls.every(([, opcoes]) => opcoes?.signal?.aborted)).toBe(true)
  const tentativas = buscar.mock.calls.length
  expect(tentativas).toBeGreaterThan(1)
  await vi.advanceTimersByTimeAsync(60_000)
  expect(buscar).toHaveBeenCalledTimes(tentativas)

  buscar.mockResolvedValue(new Response(null, { status: 401 }))
  const botao = pagina.get('main button')
  expect(botao.text()).toBe('Tentar novamente')
  await botao.trigger('click')
  await flushPromises()

  expect(pagina.get('h1').text()).toBe('Entrar na sua conta')
  expect(buscar).toHaveBeenCalledTimes(tentativas + 1)
})

it.each(['antes', 'depois'])('descarta a falha ao sair que chega %s da navegação', async (momento) => {
  let rejeitarCsrf!: (erro: Error) => void
  const csrf = new Promise<Response>((_, rejeitar) => {
    rejeitarCsrf = rejeitar
  })
  const buscar = vi.fn<typeof fetch>(async (caminho) => {
    if (caminho === '/api/sessao/csrf') return csrf
    if (caminho === '/api/sessao') return Response.json({ id: 1 })
    return Response.json([])
  })
  vi.stubGlobal('fetch', buscar)
  const { pagina } = await abrirApp('/categorias')

  await pagina.get('.sair').trigger('click')
  if (momento === 'antes') rejeitarCsrf(new TypeError('Falha de rede'))
  await flushPromises()
  expect(pagina.find('.erro-sessao [role="alert"]').exists()).toBe(momento === 'antes')

  await pagina.get('[aria-label="Menu principal"]').trigger('click')
  await pagina.get('nav a[href="/grupos-orcamentarios"]').trigger('click')
  await flushPromises()
  if (momento === 'depois') {
    rejeitarCsrf(new TypeError('Falha de rede'))
    await flushPromises()
  }

  expect(pagina.get('h1').text()).toBe('Grupo Orçamentário')
  expect(pagina.find('.erro-sessao').exists()).toBe(false)
})
