<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { erroOrcamento } from '../orcamento'
import {
  orcamentosApi,
  type ConsumoOrcamento,
  type TransacaoAcompanhamento,
} from '../services/orcamentos'
import { formatarReais } from '../valores'

const props = defineProps<{
  orcamentoId: number
  classificacao: ConsumoOrcamento['classificacao']
}>()
const { t, locale } = useI18n()
const router = useRouter()
const transacoes = ref<TransacaoAcompanhamento[]>([])
const carregando = ref(true)
const erro = ref('')
const tentativa = ref(0)
const formatoData = computed(() => new Intl.DateTimeFormat(locale.value, { timeZone: 'UTC' }))
const formatoReais = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'currency',
      currency: 'BRL',
      signDisplay: 'always',
    }),
)

watch(
  tentativa,
  async (_, __, cancelar) => {
    let vigente = true
    cancelar(() => (vigente = false))
    carregando.value = true
    erro.value = ''
    try {
      const resultado = await orcamentosApi.listarTransacoes(props.orcamentoId, props.classificacao)
      if (vigente) transacoes.value = resultado
    } catch (falha) {
      if (vigente) {
        const mensagem = await erroOrcamento(falha, router)
        if (vigente) erro.value = mensagem
      }
    } finally {
      if (vigente) carregando.value = false
    }
  },
  { immediate: true },
)
</script>

<template>
  <div class="transacoes-orcamento">
    <h3>{{ t('dashboard.orcamento.transacoes.titulo') }}</h3>
    <p v-if="carregando" class="mensagem" role="status">
      {{ t('dashboard.orcamento.transacoes.carregando') }}
    </p>
    <div v-else-if="erro" class="notice error" role="alert">
      {{ erro }}
      <button type="button" class="text-button" @click="tentativa++">
        {{ t('dashboard.tentarNovamente') }}
      </button>
    </div>
    <p v-else-if="!transacoes.length" class="mensagem" role="status">
      {{ t('dashboard.orcamento.transacoes.vazio') }}
    </p>
    <ul v-else class="lista-transacoes" role="list">
      <li v-for="transacao in transacoes" :key="transacao.id">
        <div>
          <strong>{{ transacao.descricao }}</strong>
          <div class="metadados">
            <time :datetime="transacao.data">
              {{ formatoData.format(new Date(`${transacao.data}T00:00:00Z`)) }}
            </time>
            <span>{{ transacao.categoriaNome }}</span>
          </div>
        </div>
        <span class="valor" :class="{ negativo: transacao.valor.startsWith('-') }">
          {{ formatarReais(transacao.valor, formatoReais) }}
        </span>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.transacoes-orcamento {
  padding: 12px 14px;
  border-top: 1px solid var(--cor-divisor);
}

h3 {
  margin: 0;
  font-size: 14px;
}

.mensagem,
.metadados {
  color: var(--cor-texto-secundario);
  font-size: 12px;
}

.mensagem,
.lista-transacoes,
.notice {
  margin: 8px 0 0;
}

.lista-transacoes {
  padding: 0;
  list-style: none;
}

.lista-transacoes > li {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 4px 12px;
  padding: 8px 0;
}

.lista-transacoes > li + li {
  border-top: 1px solid var(--cor-divisor);
}

.lista-transacoes > li > div {
  flex: 1 1 160px;
  min-width: 0;
}

.metadados {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 8px;
  margin-top: 3px;
}

.valor {
  margin-inline-start: auto;
  color: var(--cor-valor-positivo);
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.valor.negativo {
  color: var(--cor-valor-negativo);
}
</style>
