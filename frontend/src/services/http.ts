import { Capacitor, CapacitorHttp } from '@capacitor/core'
import { i18n } from '@/i18n'
import { registrarErro } from '@/logger'

interface ProblemaApi {
  detail?: string
  erros?: Record<string, string>
}

interface OpcoesRequisicao {
  method?: string
  body?: string | FormData
  headers?: Record<string, string>
  parametros?: Record<string, string>
  tempoLimiteMs?: number
}

export class ErroApi extends Error {
  constructor(
    readonly status: number,
    mensagem: string,
  ) {
    super(mensagem)
  }
}

async function serializarFormulario(formulario: FormData) {
  return Promise.all(
    Array.from(formulario, async ([key, campo]) => {
      if (typeof campo === 'string') return { key, value: campo, type: 'string' }
      const value = await new Promise<string>((resolve, reject) => {
        const leitor = new FileReader()
        leitor.onload = () => resolve(String(leitor.result).split(',', 2)[1] ?? '')
        leitor.onerror = () => reject(leitor.error)
        leitor.readAsDataURL(campo)
      })
      return {
        key,
        value,
        type: 'base64File',
        contentType: campo.type || 'application/octet-stream',
        fileName: campo.name,
      }
    }),
  )
}

export async function requisitar<T>(
  operacao: string,
  rota: string,
  opcoes: OpcoesRequisicao = {},
): Promise<T> {
  const tempoLimite = opcoes.tempoLimiteMs
  if (tempoLimite === undefined) return executarRequisicao(operacao, rota, opcoes)

  const controle = new AbortController()
  let temporizador: ReturnType<typeof setTimeout> | undefined
  const expiracao = new Promise<never>((_, rejeitar) => {
    temporizador = setTimeout(() => {
      const erro = new Error(i18n.global.t('erros.conexao'))
      controle.abort(erro)
      registrarErro({ evento: 'falha_rede', operacao })
      rejeitar(erro)
    }, tempoLimite)
  })

  try {
    return await Promise.race([
      executarRequisicao<T>(operacao, rota, opcoes, controle.signal),
      expiracao,
    ])
  } finally {
    clearTimeout(temporizador)
  }
}

async function executarRequisicao<T>(
  operacao: string,
  rota: string,
  { parametros, tempoLimiteMs, ...opcoes }: OpcoesRequisicao,
  sinal?: AbortSignal,
): Promise<T> {
  const consulta = new URLSearchParams(parametros)
  const formulario = opcoes.body instanceof FormData ? opcoes.body : null
  const headers = {
    Accept: 'application/json',
    'Accept-Language': i18n.global.locale.value,
    ...(opcoes.body && !formulario ? { 'Content-Type': 'application/json' } : {}),
    ...opcoes.headers,
  }
  let resposta: Response
  try {
    if (Capacitor.isNativePlatform()) {
      const url = new URL(import.meta.env.VITE_API_URL ?? '')
      url.pathname = `${url.pathname.replace(/\/+$/, '')}${rota}`
      url.search = consulta.toString()

      const {
        status,
        headers: headersResposta,
        data,
      } = await CapacitorHttp.request({
        url: url.href,
        method: opcoes.method,
        data: formulario ? await serializarFormulario(formulario) : opcoes.body,
        ...(formulario ? { dataType: 'formData' } : {}),
        ...(tempoLimiteMs === undefined
          ? {}
          : { connectTimeout: tempoLimiteMs, readTimeout: tempoLimiteMs }),
        headers: formulario ? { ...headers, 'Content-Type': 'multipart/form-data' } : headers,
      })
      const corpo = typeof data === 'string' ? data : JSON.stringify(data)
      resposta = new Response(status === 204 ? null : corpo || null, {
        status,
        headers: headersResposta,
      })
    } else {
      const endereco = consulta.size ? `${rota}?${consulta}` : rota
      resposta = await fetch(endereco, { ...opcoes, headers, ...(sinal ? { signal: sinal } : {}) })
    }
  } catch {
    sinal?.throwIfAborted()
    registrarErro({ evento: 'falha_rede', operacao })
    throw new Error(i18n.global.t('erros.conexao'))
  }

  sinal?.throwIfAborted()
  if (!resposta.ok) {
    const problema = (await resposta.json().catch(() => null)) as ProblemaApi | null
    sinal?.throwIfAborted()
    if (resposta.status >= 500) {
      registrarErro({
        evento: 'falha_api',
        operacao,
        status: resposta.status,
        requestId: resposta.headers.get('X-Request-ID'),
      })
    }
    const campos = problema?.erros ? Object.values(problema.erros).join(' ') : ''
    throw new ErroApi(
      resposta.status,
      campos || problema?.detail || i18n.global.t('erros.operacao'),
    )
  }

  if (resposta.status === 204) return undefined as T
  try {
    return (await resposta.json()) as T
  } catch {
    sinal?.throwIfAborted()
    registrarErro({
      evento: 'resposta_api_invalida',
      operacao,
      status: resposta.status,
      requestId: resposta.headers.get('X-Request-ID'),
    })
    throw new Error(i18n.global.t('erros.operacao'))
  }
}
