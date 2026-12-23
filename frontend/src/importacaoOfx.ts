import { shallowRef } from 'vue'
import type { ResultadoImportacaoOfx, TransacaoPendenteOfx } from './services/importacaoOfx'

export const revisaoOfx = shallowRef<{
  id: string
  arquivo: string
  transacoes: TransacaoPendenteOfx[]
} | null>(null)

export const resultadoImportacaoOfx = shallowRef<ResultadoImportacaoOfx | null>(null)
