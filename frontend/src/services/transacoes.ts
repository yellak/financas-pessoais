import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

export interface TransacaoInput {
  data: string
  categoriaId: number
  descricao: string
  valor: number
}

export interface Transacao extends TransacaoInput {
  id: number
  usuarioId: number
}

export interface PaginaTransacoes {
  itens: Transacao[]
  pagina: number
  tamanho: number
  totalElementos: number
  totalPaginas: number
}

const rota = '/api/transacoes'

export const transacoesApi = {
  listar: (pagina: number) =>
    requisitar<PaginaTransacoes>('transacoes.listar', rota, {
      parametros: { pagina: String(pagina), ordenarPor: 'DATA', direcao: 'DESC' },
    }),
  buscar: (id: number) => requisitar<Transacao>('transacoes.buscar', `${rota}/${id}`),
  criar: async (dados: TransacaoInput) =>
    requisitar<Transacao>('transacoes.criar', rota, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizar: async (id: number, dados: TransacaoInput) =>
    requisitar<Transacao>('transacoes.atualizar', `${rota}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluir: async (id: number) =>
    requisitar<void>('transacoes.excluir', `${rota}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
}
