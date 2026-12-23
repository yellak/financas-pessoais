import { ErroApi, requisitar } from './http'

interface Credenciais {
  email: string
  senha: string
}

interface Usuario {
  id: number
  email: string
  criadoEm: string
}

interface TokenCsrf {
  headerName: string
  token: string
}

const rota = '/api/sessao'
const tempoTotalConexaoMs = 75_000
const tempoPorTentativaMs = 10_000
const intervaloTentativasMs = 5_000

export async function cabecalhoCsrf() {
  const { headerName, token } = await requisitar<TokenCsrf>('sessao.csrf', `${rota}/csrf`)
  return { [headerName]: token }
}

async function consultarSessao(tempoLimiteMs?: number) {
  try {
    return await requisitar<Usuario>('sessao.atual', rota, { tempoLimiteMs })
  } catch (erro) {
    if (erro instanceof ErroApi && erro.status === 401) return null
    throw erro
  }
}

export const sessaoApi = {
  cadastrar: (dados: Credenciais & { codigoConvite: string }) =>
    requisitar<Usuario>('usuarios.cadastrar', '/api/usuarios', {
      method: 'POST',
      body: JSON.stringify(dados),
    }),
  atual: consultarSessao,
  async aguardarDisponibilidade() {
    const prazo = Date.now() + tempoTotalConexaoMs
    for (;;) {
      const tempoLimite = Math.min(tempoPorTentativaMs, prazo - Date.now())
      try {
        return await consultarSessao(tempoLimite)
      } catch (erro) {
        if (erro instanceof ErroApi && erro.status < 500) throw erro
        if (prazo - Date.now() <= intervaloTentativasMs) throw erro
        await new Promise((resolver) => setTimeout(resolver, intervaloTentativasMs))
        if (Date.now() >= prazo) throw erro
      }
    }
  },
  async entrar(credenciais: Credenciais) {
    const csrf = await cabecalhoCsrf()
    await requisitar<void>('sessao.entrar', rota, {
      method: 'POST',
      headers: { ...csrf, 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
      body: new URLSearchParams({ ...credenciais }).toString(),
    })
  },
  async sair() {
    await requisitar<void>('sessao.sair', rota, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    })
  },
}
