export function formatarDecimalExato(valor: string, formato: Intl.NumberFormat) {
  const [inteiro = '0', fracao = '00'] = valor.split('.')
  const reais = BigInt(inteiro)
  const base = reais === 0n && valor.startsWith('-') ? -0 : reais
  return formato
    .formatToParts(base)
    .map((parte) => (parte.type === 'fraction' ? fracao : parte.value))
    .join('')
}

export { formatarDecimalExato as formatarReais }

export function normalizarDecimal(valor: string, casas: number) {
  const decimal = valor.trim().replace(',', '.')
  const fracao = decimal.split('.')[1] ?? ''
  return /^\d{1,17}(?:\.\d+)?$/.test(decimal) && fracao.length <= casas ? decimal : null
}

export function normalizarValorMonetario(valor: string) {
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

export function paraCampoDecimal(valor: string | null) {
  return valor?.replace('.', ',') ?? ''
}
