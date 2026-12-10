import type { Router } from 'vue-router'
import { i18n } from './i18n'
import { ErroApi } from './services/http'
import { normalizarValorMonetario } from './valores'

export function normalizarValorDistribuicao(valor: string) {
  const normalizado = normalizarValorMonetario(valor)
  return normalizado?.startsWith('-') ? null : normalizado
}

function paraDecimal(centavos: bigint) {
  const sinal = centavos < 0n ? '-' : ''
  const digitos = (centavos < 0n ? -centavos : centavos).toString().padStart(3, '0')
  return `${sinal}${digitos.slice(0, -2)}.${digitos.slice(-2)}`
}

export function calcularPrevia(
  valorDistribuir: string,
  considerarDizimo: boolean,
  totalGastos: string,
) {
  const disponivel = BigInt(valorDistribuir.replace('.', ''))
  const gastos = BigInt(totalGastos.replace('.', ''))
  const dizimo = considerarDizimo ? (disponivel + 5n) / 10n : 0n
  return { dizimo: paraDecimal(dizimo), restante: paraDecimal(disponivel - gastos - dizimo) }
}

export async function erroDistribuicao(falha: unknown, router: Router) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : i18n.global.t('erros.inesperado')
}
