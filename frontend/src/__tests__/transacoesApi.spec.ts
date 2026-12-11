import { Capacitor, CapacitorHttp } from '@capacitor/core'
import { afterEach, expect, it, vi } from 'vitest'
import { importacaoOfxApi } from '../services/importacaoOfx'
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

it('envia os bytes originais do OFX em multipart no Android', async () => {
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(true)
  vi.stubEnv('VITE_API_URL', 'http://10.0.2.2:8080/')
  const url = 'http://10.0.2.2:8080/api/transacoes/importacao'
  const data = { id: null, transacoes: [] }
  const requisitar = vi.mocked(CapacitorHttp.request)
  requisitar.mockReset()
  requisitar
    .mockResolvedValueOnce({
      status: 200,
      headers: {},
      data: { headerName: 'X-CSRF-TOKEN', token: 'token-teste' },
      url: 'http://10.0.2.2:8080/api/sessao/csrf',
    })
    .mockResolvedValueOnce({ status: 200, headers: {}, data, url })

  const arquivo = new File([new Uint8Array([0x3c, 0xc7, 0xff])], 'extrato.ofx')
  await expect(importacaoOfxApi.preparar(arquivo)).resolves.toEqual(data)
  expect(requisitar).toHaveBeenLastCalledWith(
    expect.objectContaining({
      url,
      method: 'POST',
      dataType: 'formData',
      headers: expect.objectContaining({
        'X-CSRF-TOKEN': 'token-teste',
        'Content-Type': 'multipart/form-data',
      }),
      data: [
        {
          key: 'arquivo',
          value: 'PMf/',
          type: 'base64File',
          contentType: 'application/octet-stream',
          fileName: 'extrato.ofx',
        },
      ],
    }),
  )
})
