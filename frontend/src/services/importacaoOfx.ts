import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'
import type { TransacaoInput } from './transacoes'

export interface TransacaoPendenteOfx {
  data: string | null
  descricao: string
  valor: string | null
}

export interface RevisaoOfx {
  id: string | null
  transacoes: TransacaoPendenteOfx[]
}

export type AjusteOfx = Omit<TransacaoInput, 'valor'> & { valor: string }

export interface ResultadoImportacaoOfx {
  inseridas: number
  ignoradas: number
}

const rota = '/api/transacoes/importacao'

export const importacaoOfxApi = {
  async preparar(arquivo: File) {
    const body = new FormData()
    body.append('arquivo', arquivo, 'extrato.ofx')
    return requisitar<RevisaoOfx>('importacaoOfx.preparar', rota, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body,
    })
  },
  async finalizar(id: string, transacoes: AjusteOfx[], indicesRemovidos: number[] = []) {
    return requisitar<ResultadoImportacaoOfx>(
      'importacaoOfx.finalizar',
      `${rota}/${id}/finalizar`,
      {
        method: 'POST',
        headers: await cabecalhoCsrf(),
        body: JSON.stringify({
          transacoes,
          indicesRemovidos: indicesRemovidos.length ? indicesRemovidos : undefined,
        }),
      },
    )
  },
  async descartar(id: string) {
    return requisitar<void>('importacaoOfx.descartar', `${rota}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    })
  },
}
