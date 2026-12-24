import { Capacitor, CapacitorHttp } from '@capacitor/core'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'

vi.mock('@capacitor/core', () => ({
  Capacitor: { isNativePlatform: vi.fn<() => boolean>() },
  CapacitorHttp: { request: vi.fn<typeof CapacitorHttp.request>() },
}))

let wrapper: VueWrapper | undefined

beforeEach(() => {
  vi.resetModules()
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] })
  vi.spyOn(console, 'error').mockImplementation(() => {})
  vi.mocked(Capacitor.isNativePlatform).mockReturnValue(false)
  vi.mocked(CapacitorHttp.request).mockReset()
})

afterEach(() => {
  wrapper?.unmount()
  history.replaceState(null, '', '/')
  vi.useRealTimers()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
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

it.each([
  { status: 200, endereco: 'https://financas-teste.onrender.com' },
  { status: 503, endereco: 'https://financas.example.com' },
])(
  'mostra a animação no Android para a página do Render em $endereco com status $status',
  async ({ status, endereco }) => {
    vi.stubEnv('VITE_API_URL', endereco)
    vi.mocked(Capacitor.isNativePlatform).mockReturnValue(true)
    let disponivel = false
    const buscar = vi.mocked(CapacitorHttp.request).mockImplementation(async ({ url }) => {
      if (url === `${endereco}/`) {
        return {
          url,
          status,
          headers: { 'Content-Type': 'text/html; charset=utf-8' },
          data: '<html><title>Render - Application loading</title></html>',
        }
      }
      return {
        url,
        status: disponivel ? 401 : 503,
        headers: { 'Content-Type': 'application/problem+json' },
        data: {},
      }
    })
    const { pagina } = await abrirApp('/#/categorias')
    expect(pagina.get('h1').text()).toBe('Conectando ao servidor…')

    await vi.advanceTimersByTimeAsync(1_000)
    expect(buscar).toHaveBeenCalledWith(
      expect.objectContaining({ url: `${endereco}/`, responseType: 'text' }),
    )
    expect(pagina.get('h1').text()).toBe('Inicializando o servidor…')
    expect(pagina.find('.progresso-inicializacao').exists()).toBe(true)

    disponivel = true
    await vi.advanceTimersByTimeAsync(4_000)
    await flushPromises()
    expect(pagina.get('h1').text()).toBe('Entrar na sua conta')
    expect(pagina.find('.progresso-inicializacao').exists()).toBe(false)
  },
)

it('mostra a espera animada quando outro servidor pede uma nova tentativa', async () => {
  const endereco = 'https://financas.example.com'
  vi.stubEnv('VITE_API_URL', endereco)
  vi.mocked(Capacitor.isNativePlatform).mockReturnValue(true)
  let disponivel = false
  vi.mocked(CapacitorHttp.request).mockImplementation(async ({ url }) => ({
    url,
    status: disponivel ? 401 : 503,
    headers: { 'Content-Type': 'text/plain', 'Retry-After': '5' },
    data: 'Serviço temporariamente indisponível',
  }))
  const { pagina } = await abrirApp('/#/categorias')
  expect(pagina.get('h1').text()).toBe('Conectando ao servidor…')

  await vi.advanceTimersByTimeAsync(1_000)
  expect(pagina.get('h1').text()).toBe('Servidor temporariamente indisponível')
  expect(pagina.find('.progresso-inicializacao').exists()).toBe(true)

  disponivel = true
  await vi.advanceTimersByTimeAsync(4_000)
  await flushPromises()
  expect(pagina.get('h1').text()).toBe('Entrar na sua conta')
})

it('mantém a espera padrão no Android quando a página de inicialização não aparece', async () => {
  const endereco = 'https://financas-teste.onrender.com'
  vi.stubEnv('VITE_API_URL', endereco)
  vi.mocked(Capacitor.isNativePlatform).mockReturnValue(true)
  vi.mocked(CapacitorHttp.request).mockImplementation(async ({ url }) => ({
    url,
    status: 503,
    headers: { 'content-type': 'text/html; charset=utf-8' },
    data: '<html><title>Serviço indisponível</title></html>',
  }))
  const { pagina } = await abrirApp('/#/categorias')

  await vi.advanceTimersByTimeAsync(1_000)
  expect(pagina.get('h1').text()).toBe('Conectando ao servidor…')
  expect(pagina.find('.progresso-inicializacao').exists()).toBe(false)

  await vi.advanceTimersByTimeAsync(74_000)
  await flushPromises()
  expect(pagina.get('h1').text()).toBe('Servidor indisponível')
  expect(pagina.get('main button').text()).toBe('Tentar novamente')
})

it.each(['antes', 'depois'])(
  'descarta a falha ao sair que chega %s da navegação',
  async (momento) => {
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
  },
)
