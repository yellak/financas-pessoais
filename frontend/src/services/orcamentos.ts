import type { ClassificacaoOrcamentaria, VinculoOrcamentario } from '../classificacaoOrcamentaria'
import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

export interface OrcamentoMensalInput {
  competencia: string
  importarGastosPrevistos?: boolean
}

export interface OrcamentoMensalResumo {
  id: number
  competencia: string
  totalEntradas: string
  totalDespesas: string
  saldoPrevisto: string
}

export interface OrcamentoMensal extends OrcamentoMensalResumo {
  entradas: OrcamentoEntrada[]
  despesas: OrcamentoDespesa[]
}

export interface ConsumoOrcamento {
  classificacao: { tipo: 'CATEGORIA' | 'GRUPO_ORCAMENTARIO'; id: number; nome: string }
  previsto: string
  realizado: string
  percentualUtilizado: string | null
  excedido: boolean
}

export interface AcompanhamentoOrcamento {
  competencia: string
  orcamentoId: number | null
  itens: ConsumoOrcamento[]
}

export interface TransacaoAcompanhamento {
  id: number
  data: string
  descricao: string
  categoriaNome: string
  valor: string
}

interface ImportacaoPrevisoes {
  quantidadeImportada: number
  orcamento: OrcamentoMensal
}

export interface OrcamentoEntradaInput {
  categoriaId: number
  valor: string
}

export interface OrcamentoEntrada extends OrcamentoEntradaInput {
  id: number
  categoriaNome: string
}

export interface ItemDespesaOrcamento {
  valor: string
  comentario: string
}

export type TipoDespesaOrcamento = 'FIXO' | 'PARCELA' | 'LISTA_VALORES'

export type OrcamentoDespesaInput = VinculoOrcamentario &
  (
    | {
        tipo: 'FIXO'
        valorInformado: string
        percentualInformado?: never
        itens?: never
      }
    | ({
        tipo: 'PARCELA'
        itens?: never
      } & (
        | { valorInformado: string; percentualInformado?: never }
        | { valorInformado?: never; percentualInformado: string }
      ))
    | {
        tipo: 'LISTA_VALORES'
        itens: ItemDespesaOrcamento[]
        valorInformado?: never
        percentualInformado?: never
      }
  )

export interface OrcamentoDespesa extends ClassificacaoOrcamentaria {
  id: number
  tipo: TipoDespesaOrcamento
  valor: string
  percentual: string | null
  valorInformado: string | null
  percentualInformado: string | null
  itens: ItemDespesaOrcamento[] | null
}

const rota = '/api/orcamentos-mensais'

async function gravar<T>(
  operacao: string,
  endereco: string,
  method: 'POST' | 'PUT' | 'DELETE',
  dados?: object,
) {
  return requisitar<T>(operacao, endereco, {
    method,
    headers: await cabecalhoCsrf(),
    body: JSON.stringify(dados),
  })
}

function lancamentos<Dados extends object, Resposta>(recurso: 'entradas' | 'despesas') {
  const colecao = (orcamentoId: number) => `${rota}/${orcamentoId}/${recurso}`
  const operacao = `orcamentos.${recurso}`
  return {
    buscar: (orcamentoId: number, id: number) =>
      requisitar<Resposta>(`${operacao}.buscar`, `${colecao(orcamentoId)}/${id}`),
    criar: (orcamentoId: number, dados: Dados) =>
      gravar<Resposta>(`${operacao}.criar`, colecao(orcamentoId), 'POST', dados),
    atualizar: (orcamentoId: number, id: number, dados: Dados) =>
      gravar<Resposta>(`${operacao}.atualizar`, `${colecao(orcamentoId)}/${id}`, 'PUT', dados),
    excluir: (orcamentoId: number, id: number) =>
      gravar<void>(`${operacao}.excluir`, `${colecao(orcamentoId)}/${id}`, 'DELETE'),
  }
}

export const orcamentosApi = {
  acompanhar: (competencia: string) =>
    requisitar<AcompanhamentoOrcamento>('orcamentos.acompanhar', `${rota}/acompanhamento`, {
      parametros: { competencia },
    }),
  listarTransacoes: (orcamentoId: number, classificacao: ConsumoOrcamento['classificacao']) =>
    requisitar<TransacaoAcompanhamento[]>(
      'orcamentos.listarTransacoes',
      `${rota}/${orcamentoId}/acompanhamento/${classificacao.tipo}/${classificacao.id}/transacoes`,
    ),
  listar: (ano?: number) =>
    requisitar<OrcamentoMensalResumo[]>('orcamentos.listar', rota, {
      parametros: ano === undefined ? undefined : { ano: String(ano) },
    }),
  buscar: (id: number) => requisitar<OrcamentoMensal>('orcamentos.buscar', `${rota}/${id}`),
  criar: (dados: OrcamentoMensalInput) =>
    gravar<OrcamentoMensal>('orcamentos.criar', rota, 'POST', dados),
  importarPrevisoes: (id: number) =>
    gravar<ImportacaoPrevisoes>(
      'orcamentos.importarPrevisoes',
      `${rota}/${id}/despesas/importar-previsoes`,
      'POST',
    ),
  excluir: (id: number) => gravar<void>('orcamentos.excluir', `${rota}/${id}`, 'DELETE'),
  entradas: lancamentos<OrcamentoEntradaInput, OrcamentoEntrada>('entradas'),
  despesas: lancamentos<OrcamentoDespesaInput, OrcamentoDespesa>('despesas'),
}
