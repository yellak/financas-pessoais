<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { erroDistribuicao, normalizarValorDistribuicao } from '../distribuicaoValor'
import { distribuicaoValorApi, type GastoDistribuicao } from '../services/distribuicaoValor'
import { paraCampoDecimal } from '../valores'
import AppModal from './AppModal.vue'

const props = defineProps<{ gasto: GastoDistribuicao | null }>()
const emit = defineEmits<{ fechar: []; salvo: [mensagem: string] }>()
const { t } = useI18n()
const router = useRouter()

const nome = ref(props.gasto?.nome ?? '')
const valor = ref(paraCampoDecimal(props.gasto?.valor ?? null))
const campoNome = ref<HTMLInputElement | null>(null)
const campoValor = ref<HTMLInputElement | null>(null)
const erro = ref('')
const campoInvalido = ref<'nome' | 'valor' | null>(null)
const salvando = ref(false)

function limparErro() {
  erro.value = ''
  campoInvalido.value = null
}

async function salvar() {
  if (salvando.value) return
  limparErro()

  const nomeGasto = nome.value.trim()
  if (!nomeGasto || nomeGasto.length > 100 || nomeGasto.includes('\0')) {
    erro.value = t('distribuicao.gasto.nomeInvalido', { maximo: 100 })
    campoInvalido.value = 'nome'
    campoNome.value?.focus()
    return
  }

  const valorGasto = normalizarValorDistribuicao(valor.value)
  if (valorGasto === null) {
    erro.value = t('distribuicao.valorInvalido')
    campoInvalido.value = 'valor'
    campoValor.value?.focus()
    return
  }

  salvando.value = true
  try {
    const dados = { nome: nomeGasto, valor: valorGasto }
    if (props.gasto) await distribuicaoValorApi.atualizarGasto(props.gasto.id, dados)
    else await distribuicaoValorApi.criarGasto(dados)
    emit(
      'salvo',
      t(props.gasto ? 'distribuicao.sucesso.atualizado' : 'distribuicao.sucesso.criado'),
    )
  } catch (falha) {
    erro.value = await erroDistribuicao(falha, router)
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <AppModal
    :titulo="t(gasto ? 'distribuicao.gasto.editar' : 'distribuicao.gasto.novo')"
    :ocupado="salvando"
    @fechar="emit('fechar')"
  >
    <form class="category-form" novalidate @submit.prevent="salvar">
      <p v-if="erro" class="notice error" role="alert">{{ erro }}</p>
      <label class="field">
        {{ t('distribuicao.gasto.nome') }}
        <input
          ref="campoNome"
          v-model="nome"
          maxlength="100"
          required
          :disabled="salvando"
          :aria-invalid="campoInvalido === 'nome' || undefined"
          @input="limparErro"
        />
      </label>
      <label class="field">
        {{ t('distribuicao.gasto.valor') }}
        <input
          ref="campoValor"
          v-model="valor"
          inputmode="decimal"
          required
          :disabled="salvando"
          :aria-invalid="campoInvalido === 'valor' || undefined"
          @input="limparErro"
        />
      </label>
      <div class="form-actions">
        <button type="button" class="button secondary" :disabled="salvando" @click="emit('fechar')">
          {{ t('comum.cancelar') }}
        </button>
        <button type="submit" class="button primary" :disabled="salvando">
          {{
            t(
              salvando
                ? 'comum.salvando'
                : gasto
                  ? 'comum.salvarAlteracoes'
                  : 'distribuicao.gasto.cadastrar',
            )
          }}
        </button>
      </div>
    </form>
  </AppModal>
</template>
