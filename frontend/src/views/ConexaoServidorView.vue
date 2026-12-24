<script setup lang="ts">
import { Capacitor } from '@capacitor/core'
import { onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { detectarEsperaServidor, type EstadoDeEspera } from '@/services/esperaServidor'

const props = defineProps<{ conectando?: boolean }>()
const { t } = useI18n()
const rota = useRoute()
const router = useRouter()
const botao = ref<HTMLButtonElement | null>(null)
const espera = ref<EstadoDeEspera>('padrao')
const mensagensEspera = {
  padrao: {
    titulo: 'autenticacao.conexao.conectando',
    descricao: 'autenticacao.conexao.tempoDeEspera',
  },
  render: {
    titulo: 'autenticacao.conexao.renderIniciando',
    descricao: 'autenticacao.conexao.renderEspera',
  },
  temporaria: {
    titulo: 'autenticacao.conexao.temporariamenteIndisponivel',
    descricao: 'autenticacao.conexao.aguardandoServidor',
  },
} as const

onMounted(() => botao.value?.focus())

watch(
  () => props.conectando,
  (conectando, _, limpar) => {
    espera.value = 'padrao'
    if (!conectando || !Capacitor.isNativePlatform()) return

    let vigente = true
    const temporizador = setTimeout(async () => {
      const estado = await detectarEsperaServidor()
      if (vigente) espera.value = estado
    }, 1_000)
    limpar(() => {
      vigente = false
      clearTimeout(temporizador)
    })
  },
  { immediate: true },
)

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
        <h1 id="titulo-conexao">{{ t(mensagensEspera[espera].titulo) }}</h1>
        <p>{{ t(mensagensEspera[espera].descricao) }}</p>
        <div v-if="espera !== 'padrao'" class="progresso-inicializacao" aria-hidden="true"></div>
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

.progresso-inicializacao {
  width: min(100%, 240px);
  height: 6px;
  margin: 24px auto 0;
  overflow: hidden;
  border-radius: 999px;
  background: var(--cor-superficie-hover);
}

.progresso-inicializacao::before {
  display: block;
  width: 38%;
  height: 100%;
  border-radius: inherit;
  background: var(--cor-destaque);
  content: '';
  animation: inicializando 1.6s ease-in-out infinite;
}

@keyframes inicializando {
  from {
    transform: translateX(-100%);
  }
  to {
    transform: translateX(365%);
  }
}

@media (prefers-reduced-motion: reduce) {
  .progresso-inicializacao::before {
    margin-inline: auto;
    animation: none;
  }
}
</style>
