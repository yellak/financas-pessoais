import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

interface DadosPrevisao {
  descricao: string
  valorEstimado: string
}

type VinculoPrevisao =
  | { categoriaId: number; grupoOrcamentarioId?: never }
  | { grupoOrcamentarioId: number; categoriaId?: never }

export type PrevisaoGastoInput = DadosPrevisao & VinculoPrevisao

export interface PrevisaoGasto extends DadosPrevisao {
  id: number
  categoriaId: number | null
  categoriaNome: string | null
  grupoOrcamentarioId: number | null
  grupoOrcamentarioNome: string | null
}

export interface ListaPrevisoes {
  itens: PrevisaoGasto[]
  totalEstimado: string
  totaisPorCategoria: { categoriaId: number; nome: string; totalEstimado: string }[]
  totaisPorGrupoOrcamentario: { grupoOrcamentarioId: number; nome: string; totalEstimado: string }[]
}

const rota = '/api/previsoes-gastos'

export const previsoesApi = {
  listar: () => requisitar<ListaPrevisoes>('previsoes.listar', rota),
  buscar: (id: number) => requisitar<PrevisaoGasto>('previsoes.buscar', `${rota}/${id}`),
  criar: async (dados: PrevisaoGastoInput) =>
    requisitar<PrevisaoGasto>('previsoes.criar', rota, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizar: async (id: number, dados: PrevisaoGastoInput) =>
    requisitar<PrevisaoGasto>('previsoes.atualizar', `${rota}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluir: async (id: number) =>
    requisitar<void>('previsoes.excluir', `${rota}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
  zerarValores: async () =>
    requisitar<void>('previsoes.zerarValores', `${rota}/zerar-valores`, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
    }),
}
