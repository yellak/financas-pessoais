import { CapacitorHttp } from '@capacitor/core'

const tempoLimiteMs = 5_000
const tituloRender = /<title>\s*Render\s*[-–—]\s*Application loading\s*<\/title>/i
export type EstadoDeEspera = 'padrao' | 'render' | 'temporaria'

export async function detectarEsperaServidor(): Promise<EstadoDeEspera> {
  try {
    const endereco = new URL(import.meta.env.VITE_API_URL ?? '')
    if (!['http:', 'https:'].includes(endereco.protocol)) return 'padrao'

    const { status, headers, data } = await CapacitorHttp.request({
      url: endereco.href,
      method: 'GET',
      headers: { Accept: 'text/html', 'User-Agent': navigator.userAgent },
      responseType: 'text',
      disableRedirects: true,
      connectTimeout: tempoLimiteMs,
      readTimeout: tempoLimiteMs,
    })

    const cabecalhos = new Headers(headers)
    if (
      (status === 200 || status === 503) &&
      cabecalhos.get('Content-Type')?.toLowerCase().includes('text/html') &&
      typeof data === 'string' &&
      tituloRender.test(data)
    ) {
      return 'render'
    }

    if (status === 503 && cabecalhos.get('Retry-After')) return 'temporaria'
  } catch {
    // A consulta é opcional. A espera da sessão continua quando a página está inacessível.
  }
  return 'padrao'
}
