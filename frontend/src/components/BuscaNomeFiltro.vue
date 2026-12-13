<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'

type Item = { id: number; nome: string }

const props = defineProps<{
  id: string
  itens: Item[]
  rotuloLista: string
  mensagemVazia: string
  desabilitado: boolean
  erroId?: string
}>()
const valor = defineModel<string>({ required: true })
const { t, locale } = useI18n()
const aberto = ref(false)
const busca = ref('')
const indiceAtivo = ref(-1)
const listaId = computed(() => `${props.id}-opcoes`)
const opcoes = computed(() => {
  const trecho = busca.value.trim().toLocaleLowerCase(locale.value)
  return props.itens.filter(({ nome }) => nome.toLocaleLowerCase(locale.value).includes(trecho))
})
const opcaoAtiva = computed(() => opcoes.value[indiceAtivo.value])

function idOpcao(item: Item) {
  return `${listaId.value}-${item.id}`
}

function abrir() {
  if (aberto.value || props.desabilitado) return
  const nomeCompleto = valor.value.trim().toLocaleLowerCase(locale.value)
  busca.value = props.itens.some(
    ({ nome }) => nome.toLocaleLowerCase(locale.value) === nomeCompleto,
  )
    ? ''
    : valor.value
  aberto.value = true
}

function pesquisar(evento: Event) {
  busca.value = (evento.currentTarget as HTMLInputElement).value
  indiceAtivo.value = -1
  aberto.value = true
}

function fechar() {
  aberto.value = false
  indiceAtivo.value = -1
}

function escolher(item: Item) {
  valor.value = item.nome
  fechar()
}

async function mover(direcao: number) {
  abrir()
  const total = opcoes.value.length
  if (!total) return
  if (indiceAtivo.value === -1) indiceAtivo.value = direcao > 0 ? 0 : total - 1
  else indiceAtivo.value = (indiceAtivo.value + direcao + total) % total
  await nextTick()
  if (opcaoAtiva.value) {
    document.getElementById(idOpcao(opcaoAtiva.value))?.scrollIntoView?.({ block: 'nearest' })
  }
}

function confirmar(evento: KeyboardEvent) {
  if (evento.isComposing || !aberto.value || !opcaoAtiva.value) return
  evento.preventDefault()
  escolher(opcaoAtiva.value)
}

function cancelar(evento: KeyboardEvent) {
  if (evento.isComposing || !aberto.value) return
  evento.preventDefault()
  fechar()
}

watch(
  () => props.desabilitado,
  (desabilitado) => {
    if (desabilitado) fechar()
  },
)
</script>

<template>
  <div class="busca-nome">
    <input
      :id="id"
      v-model="valor"
      type="text"
      role="combobox"
      autocomplete="off"
      maxlength="100"
      :placeholder="t('transacoes.filtros.buscarNome')"
      :disabled="desabilitado"
      aria-autocomplete="list"
      :aria-expanded="aberto"
      :aria-controls="aberto ? listaId : undefined"
      :aria-activedescendant="opcaoAtiva ? idOpcao(opcaoAtiva) : undefined"
      :aria-invalid="Boolean(erroId) || undefined"
      :aria-describedby="erroId"
      @focus="abrir"
      @click="abrir"
      @input="pesquisar"
      @blur="fechar"
      @keydown.down.prevent="mover(1)"
      @keydown.up.prevent="mover(-1)"
      @keydown.enter="confirmar"
      @keydown.esc="cancelar"
    />
    <div v-if="aberto" class="sugestoes">
      <ul :id="listaId" role="listbox" :aria-label="rotuloLista">
        <li
          v-for="(item, indice) in opcoes"
          :id="idOpcao(item)"
          :key="item.id"
          role="option"
          :aria-selected="indice === indiceAtivo"
          @mousedown.prevent
          @click="escolher(item)"
        >
          {{ item.nome }}
        </li>
      </ul>
      <p v-if="!opcoes.length" role="status">{{ mensagemVazia }}</p>
    </div>
  </div>
</template>

<style scoped>
.busca-nome {
  position: relative;
}

.sugestoes {
  position: absolute;
  z-index: 2;
  inset-inline: 0;
  top: calc(100% + 6px);
  max-height: 224px;
  overflow: auto;
  padding: 4px;
  border: 1px solid var(--cor-borda-campo);
  border-radius: 8px;
  background: var(--cor-superficie);
  color: var(--cor-texto);
  box-shadow: 0 4px 12px var(--cor-sombra-painel);
}

.sugestoes ul {
  margin: 0;
  padding: 0;
  list-style: none;
}

.sugestoes li,
.sugestoes p {
  margin: 0;
  padding: 10px 8px;
  border-radius: 5px;
  overflow-wrap: anywhere;
}

.sugestoes li {
  display: flex;
  align-items: center;
  min-height: 44px;
  cursor: pointer;
}

.sugestoes li:hover,
.sugestoes li[aria-selected='true'] {
  background: var(--cor-superficie-hover);
}

.sugestoes p {
  color: var(--cor-texto-secundario);
}
</style>
