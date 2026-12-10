import { afterEach, describe, expect, it, vi } from 'vitest'
import { orcamentosApi, type OrcamentoDespesaInput } from '../services/orcamentos'

afterEach(() => vi.unstubAllGlobals())

describe('API de Orçamento Mensal', () => {
  it('lista orçamentos por ano e busca o detalhe na rota da conta', async () => {
    const buscar = vi.fn<typeof fetch>().mockImplementation(async () => Response.json([]))
    vi.stubGlobal('fetch', buscar)

    await orcamentosApi.listar(2027)
    await orcamentosApi.buscar(42)

    const opcoes = { headers: { Accept: 'application/json', 'Accept-Language': 'pt-BR' } }
    expect(buscar).toHaveBeenNthCalledWith(1, '/api/orcamentos-mensais?ano=2027', opcoes)
    expect(buscar).toHaveBeenNthCalledWith(2, '/api/orcamentos-mensais/42', opcoes)
  })

  it('envia uma despesa com valores decimais em texto e token CSRF', async () => {
    const dados: OrcamentoDespesaInput = {
      categoriaId: 1,
      tipo: 'LISTA_VALORES',
      itens: [{ valor: '129.90', comentario: 'Tênis' }],
    }
    const buscar = vi
      .fn<typeof fetch>()
      .mockResolvedValueOnce(Response.json({ headerName: 'X-CSRF-TOKEN', token: 'token-teste' }))
      .mockResolvedValueOnce(Response.json({ id: 7, valor: '129.90' }, { status: 201 }))
    vi.stubGlobal('fetch', buscar)

    await expect(orcamentosApi.despesas.criar(42, dados)).resolves.toMatchObject({
      id: 7,
      valor: '129.90',
    })

    expect(buscar).toHaveBeenNthCalledWith(2, '/api/orcamentos-mensais/42/despesas', {
      method: 'POST',
      body: JSON.stringify(dados),
      headers: {
        Accept: 'application/json',
        'Accept-Language': 'pt-BR',
        'Content-Type': 'application/json',
        'X-CSRF-TOKEN': 'token-teste',
      },
    })
  })
})
