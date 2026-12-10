import { i18n } from './i18n'
import type { Categoria } from './services/categorias'
import type { GrupoOrcamentario } from './services/grupos'

export type VinculoOrcamentario =
  | { categoriaId: number; grupoOrcamentarioId?: never }
  | { grupoOrcamentarioId: number; categoriaId?: never }

export interface ClassificacaoOrcamentaria {
  categoriaId: number | null
  categoriaNome: string | null
  grupoOrcamentarioId: number | null
  grupoOrcamentarioNome: string | null
}

export function chaveClassificacao(item: {
  categoriaId: number | null
  grupoOrcamentarioId?: number | null
}) {
  return item.grupoOrcamentarioId != null
    ? `grupo:${item.grupoOrcamentarioId}`
    : `categoria:${item.categoriaId}`
}

export function nomeClassificacao(item: {
  categoriaNome: string | null
  grupoOrcamentarioNome?: string | null
}) {
  return item.grupoOrcamentarioNome != null
    ? i18n.global.t('classificacaoOrcamentaria.nomeGrupo', { nome: item.grupoOrcamentarioNome })
    : (item.categoriaNome ?? '')
}

interface SecaoClassificacao {
  tipo: string
  rotulo: string
  itens: { chave: string; nome: string; vinculo: VinculoOrcamentario }[]
}

export function opcoesClassificacao(
  categorias: Categoria[],
  grupos: GrupoOrcamentario[],
): SecaoClassificacao[] {
  const t = i18n.global.t
  return [
    {
      tipo: 'categorias',
      rotulo: t('categorias.titulo'),
      itens: categorias.map((categoria) => {
        const vinculo = { categoriaId: categoria.id }
        return {
          chave: chaveClassificacao(vinculo),
          nome: categoria.ativa
            ? categoria.nome
            : t('classificacaoOrcamentaria.categoriaInativa', { nome: categoria.nome }),
          vinculo,
        }
      }),
    },
    {
      tipo: 'grupos',
      rotulo: t('classificacaoOrcamentaria.grupos'),
      itens: grupos.map((grupo) => ({
        chave: chaveClassificacao({ categoriaId: null, grupoOrcamentarioId: grupo.id }),
        nome: grupo.nome,
        vinculo: { grupoOrcamentarioId: grupo.id },
      })),
    },
  ].filter((secao) => secao.itens.length)
}
