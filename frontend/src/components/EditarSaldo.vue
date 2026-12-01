<script setup lang="ts">
import { nextTick, onMounted, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { ErroApi } from '../services/http'
import { transacoesApi } from '../services/transacoes'
import AppModal from './AppModal.vue'

const emit = defineEmits<{ fechar: []; salvo: [] }>()
const { t } = useI18n()
const router = useRouter()
const campoId = useId()
const campoValor = ref<HTMLInputElement | null>(null)
const valor = ref('')
const erro = ref('')
const carregando = ref(true)
const carregado = ref(false)
const salvando = ref(false)

async function tratarErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return
  }
  erro.value = falha instanceof Error ? falha.message : t('erros.inesperado')
}

async function carregar() {
  carregando.value = true
  erro.value = ''
  try {
    valor.value = (await transacoesApi.saldoAtual()).valor.replace('.', ',')
    carregado.value = true
  } catch (falha) {
    await tratarErro(falha)
  } finally {
    carregando.value = false
  }
  await nextTick()
  campoValor.value?.focus()
}

async function salvar() {
  if (salvando.value) return
  const decimal = valor.value.trim().replace(',', '.')
  if (!/^[+-]?\d{1,37}(?:\.\d{1,2})?$/.test(decimal)) {
    erro.value = t('transacoes.saldo.valorInvalido')
    campoValor.value?.focus()
    return
  }

  erro.value = ''
  salvando.value = true
  try {
    await transacoesApi.atualizarSaldoAtual(decimal)
    emit('salvo')
  } catch (falha) {
    await tratarErro(falha)
  } finally {
    salvando.value = false
  }
}

onMounted(carregar)
</script>

<template>
  <AppModal :titulo="t('transacoes.saldo.editar')" :ocupado="salvando" @fechar="emit('fechar')">
    <div v-if="carregando" class="empty-state" role="status">
      {{ t('transacoes.saldo.carregando') }}
    </div>
    <div v-else class="balance-editor">
      <p v-if="erro" class="notice error" role="alert">{{ erro }}</p>
      <form v-if="carregado" :aria-busy="salvando" novalidate @submit.prevent="salvar">
        <p :id="`${campoId}-ajuda`" class="form-hint">{{ t('transacoes.saldo.orientacao') }}</p>
        <div class="field">
          <label :for="campoId">{{ t('transacoes.saldo.valorAtual') }}</label>
          <input
            :id="campoId"
            ref="campoValor"
            v-model="valor"
            type="text"
            autocomplete="off"
            :aria-describedby="`${campoId}-ajuda`"
            :disabled="salvando"
            required
          />
        </div>
        <div class="form-actions">
          <button class="button primary" type="submit" :disabled="salvando">
            {{ t(salvando ? 'comum.salvando' : 'comum.salvarAlteracoes') }}
          </button>
          <button
            class="button secondary"
            type="button"
            :disabled="salvando"
            @click="emit('fechar')"
          >
            {{ t('comum.cancelar') }}
          </button>
        </div>
      </form>
      <button v-else class="button secondary" type="button" @click="carregar">
        {{ t('transacoes.saldo.tentarNovamente') }}
      </button>
    </div>
  </AppModal>
</template>

<style scoped>
.balance-editor {
  padding: 24px;
}
@media (max-width: 760px) {
  .balance-editor {
    padding: 20px 18px;
  }
}
</style>
