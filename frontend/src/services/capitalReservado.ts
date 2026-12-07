import { requisitar } from './http'
import { cabecalhoCsrf } from './sessao'

export const locaisReserva = ['RENDA_FIXA', 'POUPANCA'] as const
export type LocalReserva = (typeof locaisReserva)[number]

export interface PropositoReservaInput {
  nome: string
  localReserva: LocalReserva
  valorEstimado: string | null
}

export interface PropositoReserva extends PropositoReservaInput {
  id: number
  valorReservado: string
}

export interface ReservaPendenteInput {
  propositoId: number
  valorReservado: string
}

export interface ReservaPendente extends ReservaPendenteInput {
  id: number
}

export interface TotaisCapitalReservado {
  totalReservado: string
  totaisPorLocal: Record<LocalReserva, string>
}

export interface CapitalReservado {
  propositos: PropositoReserva[]
  reservasPendentes: ReservaPendente[]
  resumo: {
    propositos: TotaisCapitalReservado
    reservasPendentes: TotaisCapitalReservado
    valorEsperado: string
    valorEsperadoAtingido: boolean
  }
}

const rota = '/api/capital-reservado'
const propositos = `${rota}/propositos`
const reservas = `${rota}/reservas`

export const capitalReservadoApi = {
  consultar: () => requisitar<CapitalReservado>('capitalReservado.consultar', rota),
  criarProposito: async (dados: PropositoReservaInput & { valorReservado?: string }) =>
    requisitar<PropositoReserva>('capitalReservado.criarProposito', propositos, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizarProposito: async (id: number, dados: PropositoReservaInput) =>
    requisitar<PropositoReserva>('capitalReservado.atualizarProposito', `${propositos}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluirProposito: async (id: number) =>
    requisitar<void>('capitalReservado.excluirProposito', `${propositos}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
  criarReserva: async (dados: ReservaPendenteInput) =>
    requisitar<ReservaPendente>('capitalReservado.criarReserva', reservas, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  atualizarReserva: async (id: number, dados: ReservaPendenteInput) =>
    requisitar<ReservaPendente>('capitalReservado.atualizarReserva', `${reservas}/${id}`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify(dados),
    }),
  excluirReserva: async (id: number) =>
    requisitar<void>('capitalReservado.excluirReserva', `${reservas}/${id}`, {
      method: 'DELETE',
      headers: await cabecalhoCsrf(),
    }),
  atualizarValorEsperado: async (valorEsperado: string) =>
    requisitar<void>('capitalReservado.atualizarValorEsperado', `${rota}/valor-esperado`, {
      method: 'PUT',
      headers: await cabecalhoCsrf(),
      body: JSON.stringify({ valorEsperado }),
    }),
  aplicarReservas: async () =>
    requisitar<void>('capitalReservado.aplicarReservas', `${reservas}/aplicar`, {
      method: 'POST',
      headers: await cabecalhoCsrf(),
    }),
}
