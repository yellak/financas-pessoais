import type { Router } from 'vue-router'
import { i18n } from './i18n'
import { ErroApi } from './services/http'
import type { PropositoReserva, ReservaPendente } from './services/capitalReservado'
import { normalizarDecimal } from './valores'

export type RegistroCapital =
  | { tipo: 'proposito'; item: PropositoReserva | null }
  | { tipo: 'reserva'; item: ReservaPendente | null }

export function normalizarValorReserva(valor: string) {
  const texto = valor.trim()
  const sinal = texto.startsWith('-') ? '-' : ''
  const semSinal = texto.replace(/^[+-]/, '')
  const decimal = /^\d{1,3}(?:\.\d{3})+,\d{1,2}$/.test(semSinal)
    ? semSinal.replace(/\./g, '')
    : semSinal
  const normalizado = normalizarDecimal(decimal, 2)
  if (normalizado === null) return null
  const [inteiro = '0', fracao = ''] = normalizado.split('.')
  const base = BigInt(inteiro).toString()
  const centavos = fracao.padEnd(2, '0')
  return `${base === '0' && centavos === '00' ? '' : sinal}${base}.${centavos}`
}

export function calcularPercentualProposito(valorReservado: string, valorEstimado: string) {
  const estimado = BigInt(valorEstimado.replace('.', ''))
  if (estimado <= 0n) return null

  const reservado = BigInt(valorReservado.replace('.', ''))
  const negativo = reservado < 0n
  const magnitude = negativo ? -reservado : reservado
  const centesimos = (magnitude * 10_000n + estimado / 2n) / estimado
  return negativo ? -centesimos : centesimos
}

export async function erroCapitalReservado(falha: unknown, router: Router) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : i18n.global.t('erros.inesperado')
}
