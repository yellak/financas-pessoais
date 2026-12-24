<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { onBeforeRouteLeave, RouterLink, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import { resultadoImportacaoOfx, revisaoOfx } from '../importacaoOfx'
import { categoriasApi, type Categoria } from '../services/categorias'
import { ErroApi } from '../services/http'
import { importacaoOfxApi, type AjusteOfx } from '../services/importacaoOfx'
import { formatarReais, normalizarValorMonetario, paraCampoDecimal } from '../valores'

const { t, locale } = useI18n()
const router = useRouter()
const lote = revisaoOfx.value
const categorias = ref<Categoria[]>([])
const carregandoCategorias = ref(true)
const falhaCategorias = ref('')
const erro = ref('')
const itemAberto = ref<number | null>(0)
const indicesRemovidos: number[] = []
const destino = ref<string | null>(null)
const operacao = ref<'finalizar' | 'descartar' | null>(null)
const titulo = ref<HTMLHeadingElement | null>(null)
const podeAbrirCalendario = typeof HTMLInputElement.prototype.showPicker === 'function'
const formatoData = computed(() => {
  const formatador = new Intl.DateTimeFormat(locale.value, {
    calendar: 'gregory',
    numberingSystem: 'latn',
    timeZone: 'UTC',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  })
  const partes = formatador.formatToParts(new Date('2000-12-31T00:00:00Z'))
  const comSeparadores = partes.map(({ type, value }) => {
    if (type === 'literal') return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    return `(?<${type}>[0-9]{${type === 'year' ? '4' : '1,2'}})`
  })
  const soDigitos = partes
    .filter(({ type }) => type !== 'literal')
    .map(({ type }) => `(?<${type}>[0-9]{${type === 'year' ? '4' : '2'}})`)
  return {
    formatador,
    comSeparadores: new RegExp(`^${comSeparadores.join('')}$`),
    soDigitos: new RegExp(`^${soDigitos.join('')}$`),
  }
})
const itens = ref(
  lote?.transacoes.map((transacao, indiceOriginal) => ({
    indiceOriginal,
    data: transacao.data ?? '',
    dataDigitada: formatarData(transacao.data ?? ''),
    dataInvalida: false,
    descricao: transacao.descricao,
    categoriaId: 0,
    valor: paraCampoDecimal(transacao.valor?.replace(/^-/, '') ?? null),
    receita: !transacao.valor?.startsWith('-'),
  })) ?? [],
)
const categoriasPorId = computed(
  () => new Map(categorias.value.map((item) => [item.id, item.nome])),
)
const categoriasOrdenadas = computed(() =>
  [...categorias.value].sort((a, b) => a.nome.localeCompare(b.nome, locale.value)),
)
const formatoValor = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'currency',
      currency: 'BRL',
      signDisplay: 'always',
    }),
)

type Item = (typeof itens.value)[number]

function valorNormalizado(item: Item) {
  const magnitude = normalizarValorMonetario(item.valor.trim().replace(/^[+−-]/, ''))
  return magnitude && magnitude !== '0.00' ? `${item.receita ? '' : '-'}${magnitude}` : null
}

function dataValida(valor: string) {
  if (!/^[0-9]{4}-[0-9]{2}-[0-9]{2}$/.test(valor) || valor.startsWith('0000')) return false
  const data = new Date(`${valor}T00:00:00Z`)
  return Number.isFinite(data.valueOf()) && data.toISOString().slice(0, 10) === valor
}

function formatarData(valor: string) {
  if (!dataValida(valor)) return ''
  return formatoData.value.formatador
    .formatToParts(new Date(`${valor}T00:00:00Z`))
    .map(({ type, value }) => (type === 'year' ? value.padStart(4, '0') : value))
    .join('')
}

function digitarData(item: Item, evento: Event) {
  item.dataDigitada = (evento.currentTarget as HTMLInputElement).value
  const texto = item.dataDigitada.trim()
  const { comSeparadores, soDigitos } = formatoData.value
  const partes = (comSeparadores.exec(texto) ?? soDigitos.exec(texto))?.groups
  const { year, month, day } = partes ?? {}
  const iso =
    year && month && day ? `${year}-${month.padStart(2, '0')}-${day.padStart(2, '0')}` : ''
  item.data = dataValida(iso) ? iso : ''
  item.dataInvalida = false
}

function normalizarData(item: Item) {
  if (item.data) item.dataDigitada = formatarData(item.data)
  item.dataInvalida = Boolean(item.dataDigitada.trim()) && !item.data
}

function escolherData(item: Item, evento: Event) {
  item.data = (evento.currentTarget as HTMLInputElement).value
  item.dataDigitada = formatarData(item.data)
  item.dataInvalida = false
}

function abrirCalendario(indice: number) {
  const campo = document.getElementById(`ofx-calendario-${indice}`) as HTMLInputElement | null
  campo?.showPicker()
}

watch(locale, () => {
  for (const item of itens.value) normalizarData(item)
})

function dadosDoItem(item: Item): AjusteOfx | null {
  const descricao = item.descricao.trim()
  const valor = valorNormalizado(item)
  if (
    !dataValida(item.data) ||
    !categoriasPorId.value.has(item.categoriaId) ||
    !descricao ||
    descricao.length > 500 ||
    valor === null
  )
    return null
  return { data: item.data, descricao, categoriaId: item.categoriaId, valor }
}

const dados = computed(() => itens.value.map(dadosDoItem))
const prontas = computed(() => dados.value.filter((item) => item !== null).length)
const podeFinalizar = computed(
  () =>
    itens.value.length > 0 &&
    prontas.value === itens.value.length &&
    !carregandoCategorias.value &&
    operacao.value === null,
)

async function carregarCategorias() {
  carregandoCategorias.value = true
  falhaCategorias.value = ''
  try {
    categorias.value = await categoriasApi.listar()
  } catch (falha) {
    falhaCategorias.value = await mensagemErro(falha)
  } finally {
    carregandoCategorias.value = false
  }
}

async function mensagemErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    limparRevisao()
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : t('erros.inesperado')
}

function limparRevisao() {
  itens.value = []
  revisaoOfx.value = null
}

onBeforeRouteLeave((rota) => {
  if (!revisaoOfx.value) return true
  if (rota.name === 'login') {
    limparRevisao()
    return true
  }
  if (!operacao.value) destino.value = rota.fullPath
  return false
})

async function descartar() {
  const para = destino.value
  if (!lote || !para || operacao.value) return
  operacao.value = 'descartar'
  erro.value = ''
  try {
    await importacaoOfxApi.descartar(lote.id)
  } catch (falha) {
    if (!(falha instanceof ErroApi) || falha.status !== 404) {
      erro.value = await mensagemErro(falha)
      return
    }
  } finally {
    operacao.value = null
  }
  limparRevisao()
  destino.value = null
  await router.replace(para)
}

async function finalizar() {
  if (!lote || !podeFinalizar.value) return
  const transacoes = dados.value.filter((item) => item !== null)
  operacao.value = 'finalizar'
  erro.value = ''
  try {
    resultadoImportacaoOfx.value = await importacaoOfxApi.finalizar(
      lote.id,
      transacoes,
      indicesRemovidos,
    )
  } catch (falha) {
    erro.value = await mensagemErro(falha)
    return
  } finally {
    operacao.value = null
  }
  limparRevisao()
  await router.replace({ name: 'transacoes' })
}

async function alternarEdicao(indice: number) {
  if (operacao.value) return
  if (itemAberto.value === indice) {
    itemAberto.value = null
    return
  }
  itemAberto.value = indice
  await nextTick()
  document.getElementById(`ofx-categoria-${indice}`)?.focus()
}

async function removerItem(indice: number) {
  if (operacao.value) return
  const [item] = itens.value.splice(indice, 1)
  if (!item) return
  indicesRemovidos.push(item.indiceOriginal)
  if (itemAberto.value === item.indiceOriginal) itemAberto.value = null

  const proximoItem = itens.value[indice] ?? itens.value[indice - 1]
  await nextTick()
  if (proximoItem) document.getElementById(`ofx-remover-${proximoItem.indiceOriginal}`)?.focus()
  else titulo.value?.focus()
}

onMounted(async () => {
  if (!lote) {
    await router.replace({ name: 'transacoes' })
    return
  }
  titulo.value?.focus()
  await carregarCategorias()
})
</script>

<template>
  <main v-if="lote" class="page" :aria-busy="operacao !== null">
    <RouterLink class="text-button voltar" :to="{ name: 'transacoes' }">
      <span aria-hidden="true">←</span> {{ t('transacoes.importacao.voltar') }}
    </RouterLink>
    <div class="revisao-cabecalho">
      <h1 ref="titulo" tabindex="-1">{{ t('transacoes.importacao.titulo') }}</h1>
      <p class="subtitle">{{ lote.arquivo }}</p>
    </div>

    <p v-if="erro && !destino" class="notice error" role="alert">{{ erro }}</p>
    <p v-if="!itens.length" class="panel empty-state" role="status">
      {{ t('transacoes.importacao.semRestantes') }}
    </p>
    <p v-else-if="carregandoCategorias" class="notice" role="status">
      {{ t('transacoes.importacao.carregandoCategorias') }}
    </p>
    <div v-else-if="falhaCategorias" class="notice error" role="alert">
      {{ falhaCategorias }}
      <button type="button" class="text-button" @click="carregarCategorias">
        {{ t('transacoes.importacao.tentarNovamente') }}
      </button>
    </div>
    <div v-else-if="!categorias.length" class="notice">
      {{ t('transacoes.formulario.semCategorias') }}
      <RouterLink class="text-button" to="/categorias">
        {{ t('transacoes.formulario.abrirCategorias') }}
      </RouterLink>
    </div>

    <form v-if="itens.length" @submit.prevent="finalizar">
      <ul class="revisao-lista" :aria-label="t('transacoes.importacao.titulo')">
        <li
          v-for="(item, indice) in itens"
          :key="item.indiceOriginal"
          class="panel"
          :class="{ aberto: itemAberto === item.indiceOriginal }"
        >
          <div class="lancamento">
            <button
              type="button"
              class="alternar-edicao"
              :aria-controls="`ofx-edicao-${item.indiceOriginal}`"
              :aria-expanded="itemAberto === item.indiceOriginal"
              :disabled="operacao !== null"
              @click="alternarEdicao(item.indiceOriginal)"
            >
              <span class="resumo">
                <strong class="resumo-titulo">
                  {{ item.descricao.trim() || t('transacoes.importacao.semDescricao') }}
                </strong>
                <span class="resumo-detalhes">
                  <time v-if="dataValida(item.data)" :datetime="item.data">
                    {{ formatarData(item.data) }}
                  </time>
                  <span v-if="categoriasPorId.has(item.categoriaId)">{{
                    categoriasPorId.get(item.categoriaId)
                  }}</span>
                </span>
              </span>
              <strong
                v-if="valorNormalizado(item)"
                class="valor"
                :class="{ negativo: !item.receita }"
              >
                {{ formatarReais(valorNormalizado(item)!, formatoValor) }}
              </strong>
              <span class="estado" :class="{ pendente: !dados[indice] }">
                {{
                  t(
                    dados[indice]
                      ? 'transacoes.importacao.pronta'
                      : 'transacoes.importacao.pendente',
                  )
                }}
              </span>
              <span class="indicador-edicao" aria-hidden="true"></span>
            </button>
            <button
              :id="`ofx-remover-${item.indiceOriginal}`"
              type="button"
              class="text-button danger-text remover"
              :aria-label="
                t('transacoes.importacao.removerLancamento', {
                  descricao: item.descricao.trim() || t('transacoes.importacao.semDescricao'),
                })
              "
              :disabled="operacao !== null"
              @click="removerItem(indice)"
            >
              {{ t('transacoes.importacao.remover') }}
            </button>
          </div>

          <fieldset
            v-if="itemAberto === item.indiceOriginal"
            :id="`ofx-edicao-${item.indiceOriginal}`"
            :aria-label="t('transacoes.editar')"
            class="edicao"
            :disabled="operacao !== null"
          >
            <div class="field">
              <label :for="`ofx-data-${item.indiceOriginal}`">{{ t('transacoes.data') }}</label>
              <div class="campo-data" :class="{ 'com-calendario': podeAbrirCalendario }">
                <input
                  :id="`ofx-data-${item.indiceOriginal}`"
                  :value="item.dataDigitada"
                  type="text"
                  inputmode="numeric"
                  autocomplete="off"
                  :placeholder="t('transacoes.importacao.formatoData')"
                  :aria-invalid="item.dataInvalida || undefined"
                  :aria-describedby="
                    item.dataInvalida ? `ofx-data-erro-${item.indiceOriginal}` : undefined
                  "
                  required
                  @input="digitarData(item, $event)"
                  @blur="normalizarData(item)"
                />
                <template v-if="podeAbrirCalendario">
                  <input
                    :id="`ofx-calendario-${item.indiceOriginal}`"
                    :value="item.data"
                    class="seletor-data"
                    type="date"
                    min="0001-01-01"
                    max="9999-12-31"
                    tabindex="-1"
                    aria-hidden="true"
                    @change="escolherData(item, $event)"
                  />
                  <button
                    type="button"
                    class="botao-calendario"
                    :aria-label="t('transacoes.importacao.abrirCalendario')"
                    @click="abrirCalendario(item.indiceOriginal)"
                  >
                    <svg
                      width="16"
                      height="16"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="2"
                      aria-hidden="true"
                    >
                      <rect x="3" y="5" width="18" height="16" rx="2" />
                      <path d="M16 3v4M8 3v4M3 10h18" />
                    </svg>
                  </button>
                </template>
              </div>
              <p
                v-if="item.dataInvalida"
                :id="`ofx-data-erro-${item.indiceOriginal}`"
                class="erro-data"
              >
                {{
                  t('transacoes.importacao.dataInvalida', {
                    formato: t('transacoes.importacao.formatoData'),
                  })
                }}
              </p>
            </div>
            <div class="field">
              <label :for="`ofx-valor-${item.indiceOriginal}`">{{ t('transacoes.valor') }}</label>
              <div class="valor-editavel">
                <button
                  type="button"
                  class="button sinal"
                  :class="{ negativo: !item.receita }"
                  :aria-label="t('transacoes.formulario.sinalRotulo')"
                  :aria-pressed="item.receita"
                  @click="item.receita = !item.receita"
                >
                  {{
                    t(
                      item.receita
                        ? 'transacoes.formulario.sinalReceita'
                        : 'transacoes.formulario.sinalDespesa',
                    )
                  }}
                </button>
                <input
                  :id="`ofx-valor-${item.indiceOriginal}`"
                  v-model="item.valor"
                  inputmode="decimal"
                  autocomplete="off"
                  :placeholder="t('transacoes.formulario.valorExemplo')"
                  required
                />
              </div>
            </div>
            <label class="field categoria">
              <span>{{ t('transacoes.categoria') }}</span>
              <select
                :id="`ofx-categoria-${item.indiceOriginal}`"
                v-model="item.categoriaId"
                :disabled="carregandoCategorias"
                required
              >
                <option :value="0" disabled>
                  {{ t('transacoes.formulario.selecionarCategoria') }}
                </option>
                <option
                  v-for="categoria in categoriasOrdenadas"
                  :key="categoria.id"
                  :value="categoria.id"
                >
                  {{
                    categoria.ativa
                      ? categoria.nome
                      : t('transacoes.formulario.categoriaInativa', { nome: categoria.nome })
                  }}
                </option>
              </select>
            </label>
            <label class="field descricao">
              <span>{{ t('transacoes.descricao') }}</span>
              <textarea v-model="item.descricao" rows="2" maxlength="500" required />
            </label>
          </fieldset>
        </li>
      </ul>

      <div class="panel revisao-rodape">
        <span role="status">{{
          t('transacoes.importacao.progresso', { prontas, total: itens.length })
        }}</span>
        <button type="submit" class="button primary" :disabled="!podeFinalizar">
          {{
            t(
              operacao === 'finalizar'
                ? 'transacoes.importacao.finalizando'
                : 'transacoes.importacao.finalizar',
            )
          }}
        </button>
      </div>
    </form>

    <AppModal
      v-if="destino"
      :titulo="t('transacoes.importacao.descartar.titulo')"
      :ocupado="operacao !== null"
      @fechar="destino = null"
    >
      <div class="confirmacao">
        <p>{{ t('transacoes.importacao.descartar.aviso') }}</p>
        <p v-if="erro" class="notice error" role="alert">{{ erro }}</p>
        <div class="form-actions">
          <button
            type="button"
            class="button danger"
            :disabled="operacao !== null"
            @click="descartar"
          >
            {{
              t(
                operacao === 'descartar'
                  ? 'transacoes.importacao.descartar.descartando'
                  : 'transacoes.importacao.descartar.confirmar',
              )
            }}
          </button>
          <button
            type="button"
            class="button secondary"
            :disabled="operacao !== null"
            @click="destino = null"
          >
            {{ t('comum.cancelar') }}
          </button>
        </div>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.voltar {
  display: inline-block;
  margin-bottom: 16px;
  text-decoration: none;
}
.revisao-cabecalho {
  margin-bottom: 24px;
  overflow-wrap: anywhere;
}
.revisao-lista {
  display: grid;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.aberto {
  border-color: var(--cor-borda-campo);
}
.lancamento {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  padding-inline-end: 24px;
}
.alternar-edicao {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto auto auto;
  grid-template-areas: 'resumo valor estado indicador';
  align-items: center;
  column-gap: 16px;
  min-height: 68px;
  min-width: 0;
  padding: 12px 12px 12px 24px;
  border: 0;
  background: transparent;
  color: inherit;
  text-align: start;
}
@media (hover: hover) {
  .page[aria-busy='false'] .lancamento:hover {
    background: var(--cor-superficie-hover);
  }
}
.alternar-edicao:focus-visible {
  outline-offset: -3px;
}
.resumo {
  grid-area: resumo;
  overflow-wrap: anywhere;
}
.resumo-titulo {
  display: block;
  font-size: 17px;
  letter-spacing: -0.3px;
}
.resumo-detalhes {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  margin: 4px 0 0;
  color: var(--cor-texto-secundario);
  font-size: 13px;
}
.valor {
  grid-area: valor;
  color: var(--cor-valor-positivo);
  font-variant-numeric: tabular-nums;
}
.valor.negativo {
  color: var(--cor-valor-negativo);
}
.estado {
  grid-area: estado;
  justify-self: start;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--cor-fundo-sucesso);
  color: var(--cor-texto-sucesso);
  font-size: 12px;
  font-weight: 650;
}
.estado.pendente {
  color: var(--cor-texto-erro);
  background: var(--cor-fundo-erro);
}
.indicador-edicao {
  grid-area: indicador;
  justify-self: end;
  width: 9px;
  height: 9px;
  margin-inline: 3px;
  border: solid currentColor;
  border-width: 0 2px 2px 0;
  color: var(--cor-link);
  transform: translateY(-2px) rotate(45deg);
}
.alternar-edicao[aria-expanded='true'] .indicador-edicao {
  transform: translateY(2px) rotate(225deg);
}
.remover {
  min-height: 44px;
}
.edicao {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 2fr);
  gap: 12px 16px;
  min-width: 0;
  margin: 0;
  padding: 16px 24px;
  border: 0;
  border-top: 1px solid var(--cor-divisor);
}
.edicao .field {
  min-width: 0;
  margin: 0;
}
.campo-data {
  position: relative;
}
.campo-data.com-calendario input[type='text'] {
  padding-inline-end: 46px;
}
.campo-data .seletor-data {
  position: absolute;
  inset-inline-end: 0;
  bottom: 0;
  width: 1px;
  height: 1px;
  padding: 0;
  border: 0;
  opacity: 0;
  pointer-events: none;
}
.botao-calendario {
  position: absolute;
  inset-block: 0;
  inset-inline-end: 0;
  display: grid;
  place-items: center;
  width: 44px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--cor-texto);
}
.campo-data input::placeholder {
  font-size: 12px;
}
.erro-data {
  margin: 0;
  color: var(--cor-texto-erro);
  font-size: 13px;
}
.descricao {
  grid-column: 1 / -1;
}
.valor-editavel {
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr);
  gap: 4px;
}
.sinal {
  background: var(--cor-valor-positivo);
  color: var(--cor-superficie);
  font-size: 18px;
}
.sinal.negativo {
  background: var(--cor-valor-negativo);
}
.revisao-rodape {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 20px;
  padding: 12px 24px;
  color: var(--cor-texto-secundario);
  font-weight: 650;
}
.revisao-rodape button:disabled {
  cursor: default;
}
.confirmacao {
  padding: 20px 24px;
}
.confirmacao > p:first-child {
  margin-top: 0;
}

@media (max-width: 760px) {
  .lancamento {
    padding-inline-end: 16px;
  }
  .alternar-edicao {
    grid-template-columns: minmax(0, 1fr) auto;
    grid-template-areas: 'resumo valor' 'estado indicador';
    gap: 6px 10px;
    padding-inline: 16px 8px;
  }
  .remover {
    align-self: end;
    margin-bottom: 4px;
  }
  .valor {
    text-align: right;
    overflow-wrap: anywhere;
  }
  .edicao {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .categoria {
    grid-column: 1 / -1;
  }
  .edicao,
  .revisao-rodape,
  .confirmacao {
    padding-inline: 16px;
  }
}
@media (max-width: 380px) {
  .edicao {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
