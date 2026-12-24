<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import EditarSaldo from '../components/EditarSaldo.vue'
import FiltrosTransacoes from '../components/FiltrosTransacoes.vue'
import ImportarOfx from '../components/ImportarOfx.vue'
import { resultadoImportacaoOfx } from '../importacaoOfx'
import { categoriasApi, type Categoria } from '../services/categorias'
import { ErroApi } from '../services/http'
import {
  transacoesApi,
  type FiltroTransacao,
  type PaginaTransacoes,
  type Transacao,
} from '../services/transacoes'
import { formatarReais } from '../valores'

type ModoModal = 'criar' | 'editar' | 'visualizar'
const sinaisDoValor = /[+＋−－-]/gu

const { t, locale } = useI18n()
const rota = useRoute()
const router = useRouter()
const extrato = ref<PaginaTransacoes | null>(null)
const filtrosAplicados = ref<FiltroTransacao[]>([])
const categorias = ref<Categoria[]>([])
const carregando = ref(true)
const carregandoDetalhe = ref(false)
const falhaCarregamento = ref(false)
const salvando = ref(false)
const excluindo = ref(false)
const importando = ref(false)
const erro = ref('')
const sucesso = ref('')
const erroModal = ref('')
const modoModal = ref<ModoModal | null>(null)
const editandoSaldo = ref(false)
const transacaoSelecionada = ref<Transacao | null>(null)
const confirmarExclusaoId = ref<number | null>(null)
const tituloExtrato = ref<HTMLHeadingElement | null>(null)
const tituloSaldo = ref<HTMLHeadingElement | null>(null)
const formularioElemento = ref<HTMLFormElement | null>(null)
const formulario = reactive({ data: '', categoriaId: 0, descricao: '', valor: '', receita: false })

const ocupado = computed(
  () =>
    carregando.value ||
    carregandoDetalhe.value ||
    salvando.value ||
    excluindo.value ||
    importando.value,
)
const categoriasPorId = computed(
  () => new Map(categorias.value.map((categoria) => [categoria.id, categoria.nome])),
)
const paginaAtual = computed(() => extrato.value?.pagina ?? 0)
const transacoesPorDia = computed(() => {
  const dias = new Map<string, Transacao[]>()
  for (const transacao of extrato.value?.itens ?? []) {
    const transacoes = dias.get(transacao.data)
    if (transacoes) transacoes.push(transacao)
    else dias.set(transacao.data, [transacao])
  }
  return [...dias]
})
const tituloModal = computed(() => {
  if (modoModal.value === 'visualizar') return t('transacoes.detalhes')
  return modoModal.value === 'editar' ? t('transacoes.editar') : t('transacoes.nova')
})
const formatoData = computed(() => new Intl.DateTimeFormat(locale.value, { timeZone: 'UTC' }))
const formatoValor = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'currency',
      currency: 'BRL',
      signDisplay: 'always',
    }),
)
const formatoSaldo = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const saldo = computed(() => {
  const dados = extrato.value?.saldo
  if (!dados) return null

  return {
    ...dados,
    formatado: formatarReais(dados.valor, formatoSaldo.value),
    negativo: dados.valor.startsWith('-'),
    zero: dados.valor === '0.00',
  }
})
const variacaoSaldo = computed(() => {
  const dados = extrato.value?.variacaoSaldo
  if (!dados) return null

  const zero = dados.valor === '0.00'
  const negativo = dados.valor.startsWith('-')
  const inicio = formatarData(dados.inicio)
  const fim = formatarData(dados.fim)
  return {
    negativo,
    zero,
    formatado: formatarReais(dados.valor, zero ? formatoSaldo.value : formatoValor.value),
    periodo:
      dados.inicio === dados.fim
        ? t('transacoes.variacaoSaldo.dia', { data: inicio })
        : t('transacoes.variacaoSaldo.periodo', { inicio, fim }),
  }
})
const podeEditarSaldo = computed(() => !ocupado.value && saldo.value?.atual === true)

function nomeCategoria(id: number) {
  return categoriasPorId.value.get(id) ?? t('transacoes.categoriaIndisponivel')
}

function formatarData(data: string) {
  return formatoData.value.format(new Date(`${data}T00:00:00Z`))
}

async function mensagemErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : t('erros.inesperado')
}

function limparAvisos() {
  sucesso.value = ''
  erro.value = ''
}

async function carregar(pagina = paginaAtual.value, atualizarCategorias = false) {
  carregando.value = true
  erro.value = ''
  falhaCarregamento.value = false
  confirmarExclusaoId.value = null
  const filtros = filtrosAplicados.value
  try {
    const [resultado, categoriasAtuais] = await Promise.all([
      transacoesApi.listar(pagina, filtros),
      atualizarCategorias ? categoriasApi.listar() : categorias.value,
    ])
    categorias.value = categoriasAtuais
    const ultimaPagina = Math.max(0, resultado.totalPaginas - 1)
    extrato.value =
      pagina > ultimaPagina ? await transacoesApi.listar(ultimaPagina, filtros) : resultado
  } catch (falha) {
    erro.value = await mensagemErro(falha)
    falhaCarregamento.value = true
  } finally {
    carregando.value = false
  }
}

function aplicarFiltros(filtros: FiltroTransacao[]) {
  if (ocupado.value) return
  filtrosAplicados.value = filtros
  return carregar(0)
}

function abrirEditorSaldo() {
  if (!podeEditarSaldo.value) return
  erro.value = ''
  sucesso.value = ''
  editandoSaldo.value = true
}

async function atualizarDepoisDeSalvarSaldo() {
  editandoSaldo.value = false
  sucesso.value = t('transacoes.saldo.sucesso')
  await carregar()
  tituloSaldo.value?.focus()
}

async function abrirModal(modo: ModoModal, id?: number) {
  if (ocupado.value) return
  confirmarExclusaoId.value = null
  erro.value = ''
  erroModal.value = ''
  sucesso.value = ''
  modoModal.value = modo
  if (id === undefined) {
    const agora = new Date()
    const hoje = new Date(agora.getTime() - agora.getTimezoneOffset() * 60_000)
      .toISOString()
      .slice(0, 10)
    Object.assign(formulario, {
      data: hoje,
      categoriaId: 0,
      descricao: '',
      valor: '',
      receita: false,
    })
  } else {
    carregandoDetalhe.value = true
    try {
      const transacao = await transacoesApi.buscar(id)
      if (!categoriasPorId.value.has(transacao.categoriaId))
        categorias.value = await categoriasApi.listar()
      transacaoSelecionada.value = transacao
      Object.assign(formulario, {
        data: transacao.data,
        categoriaId: transacao.categoriaId,
        descricao: transacao.descricao,
        valor: Math.abs(transacao.valor).toFixed(2).replace('.', ','),
        receita: transacao.valor > 0,
      })
    } catch (falha) {
      erroModal.value = await mensagemErro(falha)
    } finally {
      carregandoDetalhe.value = false
    }
  }
  if (modo !== 'visualizar') {
    await nextTick()
    focarCampo('data')
  }
}

function fecharModal() {
  modoModal.value = null
  transacaoSelecionada.value = null
  erroModal.value = ''
}

function focarCampo(campo: string) {
  const elemento = formularioElemento.value?.elements.namedItem(campo)
  if (elemento instanceof HTMLElement) elemento.focus()
}

function informarCampo(campo: string, chave: string) {
  erroModal.value = t(chave)
  focarCampo(campo)
}

function atualizarValor(evento: Event) {
  const campo = evento.currentTarget as HTMLInputElement
  const entrada = campo.value
  const valor = entrada.replace(sinaisDoValor, '')
  if (valor !== entrada) {
    const cursor = entrada
      .slice(0, campo.selectionStart ?? entrada.length)
      .replace(sinaisDoValor, '').length
    campo.value = valor
    campo.setSelectionRange(cursor, cursor)
  }
  formulario.valor = valor
}

async function salvar() {
  if (ocupado.value || modoModal.value === 'visualizar' || modoModal.value === null) return
  if (modoModal.value === 'editar' && !transacaoSelecionada.value) return
  erroModal.value = ''
  const { data, categoriaId } = formulario
  const descricao = formulario.descricao.trim()
  const entradaValor = formulario.valor.trim().replace(',', '.')
  const magnitude = Number(entradaValor)
  if (!data) return informarCampo('data', 'transacoes.formulario.dataObrigatoria')
  if (!categoriaId) return informarCampo('categoria', 'transacoes.formulario.categoriaObrigatoria')
  if (!descricao) return informarCampo('descricao', 'transacoes.formulario.descricaoObrigatoria')
  if (!/^\d+(?:\.\d{1,2})?$/.test(entradaValor) || magnitude === 0) {
    return informarCampo('valor', 'transacoes.formulario.valorInvalido')
  }
  // A partir de 2^46, números consecutivos podem ficar separados por mais de um centavo.
  if (magnitude >= 2 ** 46) return informarCampo('valor', 'transacoes.formulario.valorMuitoAlto')

  salvando.value = true
  const id = transacaoSelecionada.value?.id ?? null
  const dados = { data, categoriaId, descricao, valor: formulario.receita ? magnitude : -magnitude }
  try {
    if (id === null) await transacoesApi.criar(dados)
    else await transacoesApi.atualizar(id, dados)
  } catch (falha) {
    erroModal.value = await mensagemErro(falha)
    return
  } finally {
    salvando.value = false
  }
  fecharModal()
  sucesso.value = id === null ? t('transacoes.sucesso.criada') : t('transacoes.sucesso.atualizada')
  await carregar(id === null ? 0 : paginaAtual.value)
  tituloExtrato.value?.focus()
}

function solicitarExclusao(id: number) {
  confirmarExclusaoId.value = id
  erro.value = ''
  sucesso.value = ''
}

async function excluir(id: number) {
  if (ocupado.value) return
  excluindo.value = true
  erro.value = ''
  try {
    await transacoesApi.excluir(id)
  } catch (falha) {
    erro.value = await mensagemErro(falha)
    return
  } finally {
    excluindo.value = false
  }
  sucesso.value = t('transacoes.sucesso.excluida')
  await carregar()
  tituloExtrato.value?.focus()
}

onMounted(async () => {
  const resultado = resultadoImportacaoOfx.value
  resultadoImportacaoOfx.value = null
  if (resultado) {
    sucesso.value = resultado.inseridas
      ? t('transacoes.importacao.inseridas', resultado.inseridas)
      : t('transacoes.importacao.semNovas')
    if (resultado.inseridas && resultado.ignoradas) {
      sucesso.value = t('transacoes.importacao.parcial', {
        inseridas: resultado.inseridas,
        ignoradas: resultado.ignoradas,
      })
    }
  }
  await carregar(0, true)
  if (!falhaCarregamento.value && rota.query.acao === 'nova') {
    await router.replace({ query: { ...rota.query, acao: undefined } })
    await abrirModal('criar')
  }
})
</script>

<template>
  <main class="page">
    <div class="page-heading">
      <h1>{{ t('transacoes.titulo') }}</h1>
      <div class="page-actions">
        <ImportarOfx
          v-model:importando="importando"
          :desabilitado="ocupado"
          @iniciar="limparAvisos"
          @erro="erro = $event"
          @sucesso="sucesso = $event"
        />
        <button
          class="button primary"
          type="button"
          :disabled="ocupado || falhaCarregamento"
          @click="abrirModal('criar')"
        >
          <span aria-hidden="true">＋</span> {{ t('transacoes.nova') }}
        </button>
      </div>
    </div>

    <div v-if="erro" class="notice error" role="alert">{{ erro }}</div>
    <div v-if="sucesso" class="notice success" role="status">{{ sucesso }}</div>

    <div v-if="extrato?.saldo !== undefined && !falhaCarregamento" class="balance-panels">
      <section class="panel balance-panel" aria-labelledby="titulo-saldo" :aria-busy="carregando">
        <div class="balance-summary" aria-live="polite">
          <h2 id="titulo-saldo" ref="tituloSaldo" tabindex="-1">
            {{
              !saldo
                ? t('transacoes.saldo.titulo')
                : saldo.atual
                  ? t('transacoes.saldo.atual')
                  : t('transacoes.saldo.emData', { data: formatarData(saldo.data) })
            }}
          </h2>
          <strong
            v-if="saldo"
            class="balance-value"
            :class="{ negative: saldo.negativo, positive: !saldo.negativo && !saldo.zero }"
          >
            {{ saldo.formatado }}
          </strong>
          <p v-else class="balance-note">{{ t('transacoes.saldo.semData') }}</p>
        </div>
        <button
          class="button secondary"
          :class="{ 'balance-edit-unavailable': !saldo?.atual }"
          type="button"
          :disabled="!podeEditarSaldo"
          :title="saldo?.atual ? undefined : t('transacoes.saldo.edicaoSomenteAtual')"
          @click="abrirEditorSaldo"
        >
          {{ t('transacoes.saldo.editar') }}
        </button>
      </section>
      <section
        v-if="variacaoSaldo"
        class="panel balance-panel"
        aria-labelledby="titulo-variacao-saldo"
        :aria-busy="carregando"
      >
        <div class="balance-summary" aria-live="polite">
          <h2 id="titulo-variacao-saldo">{{ t('transacoes.variacaoSaldo.titulo') }}</h2>
          <strong
            class="balance-value"
            :class="{
              negative: variacaoSaldo.negativo,
              positive: !variacaoSaldo.negativo && !variacaoSaldo.zero,
            }"
          >
            {{ variacaoSaldo.formatado }}
          </strong>
          <p class="balance-note">{{ variacaoSaldo.periodo }}</p>
        </div>
      </section>
    </div>

    <EditarSaldo
      v-if="editandoSaldo"
      @fechar="editandoSaldo = false"
      @salvo="atualizarDepoisDeSalvarSaldo"
    />

    <section class="panel painel-extrato" aria-labelledby="titulo-extrato" :aria-busy="carregando">
      <div class="panel-heading">
        <div class="section-title">
          <h2 id="titulo-extrato" ref="tituloExtrato" tabindex="-1">
            {{ t('transacoes.extrato') }}
          </h2>
          <span v-if="extrato && !falhaCarregamento" class="count">{{
            extrato.totalElementos
          }}</span>
        </div>
        <button
          type="button"
          class="text-button"
          :disabled="ocupado"
          @click="carregar(paginaAtual, true)"
        >
          {{ t('transacoes.atualizarExtrato') }}
        </button>
      </div>

      <FiltrosTransacoes
        :ocupado="ocupado"
        :tem-filtros-aplicados="filtrosAplicados.length > 0"
        :categorias="categorias"
        @aplicar="aplicarFiltros"
      />

      <div v-if="carregando" class="empty-state" role="status">
        {{ t('transacoes.carregando') }}
      </div>
      <div v-else-if="falhaCarregamento" class="empty-state">
        <h3>{{ t('transacoes.falhaCarregamento') }}</h3>
      </div>
      <div v-else-if="!extrato?.itens.length" class="empty-state">
        <h3>
          {{
            t(
              filtrosAplicados.length
                ? 'transacoes.filtros.semResultados'
                : 'transacoes.listaVazia',
            )
          }}
        </h3>
      </div>
      <ul v-else class="transaction-days">
        <li v-for="[data, transacoes] in transacoesPorDia" :key="data" class="transaction-day">
          <h3 :id="`extrato-dia-${data}`" class="transaction-day-heading">
            <time :datetime="data">{{ formatarData(data) }}</time>
          </h3>
          <ul class="transaction-list" :aria-labelledby="`extrato-dia-${data}`">
            <li v-for="transacao in transacoes" :key="transacao.id" class="transaction-item">
              <div class="transaction-row">
                <div class="transaction-summary">
                  <h4>{{ transacao.descricao }}</h4>
                  <p>{{ nomeCategoria(transacao.categoriaId) }}</p>
                </div>
                <span class="transaction-amount" :class="{ negative: transacao.valor < 0 }">
                  {{ formatoValor.format(transacao.valor) }}
                </span>
                <div class="row-actions">
                  <button
                    type="button"
                    class="text-button"
                    :disabled="ocupado"
                    :aria-label="
                      t('transacoes.visualizarDescricao', { descricao: transacao.descricao })
                    "
                    @click="abrirModal('visualizar', transacao.id)"
                  >
                    {{ t('comum.visualizar') }}
                  </button>
                  <button
                    type="button"
                    class="text-button"
                    :disabled="ocupado"
                    :aria-label="
                      t('transacoes.editarDescricao', { descricao: transacao.descricao })
                    "
                    @click="abrirModal('editar', transacao.id)"
                  >
                    {{ t('comum.editar') }}
                  </button>
                  <button
                    type="button"
                    class="text-button danger-text"
                    :disabled="ocupado"
                    :aria-label="
                      t('transacoes.excluirDescricao', { descricao: transacao.descricao })
                    "
                    @click="solicitarExclusao(transacao.id)"
                  >
                    {{ t('comum.excluir') }}
                  </button>
                </div>
              </div>
              <div
                v-if="confirmarExclusaoId === transacao.id"
                class="delete-confirmation"
                role="group"
                :aria-label="
                  t('transacoes.confirmarExclusaoDescricao', { descricao: transacao.descricao })
                "
              >
                <p>{{ t('transacoes.avisoExclusao', { descricao: transacao.descricao }) }}</p>
                <div class="form-actions">
                  <button
                    type="button"
                    class="button danger"
                    :disabled="ocupado"
                    @click="excluir(transacao.id)"
                  >
                    {{ excluindo ? t('transacoes.excluindo') : t('transacoes.confirmarExclusao') }}
                  </button>
                  <button
                    type="button"
                    class="button secondary"
                    :disabled="ocupado"
                    @click="confirmarExclusaoId = null"
                  >
                    {{ t('comum.cancelar') }}
                  </button>
                </div>
              </div>
            </li>
          </ul>
        </li>
      </ul>

      <nav
        v-if="extrato && extrato.totalPaginas > 1 && !falhaCarregamento"
        class="pagination"
        :aria-label="t('transacoes.paginacao.rotulo')"
      >
        <button
          type="button"
          class="button secondary"
          :disabled="ocupado || paginaAtual === 0"
          @click="carregar(paginaAtual - 1)"
        >
          {{ t('transacoes.paginacao.anterior') }}
        </button>
        <span aria-live="polite">{{
          t('transacoes.paginacao.pagina', { atual: paginaAtual + 1, total: extrato.totalPaginas })
        }}</span>
        <button
          type="button"
          class="button secondary"
          :disabled="ocupado || paginaAtual + 1 >= extrato.totalPaginas"
          @click="carregar(paginaAtual + 1)"
        >
          {{ t('transacoes.paginacao.proxima') }}
        </button>
      </nav>
    </section>

    <AppModal
      v-if="modoModal !== null"
      :titulo="tituloModal"
      :ocupado="carregandoDetalhe || salvando"
      @fechar="fecharModal"
    >
      <div v-if="carregandoDetalhe" class="empty-state" role="status">
        {{ t('transacoes.carregandoDetalhes') }}
      </div>
      <div v-else class="transaction-modal-body">
        <div v-if="erroModal" class="notice error" role="alert">{{ erroModal }}</div>
        <div v-if="modoModal === 'visualizar' && transacaoSelecionada" class="transaction-details">
          <dl>
            <div>
              <dt>{{ t('transacoes.data') }}</dt>
              <dd>
                <time :datetime="transacaoSelecionada.data">{{
                  formatarData(transacaoSelecionada.data)
                }}</time>
              </dd>
            </div>
            <div>
              <dt>{{ t('transacoes.valor') }}</dt>
              <dd class="transaction-amount" :class="{ negative: transacaoSelecionada.valor < 0 }">
                {{ formatoValor.format(transacaoSelecionada.valor) }}
              </dd>
            </div>
            <div class="detail-wide">
              <dt>{{ t('transacoes.categoria') }}</dt>
              <dd>{{ nomeCategoria(transacaoSelecionada.categoriaId) }}</dd>
            </div>
            <div class="detail-wide">
              <dt>{{ t('transacoes.descricao') }}</dt>
              <dd class="detail-description">{{ transacaoSelecionada.descricao }}</dd>
            </div>
          </dl>
          <div class="form-actions">
            <button type="button" class="button primary" @click="fecharModal">
              {{ t('comum.fechar') }}
            </button>
          </div>
        </div>
        <template
          v-else-if="modoModal === 'criar' || (modoModal === 'editar' && transacaoSelecionada)"
        >
          <div v-if="!categorias.length">
            <p class="form-hint">{{ t('transacoes.formulario.semCategorias') }}</p>
            <div class="form-actions">
              <RouterLink class="button primary" to="/categorias">{{
                t('transacoes.formulario.abrirCategorias')
              }}</RouterLink>
            </div>
          </div>
          <form
            v-else
            ref="formularioElemento"
            novalidate
            :aria-busy="salvando"
            @submit.prevent="salvar"
          >
            <div class="form-grid">
              <div class="field">
                <label for="transacao-data">{{ t('transacoes.data') }}</label>
                <input
                  id="transacao-data"
                  v-model="formulario.data"
                  name="data"
                  type="date"
                  required
                  :disabled="salvando"
                />
              </div>
              <div class="field">
                <label for="transacao-valor">{{ t('transacoes.valor') }}</label>
                <div class="signed-value" :class="{ negative: !formulario.receita }">
                  <button
                    type="button"
                    class="button value-sign"
                    :aria-label="t('transacoes.formulario.sinalRotulo')"
                    :aria-pressed="formulario.receita"
                    :disabled="salvando"
                    @click="formulario.receita = !formulario.receita"
                  >
                    {{
                      t(
                        formulario.receita
                          ? 'transacoes.formulario.sinalReceita'
                          : 'transacoes.formulario.sinalDespesa',
                      )
                    }}
                  </button>
                  <input
                    id="transacao-valor"
                    :value="formulario.valor"
                    name="valor"
                    type="text"
                    inputmode="decimal"
                    autocomplete="off"
                    :placeholder="t('transacoes.formulario.valorExemplo')"
                    aria-describedby="transacao-valor-ajuda"
                    required
                    :disabled="salvando"
                    @input="atualizarValor"
                  />
                </div>
                <small id="transacao-valor-ajuda" class="field-hint">{{
                  t('transacoes.formulario.orientacaoValor')
                }}</small>
              </div>
            </div>
            <div class="field">
              <label for="transacao-categoria">{{ t('transacoes.categoria') }}</label>
              <select
                id="transacao-categoria"
                v-model="formulario.categoriaId"
                name="categoria"
                required
                :disabled="salvando"
              >
                <option :value="0" disabled>
                  {{ t('transacoes.formulario.selecionarCategoria') }}
                </option>
                <option v-for="categoria in categorias" :key="categoria.id" :value="categoria.id">
                  {{
                    categoria.ativa
                      ? categoria.nome
                      : t('transacoes.formulario.categoriaInativa', { nome: categoria.nome })
                  }}
                </option>
              </select>
            </div>
            <div class="field">
              <label for="transacao-descricao">{{ t('transacoes.descricao') }}</label>
              <textarea
                id="transacao-descricao"
                v-model="formulario.descricao"
                name="descricao"
                rows="3"
                maxlength="500"
                required
                :disabled="salvando"
              />
            </div>
            <div class="form-actions">
              <button type="submit" class="button primary" :disabled="salvando">
                {{
                  salvando
                    ? t('comum.salvando')
                    : modoModal === 'criar'
                      ? t('transacoes.formulario.cadastrar')
                      : t('comum.salvarAlteracoes')
                }}
              </button>
              <button
                type="button"
                class="button secondary"
                :disabled="salvando"
                @click="fecharModal"
              >
                {{ t('comum.cancelar') }}
              </button>
            </div>
          </form>
        </template>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.painel-extrato {
  overflow: visible;
}
.page-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.balance-panels {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 400px), 1fr));
  gap: 16px;
  margin-bottom: 16px;
}
.balance-panel {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 20px;
  min-width: 0;
  padding: 16px 24px;
}
.balance-summary {
  display: grid;
  gap: 4px;
  min-width: 0;
}
.balance-value {
  font-size: clamp(22px, 3vw, 28px);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}
.balance-value.negative {
  color: var(--cor-valor-negativo);
}
.balance-value.positive {
  color: var(--cor-valor-positivo);
}
.balance-note {
  margin: 0;
  color: var(--cor-texto-secundario);
  font-size: 13px;
}
.balance-edit-unavailable:disabled {
  cursor: not-allowed;
}
.transaction-days,
.transaction-list {
  list-style: none;
  margin: 0;
  padding: 0;
}
.transaction-day + .transaction-day,
.transaction-item + .transaction-item,
.pagination {
  border-top: 1px solid var(--cor-divisor);
}
.transaction-day-heading {
  padding: 9px 24px;
  border-bottom: 1px solid var(--cor-divisor);
  background: var(--cor-superficie-hover);
  color: var(--cor-texto-secundario);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}
.transaction-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(7rem, auto) auto;
  grid-template-areas: 'resumo valor acoes';
  gap: 12px 24px;
  align-items: center;
  padding: 20px 24px;
}
.transaction-summary {
  grid-area: resumo;
  overflow-wrap: anywhere;
}
.transaction-summary h4 {
  margin: 0;
  font-size: 15px;
  font-weight: 650;
}
.transaction-summary p {
  margin: 6px 0 0;
  color: var(--cor-texto-secundario);
  font-size: 13px;
}
.transaction-amount {
  color: var(--cor-valor-positivo);
  font-variant-numeric: tabular-nums;
  font-weight: 650;
  overflow-wrap: anywhere;
}
.transaction-amount.negative {
  color: var(--cor-valor-negativo);
}
.transaction-row > .transaction-amount {
  grid-area: valor;
  justify-self: end;
  text-align: right;
}
.transaction-row .row-actions {
  grid-area: acoes;
}
.pagination {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 16px 24px;
  color: var(--cor-texto-secundario);
  font-size: 13px;
}
.pagination .button:disabled {
  cursor: default;
}
.transaction-modal-body {
  padding: 24px;
}
.form-grid,
.transaction-details dl {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 16px;
}
.transaction-details dl {
  gap: 20px 16px;
  margin: 0 0 24px;
  overflow-wrap: anywhere;
}
.transaction-details dt,
.field-hint {
  color: var(--cor-texto-secundario);
  font-size: 13px;
}
.signed-value {
  --cor-sinal-valor: var(--cor-valor-positivo);
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr);
}
.signed-value.negative {
  --cor-sinal-valor: var(--cor-valor-negativo);
}
.value-sign {
  min-height: 44px;
  padding: 0;
  border-radius: 7px 0 0 7px;
  background: var(--cor-sinal-valor);
  color: var(--cor-superficie);
  font-size: 19px;
}
.signed-value input {
  min-width: 0;
  border-left: 0;
  border-radius: 0 7px 7px 0;
  color: var(--cor-sinal-valor);
  font-weight: 650;
}
.signed-value :focus-visible {
  z-index: 1;
}
.transaction-details dd {
  margin: 6px 0 0;
  line-height: 1.5;
}
.detail-wide {
  grid-column: 1 / -1;
}
.detail-description {
  white-space: pre-wrap;
}
.transaction-modal-body a.button {
  text-decoration: none;
}

@media (max-width: 760px) {
  .balance-panel,
  .transaction-day-heading {
    padding-inline: 18px;
  }
  .transaction-row {
    grid-template-columns: minmax(0, 1fr) minmax(0, auto);
    grid-template-areas: 'resumo valor' 'acoes acoes';
    gap: 8px 12px;
    padding: 20px 18px 12px;
  }
  .transaction-row > .transaction-amount {
    max-width: 9rem;
    align-self: start;
  }
  .transaction-modal-body {
    padding: 20px 18px;
  }
}
@media (max-width: 400px) {
  .form-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
