<script setup lang="ts">
import { ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import AppMenu from './components/AppMenu.vue'
import { useI18n } from 'vue-i18n'
import { sessaoApi } from '@/services/sessao'
import { conectandoServidor } from './router'
import ConexaoServidorView from './views/ConexaoServidorView.vue'

const { t } = useI18n()
const rota = useRoute()
const router = useRouter()
const saindo = ref(false)
const erroAoSair = ref('')

watch(router.currentRoute, () => {
  erroAoSair.value = ''
})

async function sair() {
  if (saindo.value) return
  const rotaDaTentativa = router.currentRoute.value
  saindo.value = true
  erroAoSair.value = ''
  try {
    await sessaoApi.sair()
    await router.replace({ name: 'login' })
  } catch (falha) {
    if (router.currentRoute.value === rotaDaTentativa) {
      erroAoSair.value = falha instanceof Error ? falha.message : t('erros.inesperado')
    }
  } finally {
    saindo.value = false
  }
}
</script>

<template>
  <header class="app-header">
    <div class="header-content">
      <div class="brand-group">
        <RouterLink
          v-if="!conectandoServidor"
          :to="rota.name === 'login' ? '/login' : '/'"
          class="brand"
        >
          {{ t('app.nome') }}
        </RouterLink>
        <span v-else class="brand">{{ t('app.nome') }}</span>
        <p class="brand-tagline">{{ t('app.chamada') }}</p>
      </div>
      <div
        v-if="
          !conectandoServidor &&
          rota.matched.length &&
          rota.name !== 'login' &&
          rota.name !== 'conexao'
        "
        class="header-actions"
      >
        <button
          v-if="rota.meta.requerSessao"
          type="button"
          class="button secondary sair"
          :disabled="saindo"
          @click="sair"
        >
          {{ t(saindo ? 'autenticacao.saindo' : 'autenticacao.sair') }}
        </button>
        <AppMenu />
      </div>
    </div>
  </header>
  <div v-if="erroAoSair && rota.meta.requerSessao" class="page erro-sessao">
    <p class="notice error" role="alert">{{ erroAoSair }}</p>
  </div>
  <ConexaoServidorView v-if="conectandoServidor" conectando />
  <RouterView v-else />
</template>

<style>
@import './assets/main.css';

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.sair {
  min-height: 44px;
}

.erro-sessao {
  padding-top: 16px;
  padding-bottom: 0;
}

.erro-sessao .notice {
  margin: 0;
}
</style>
