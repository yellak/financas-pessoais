<script setup lang="ts">
import { nextTick, ref, useId, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import type { Categoria } from '../services/categorias'
import { gruposApi, type GrupoOrcamentario } from '../services/grupos'
import { ErroApi } from '../services/http'
import type {
  CampoFiltroTransacao,
  FiltroTransacao,
  OperacaoFiltroTransacao,
} from '../services/transacoes'
import BuscaNomeFiltro from './BuscaNomeFiltro.vue'

const props = defineProps<{
  ocupado: boolean
  temFiltrosAplicados: boolean
  categorias: Categoria[]
}>()
const emit = defineEmits<{ aplicar: [filtros: FiltroTransacao[]] }>()
const { t, locale } = useI18n()
const router = useRouter()

const campos: CampoFiltroTransacao[] = [
  'DATA',
  'DESCRICAO',
  'CATEGORIA',
  'GRUPO_ORCAMENTARIO',
  'VALOR',
]
const operacoesTexto: OperacaoFiltroTransacao[] = ['IGUAL', 'CONTEM']
const operacoesOrdenaveis: OperacaoFiltroTransacao[] = [
  'IGUAL',
  'MAIOR',
  'MENOR',
  'MAIOR_OU_IGUAL',
  'MENOR_OU_IGUAL',
]

type LinhaFiltro = FiltroTransacao & { id: number }
const filtros = ref<LinhaFiltro[]>([])
const grupos = ref<GrupoOrcamentario[] | null>(null)
const carregandoGrupos = ref(false)
const falhaGrupos = ref(false)
const erro = ref('')
const idInvalido = ref<number | null>(null)
const botaoAdicionar = ref<HTMLButtonElement | null>(null)
const grupoId = useId()
let proximoId = 0

function operacoes(campo: CampoFiltroTransacao) {
  return campo === 'DATA' || campo === 'VALOR' ? operacoesOrdenaveis : operacoesTexto
}

function usaSugestoes(campo: CampoFiltroTransacao, operacao: OperacaoFiltroTransacao) {
  return operacao === 'IGUAL' && (campo === 'CATEGORIA' || campo === 'GRUPO_ORCAMENTARIO')
}

function itensDoCampo(campo: CampoFiltroTransacao) {
  return campo === 'CATEGORIA' ? props.categorias : (grupos.value ?? [])
}

async function carregarGrupos() {
  if (carregandoGrupos.value) return
  carregandoGrupos.value = true
  falhaGrupos.value = false
  try {
    grupos.value = (await gruposApi.listar()).sort((a, b) =>
      a.nome.localeCompare(b.nome, locale.value),
    )
  } catch (falha) {
    if (falha instanceof ErroApi && falha.status === 401) {
      await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    } else {
      falhaGrupos.value = true
    }
  } finally {
    carregandoGrupos.value = false
  }
}

watch(
  () =>
    filtros.value.some(
      ({ campo, operacao }) => campo === 'GRUPO_ORCAMENTARIO' && operacao === 'IGUAL',
    ),
  (precisaDeGrupos) => {
    if (precisaDeGrupos && grupos.value === null) void carregarGrupos()
  },
)

function limparErro() {
  erro.value = ''
  idInvalido.value = null
}

async function adicionar() {
  const id = proximoId++
  filtros.value.push({ id, campo: 'DATA', negar: false, operacao: 'IGUAL', valor: '' })
  await nextTick()
  document.getElementById(`${grupoId}-campo-${id}`)?.focus()
}

async function remover(indice: number) {
  filtros.value.splice(indice, 1)
  limparErro()
  await nextTick()
  const linha = filtros.value[Math.min(indice, filtros.value.length - 1)]
  if (linha) document.getElementById(`${grupoId}-campo-${linha.id}`)?.focus()
  else botaoAdicionar.value?.focus()
}

function mudarCampo(filtro: LinhaFiltro) {
  filtro.valor = ''
  if (!operacoes(filtro.campo).includes(filtro.operacao)) filtro.operacao = 'IGUAL'
}

function mensagemVazia(campo: CampoFiltroTransacao) {
  if (campo === 'CATEGORIA') return t('transacoes.filtros.semCategorias')
  if (carregandoGrupos.value) return t('transacoes.filtros.carregandoGrupos')
  if (falhaGrupos.value) return t('transacoes.filtros.falhaGrupos')
  return t('transacoes.filtros.semGrupos')
}

function aplicar() {
  limparErro()
  const dados: FiltroTransacao[] = []
  for (const { id, campo, negar, operacao, valor } of filtros.value) {
    const texto = valor.trim()
    let valorFiltro = valor
    if (!texto) {
      erro.value = t('transacoes.filtros.valorObrigatorio')
    } else if (usaSugestoes(campo, operacao)) {
      const nome = texto.toLocaleLowerCase(locale.value)
      const item = itensDoCampo(campo).find(
        (item) => item.nome.toLocaleLowerCase(locale.value) === nome,
      )
      if (item) valorFiltro = item.nome
      else if (campo === 'CATEGORIA') erro.value = t('transacoes.filtros.categoriaInvalida')
      else if (grupos.value === null) erro.value = mensagemVazia(campo)
      else erro.value = t('transacoes.filtros.grupoInvalido')
    } else if (campo === 'VALOR' && !/^[+-]?\d{1,17}(?:[.,]\d{1,2})?$/.test(texto)) {
      erro.value = t('transacoes.filtros.numeroInvalido')
    }
    if (erro.value) {
      idInvalido.value = id
      document.getElementById(`${grupoId}-valor-${id}`)?.focus()
      return
    }
    dados.push({
      campo,
      negar,
      operacao,
      valor: campo === 'VALOR' ? texto.replace(',', '.') : valorFiltro,
    })
  }
  emit('aplicar', dados)
}
</script>

<template>
  <form
    class="filters"
    :aria-labelledby="`${grupoId}-titulo`"
    @submit.prevent="aplicar"
    @input="limparErro"
  >
    <div class="filter-heading">
      <h3 :id="`${grupoId}-titulo`">{{ t('transacoes.filtros.titulo') }}</h3>
      <button
        ref="botaoAdicionar"
        class="text-button"
        type="button"
        :disabled="ocupado"
        @click="adicionar"
      >
        {{ t('transacoes.filtros.adicionar') }}
      </button>
    </div>
    <div v-if="erro" :id="`${grupoId}-erro`" class="notice error" role="alert">{{ erro }}</div>
    <template v-for="(filtro, indice) in filtros" :key="filtro.id">
      <p v-if="indice > 0" class="filter-conjunction">{{ t('transacoes.filtros.conjuncao') }}</p>
      <fieldset
        class="filter-row"
        :aria-label="t('transacoes.filtros.rotuloLinha', { numero: indice + 1 })"
        :disabled="ocupado"
      >
        <label class="field">
          <span>{{ t('transacoes.filtros.campo') }}</span>
          <select
            :id="`${grupoId}-campo-${filtro.id}`"
            v-model="filtro.campo"
            @change="mudarCampo(filtro)"
          >
            <option v-for="campo in campos" :key="campo" :value="campo">
              {{ t(`transacoes.filtros.campos.${campo}`) }}
            </option>
          </select>
        </label>
        <label class="filter-negation">
          <input v-model="filtro.negar" type="checkbox" />
          {{ t('transacoes.filtros.negar') }}
        </label>
        <label class="field">
          <span>{{ t('transacoes.filtros.operacao') }}</span>
          <select v-model="filtro.operacao">
            <option v-for="operacao in operacoes(filtro.campo)" :key="operacao" :value="operacao">
              {{ t(`transacoes.filtros.operacoes.${operacao}`) }}
            </option>
          </select>
        </label>
        <div v-if="usaSugestoes(filtro.campo, filtro.operacao)" class="field">
          <label :for="`${grupoId}-valor-${filtro.id}`">{{ t('transacoes.filtros.valor') }}</label>
          <BuscaNomeFiltro
            :id="`${grupoId}-valor-${filtro.id}`"
            :key="filtro.campo"
            v-model="filtro.valor"
            :itens="itensDoCampo(filtro.campo)"
            :rotulo-lista="
              t(
                filtro.campo === 'CATEGORIA'
                  ? 'transacoes.filtros.listaCategorias'
                  : 'transacoes.filtros.listaGrupos',
              )
            "
            :mensagem-vazia="mensagemVazia(filtro.campo)"
            :desabilitado="ocupado"
            :erro-id="idInvalido === filtro.id ? `${grupoId}-erro` : undefined"
            @update:model-value="limparErro"
          />
          <button
            v-if="filtro.campo === 'GRUPO_ORCAMENTARIO' && falhaGrupos"
            type="button"
            class="text-button"
            @click="carregarGrupos"
          >
            {{ t('transacoes.filtros.recarregarGrupos') }}
          </button>
        </div>
        <label v-else class="field">
          <span>{{ t('transacoes.filtros.valor') }}</span>
          <input
            :id="`${grupoId}-valor-${filtro.id}`"
            :key="filtro.campo"
            v-model="filtro.valor"
            :type="filtro.campo === 'DATA' ? 'date' : 'text'"
            maxlength="500"
            :aria-invalid="idInvalido === filtro.id || undefined"
            :aria-describedby="idInvalido === filtro.id ? `${grupoId}-erro` : undefined"
          />
        </label>
        <button
          class="text-button danger-text"
          type="button"
          :aria-label="t('transacoes.filtros.removerLinha', { numero: indice + 1 })"
          @click="remover(indice)"
        >
          {{ t('transacoes.filtros.remover') }}
        </button>
      </fieldset>
    </template>
    <button
      v-if="filtros.length || temFiltrosAplicados"
      class="button secondary apply-filters"
      type="submit"
      :disabled="ocupado"
    >
      {{ t('transacoes.filtros.aplicar') }}
    </button>
  </form>
</template>

<style scoped>
.filters {
  padding: 12px 24px 16px;
  border-bottom: 1px solid var(--cor-divisor);
}
.filter-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.filter-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr) minmax(0, 1.4fr) auto;
  align-items: end;
  gap: 12px;
  margin: 8px 0 0;
  padding: 0;
  border: 0;
  min-inline-size: 0;
}
.filter-row .field {
  margin: 0;
  min-width: 0;
  font-size: 13px;
}
.filter-row .field > span,
.filter-row .field > label {
  font-weight: 650;
}
.filter-negation {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 44px;
  font-size: 13px;
  cursor: pointer;
}
.filter-negation input {
  margin: 0;
  accent-color: var(--cor-primaria);
}
.filter-row button {
  min-height: 44px;
}
.filter-conjunction {
  margin: 12px 0 0;
  color: var(--cor-texto-secundario);
  font-size: 13px;
  font-weight: 650;
}
.apply-filters {
  margin-top: 14px;
}
@media (max-width: 760px) {
  .filters {
    padding-inline: 18px;
  }
  .filter-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .filter-row button {
    grid-column: 2;
    justify-self: end;
  }
}
@media (max-width: 420px) {
  .filter-row {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
  .filter-row .field {
    grid-column: span 2;
  }
  .filter-row .field:first-child {
    grid-column: span 3;
  }
  .filter-row .field input,
  .filter-row .field select {
    padding-inline: 8px;
  }
  .filter-row button {
    grid-column: 3 / -1;
  }
}
</style>
