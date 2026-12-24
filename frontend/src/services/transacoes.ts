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
  saldo: { data: string; valor: string; atual: boolean } | null
  variacaoSaldo: { inicio: string; fim: string; valor: string } | null
}

export interface ResumoMensalTransacoes {
  competencia: string
  saldoAtual: { data: string; valor: string }
  entradas: string
  saidas: string
  resultado: string
  gastosPorCategoria: { id: number; nome: string; valor: string }[]
}

export type CampoFiltroTransacao =
  'DATA' | 'DESCRICAO' | 'CATEGORIA' | 'GRUPO_ORCAMENTARIO' | 'VALOR'
export type OperacaoFiltroTransacao =
  'IGUAL' | 'CONTEM' | 'MAIOR' | 'MENOR' | 'MAIOR_OU_IGUAL' | 'MENOR_OU_IGUAL'

export interface FiltroTransacao {
  campo: CampoFiltroTransacao
  negar: boolean
  operacao: OperacaoFiltroTransacao
  valor: string
}

const rota = '/api/transacoes'
const rotaSaldoAtual = `${rota}/saldo-atual`
const ordemExtrato = { ordenarPor: 'DATA', direcao: 'DESC' }

export const transacoesApi = {
  resumirMes: (competencia: string) =>
    requisitar<ResumoMensalTransacoes>('transacoes.resumoMensal', `${rota}/resumo-mensal`, {
      parametros: { competencia },
    }),
  async listar(pagina: number, filtros: FiltroTransacao[] = []) {
    if (!filtros.length) {
      return requisitar<PaginaTransacoes>('transacoes.listar', rota, {
        parametros: { pagina: String(pagina), ...ordemExtrato },
      })
    }
    return requisitar<PaginaTransacoes>('transacoes.listar', `${rota}/busca`, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify({ pagina, ...ordemExtrato, filtros }),
    })
  },
  saldoAtual: () => requisitar<{ valor: string }>('transacoes.saldoAtual.buscar', rotaSaldoAtual),
  atualizarSaldoAtual: async (valor: string) =>
    requisitar<{ valor: string }>('transacoes.saldoAtual.atualizar', rotaSaldoAtual, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify({ valor }),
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
