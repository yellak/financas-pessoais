<script setup lang="ts">
import { Capacitor } from '@capacitor/core'
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { revisaoOfx } from '../importacaoOfx'
import { ErroApi } from '../services/http'
import { importacaoOfxApi } from '../services/importacaoOfx'

const props = defineProps<{ desabilitado?: boolean; rotulo?: string }>()
const emit = defineEmits<{ iniciar: []; erro: [string]; sucesso: [string] }>()
const importando = defineModel<boolean>('importando', { default: false })
const { t } = useI18n()
const router = useRouter()
const seletor = ref<HTMLInputElement | null>(null)
const tiposArquivo = Capacitor.isNativePlatform() ? undefined : '.ofx'

async function lerArquivo(evento: Event) {
  const campo = evento.currentTarget as HTMLInputElement
  const arquivo = campo.files?.item(0)
  campo.value = ''
  if (!arquivo || importando.value || props.desabilitado) return
  emit('iniciar')
  if (arquivo.size > 1024 ** 2) {
    emit('erro', t('transacoes.importacao.tamanhoArquivo'))
    return
  }
  importando.value = true
  try {
    const revisao = await importacaoOfxApi.preparar(arquivo)
    if (!revisao.id || !revisao.transacoes.length) {
      emit('sucesso', t('transacoes.importacao.semNovas'))
      return
    }
    revisaoOfx.value = { ...revisao, id: revisao.id, arquivo: arquivo.name }
    await router.push({ name: 'transacoes-a-inserir' })
    if (router.currentRoute.value.name !== 'transacoes-a-inserir') revisaoOfx.value = null
  } catch (falha) {
    if (falha instanceof ErroApi && falha.status === 401) {
      await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    } else {
      emit('erro', falha instanceof Error ? falha.message : t('erros.inesperado'))
    }
  } finally {
    importando.value = false
  }
}
</script>

<template>
  <input ref="seletor" type="file" :accept="tiposArquivo" hidden @change="lerArquivo" />
  <button
    class="button secondary"
    type="button"
    :disabled="desabilitado || importando"
    @click="seletor?.click()"
  >
    {{
      importando
        ? t('transacoes.importacao.validando')
        : (rotulo ?? t('transacoes.importacao.importar'))
    }}
  </button>
</template>
