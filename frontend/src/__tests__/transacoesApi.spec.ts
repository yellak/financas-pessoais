import { Capacitor, CapacitorHttp } from '@capacitor/core'
import { afterEach, expect, it, vi } from 'vitest'
import { transacoesApi } from '../services/transacoes'

vi.mock('@capacitor/core', async (importOriginal) => ({
  ...(await importOriginal<typeof import('@capacitor/core')>()),
  CapacitorHttp: { request: vi.fn<typeof CapacitorHttp.request>() },
}))

afterEach(() => {
  vi.unstubAllEnvs()
  vi.restoreAllMocks()
})

it('envia a paginação e a ordenação como parâmetros de consulta no Android', async () => {
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(true)
  vi.stubEnv('VITE_API_URL', 'http://10.0.2.2:8080/')
  const url = 'http://10.0.2.2:8080/api/transacoes?pagina=1&ordenarPor=DATA&direcao=DESC'
  const data = { itens: [], pagina: 1, tamanho: 20, totalElementos: 0, totalPaginas: 0 }
  const requisitar = vi
    .mocked(CapacitorHttp.request)
    .mockResolvedValue({ status: 200, headers: {}, data, url })

  await expect(transacoesApi.listar(1)).resolves.toEqual(data)
  expect(requisitar).toHaveBeenCalledWith(expect.objectContaining({ url }))
})
