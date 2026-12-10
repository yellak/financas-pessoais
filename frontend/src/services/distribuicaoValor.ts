import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

export interface ConfiguracaoDistribuicao {
  valorDistribuir: string
  considerarDizimo: boolean
}

export interface GastoDistribuicaoInput {
  nome: string
  valor: string
}

export interface GastoDistribuicao extends GastoDistribuicaoInput {
  id: number
}

export interface DistribuicaoValor extends ConfiguracaoDistribuicao {
  dizimo: string
  totalGastos: string
  restante: string
  gastos: GastoDistribuicao[]
}

const rota = '/api/distribuicao-valor'
const gastos = `${rota}/gastos`

export const distribuicaoValorApi = {
  consultar: () => requisitar<DistribuicaoValor>('distribuicao.consultar', rota),
  atualizar: async (dados: ConfiguracaoDistribuicao) =>
    requisitar<DistribuicaoValor>('distribuicao.atualizar', rota, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  criarGasto: async (dados: GastoDistribuicaoInput) =>
    requisitar<GastoDistribuicao>('distribuicao.criarGasto', gastos, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizarGasto: async (id: number, dados: GastoDistribuicaoInput) =>
    requisitar<GastoDistribuicao>('distribuicao.atualizarGasto', `${gastos}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluirGasto: async (id: number) =>
    requisitar<void>('distribuicao.excluirGasto', `${gastos}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
  zerarTudo: async () =>
    requisitar<void>('distribuicao.zerarTudo', `${rota}/zerar-tudo`, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
    }),
}
