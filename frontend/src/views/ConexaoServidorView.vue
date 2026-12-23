<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'

defineProps<{ conectando?: boolean }>()
const { t } = useI18n()
const rota = useRoute()
const router = useRouter()
const botao = ref<HTMLButtonElement | null>(null)

onMounted(() => botao.value?.focus())

function tentarNovamente() {
  const caminho = rota.query.destino
  if (typeof caminho === 'string' && caminho.startsWith('/') && !caminho.startsWith('//')) {
    const destino = router.resolve(caminho)
    if (destino.matched.length && destino.name !== 'conexao') return router.replace(destino)
  }
  return router.replace('/')
}
</script>

<template>
  <main class="page conexao" aria-labelledby="titulo-conexao">
    <section class="panel empty-state">
      <div v-if="conectando" role="status">
        <h1 id="titulo-conexao">{{ t('autenticacao.conexao.conectando') }}</h1>
        <p>{{ t('autenticacao.conexao.tempoDeEspera') }}</p>
      </div>
      <template v-else>
        <h1 id="titulo-conexao">{{ t('autenticacao.conexao.indisponivel') }}</h1>
        <p role="alert">{{ t('erros.conexao') }}</p>
        <button ref="botao" type="button" class="button primary" @click="tentarNovamente">
          {{ t('autenticacao.conexao.tentarNovamente') }}
        </button>
      </template>
    </section>
  </main>
</template>

<style scoped>
.conexao h1 {
  color: var(--cor-titulo-lista-vazia);
  margin: 0 0 8px;
}

.conexao button {
  margin-top: 20px;
}
</style>
