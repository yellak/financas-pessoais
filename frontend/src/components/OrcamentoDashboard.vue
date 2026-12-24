<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import AppModal from './AppModal.vue'
import ListaAcompanhamentoOrcamento from './ListaAcompanhamentoOrcamento.vue'
import { erroOrcamento, formatarCompetencia } from '../orcamento'
import { orcamentosApi, type AcompanhamentoOrcamento } from '../services/orcamentos'

const props = defineProps<{ competencia: string }>()
const { t, locale } = useI18n()
const router = useRouter()
const tituloId = useId()
const acompanhamento = ref<AcompanhamentoOrcamento | null>(null)
const carregando = ref(true)
const erro = ref('')
const tentativa = ref(0)
const todosAbertos = ref(false)
const mes = computed(() => formatarCompetencia(props.competencia, locale.value))

watch(
  [() => props.competencia, tentativa],
  async ([competencia], _, cancelar) => {
    let vigente = true
    cancelar(() => (vigente = false))
    acompanhamento.value = null
    todosAbertos.value = false
    erro.value = ''
    carregando.value = true
    try {
      const resultado = await orcamentosApi.acompanhar(competencia)
      if (vigente) acompanhamento.value = resultado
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
  <section class="panel orcamento-dashboard" :aria-labelledby="tituloId" :aria-busy="carregando">
    <div class="cabecalho-orcamento">
      <h2 :id="tituloId">{{ t('orcamentos.titulo') }}</h2>
      <p>{{ mes }}</p>
    </div>

    <div class="corpo-orcamento">
      <p v-if="carregando" class="mensagem" role="status">
        {{ t('dashboard.orcamento.carregando') }}
      </p>
      <div v-else-if="erro" class="notice error" role="alert">
        {{ erro }}
        <button type="button" class="text-button" @click="tentativa++">
          {{ t('dashboard.tentarNovamente') }}
        </button>
      </div>
      <template v-else-if="acompanhamento">
        <p v-if="acompanhamento.orcamentoId === null" class="mensagem">
          {{ t('dashboard.orcamento.semOrcamento') }}
        </p>
        <p v-else-if="!acompanhamento.itens.length" class="mensagem">
          {{ t('dashboard.orcamento.semDespesas') }}
        </p>
        <template v-else>
          <ListaAcompanhamentoOrcamento :itens="acompanhamento.itens.slice(0, 4)" />
          <div class="rodape-orcamento">
            <button
              type="button"
              class="button secondary"
              aria-haspopup="dialog"
              @click="todosAbertos = true"
            >
              {{ t('dashboard.orcamento.verTodos') }}
            </button>
          </div>
          <AppModal
            v-if="todosAbertos"
            :titulo="t('dashboard.orcamento.tituloTodos', { mes })"
            @fechar="todosAbertos = false"
          >
            <div class="corpo-orcamento">
              <ListaAcompanhamentoOrcamento
                :itens="acompanhamento.itens"
                :orcamento-id="acompanhamento.orcamentoId"
              />
            </div>
          </AppModal>
        </template>
      </template>
    </div>
  </section>
</template>

<style scoped>
.orcamento-dashboard {
  margin-top: 24px;
}

.cabecalho-orcamento,
.corpo-orcamento {
  padding: 20px 24px;
}

.cabecalho-orcamento {
  border-bottom: 1px solid var(--cor-divisor);
}

.cabecalho-orcamento h2 {
  font-size: 21px;
}

.cabecalho-orcamento p,
.mensagem {
  margin: 0;
  color: var(--cor-texto-secundario);
  font-size: 13px;
}

.cabecalho-orcamento p {
  margin-top: 8px;
}

.rodape-orcamento {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

@media (max-width: 420px) {
  .cabecalho-orcamento,
  .corpo-orcamento {
    padding: 16px;
  }
}
</style>
