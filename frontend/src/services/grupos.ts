import type { Categoria } from './categorias'
import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

export interface GrupoOrcamentarioInput {
  nome: string
  categoriaIds: number[]
}

export interface GrupoOrcamentario {
  id: number
  nome: string
  categorias: Pick<Categoria, 'id' | 'nome' | 'ativa'>[]
}

const rota = '/api/grupos-orcamentarios'

export const gruposApi = {
  listar: () => requisitar<GrupoOrcamentario[]>('grupos.listar', rota),
  buscar: (id: number) => requisitar<GrupoOrcamentario>('grupos.buscar', `${rota}/${id}`),
  criar: async (dados: GrupoOrcamentarioInput) =>
    requisitar<GrupoOrcamentario>('grupos.criar', rota, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizar: async (id: number, dados: GrupoOrcamentarioInput) =>
    requisitar<GrupoOrcamentario>('grupos.atualizar', `${rota}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluir: async (id: number) =>
    requisitar<void>('grupos.excluir', `${rota}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
}
