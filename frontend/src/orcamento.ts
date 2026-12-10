import type { Router } from 'vue-router'
import { i18n } from './i18n'
import { ErroApi } from './services/http'
import type { OrcamentoDespesa, OrcamentoEntrada } from './services/orcamentos'

export { formatarReais, normalizarDecimal, paraCampoDecimal } from './valores'

export type EdicaoLancamentoOrcamento =
  | { tipo: 'entrada'; item: OrcamentoEntrada | null }
  | { tipo: 'despesa'; item: OrcamentoDespesa | null }

const fatorPercentual = 100_000_000n
const formatoCompetenciaAtual = new Intl.DateTimeFormat('en', {
  timeZone: 'America/Sao_Paulo',
  year: 'numeric',
  month: '2-digit',
})

export function competenciaAtual() {
  const partes = formatoCompetenciaAtual.formatToParts()
  const ano = partes.find((parte) => parte.type === 'year')?.value
  const mes = partes.find((parte) => parte.type === 'month')?.value
  return [ano, mes].join('-')
}

export function formatarCompetencia(competencia: string, locale: string) {
  const mes = new Intl.DateTimeFormat(locale, {
    timeZone: 'UTC',
    year: 'numeric',
    month: 'long',
  }).format(new Date(competencia + '-01T00:00:00Z'))
  return mes.charAt(0).toLocaleUpperCase(locale) + mes.slice(1)
}

function inteiroEscalado(decimal: string, casas: number) {
  const [inteiro = '0', fracao = ''] = decimal.split('.')
  return BigInt(inteiro + fracao.padEnd(casas, '0'))
}

function decimalEscalado(inteiro: bigint, casas: number) {
  const digitos = inteiro.toString().padStart(casas + 1, '0')
  return digitos.slice(0, -casas) + '.' + digitos.slice(-casas)
}

function dividirArredondando(numerador: bigint, denominador: bigint) {
  return (numerador + denominador / 2n) / denominador
}

export function calcularValorParcela(totalEntradas: string, percentual: string) {
  const numerador = inteiroEscalado(totalEntradas, 2) * inteiroEscalado(percentual, 6)
  return decimalEscalado(dividirArredondando(numerador, fatorPercentual), 2)
}

export function calcularPercentualParcela(totalEntradas: string, valor: string) {
  const total = inteiroEscalado(totalEntradas, 2)
  if (total === 0n) return null

  const numerador = inteiroEscalado(valor, 2) * fatorPercentual
  const percentual = decimalEscalado(dividirArredondando(numerador, total), 6)
  return percentual.replace(/0+$/, '').replace(/\.$/, '')
}

export function somarValoresOrcamento(valores: string[]) {
  const total = valores.reduce((soma, valor) => soma + inteiroEscalado(valor, 2), 0n)
  return decimalEscalado(total, 2)
}

export async function erroOrcamento(falha: unknown, router: Router) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : i18n.global.t('erros.inesperado')
}
