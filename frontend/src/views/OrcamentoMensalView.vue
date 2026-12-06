<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { nomeClassificacao } from '../classificacaoOrcamentaria'
import AppModal from '../components/AppModal.vue'
import FormularioLancamentoOrcamento from '../components/FormularioLancamentoOrcamento.vue'
import ListaLancamentosOrcamento from '../components/ListaLancamentosOrcamento.vue'
import {
  competenciaAtual,
  erroOrcamento,
  formatarCompetencia,
  formatarReais,
  type EdicaoLancamentoOrcamento,
} from '../orcamento'
import {
  orcamentosApi,
  type OrcamentoDespesa,
  type OrcamentoEntrada,
  type OrcamentoMensal,
} from '../services/orcamentos'

type Exclusao =
  { tipo: 'orcamento' } | { tipo: 'entrada' | 'despesa'; item: OrcamentoEntrada | OrcamentoDespesa }
type Janela = { editar: EdicaoLancamentoOrcamento } | { excluir: Exclusao }

const { t, locale } = useI18n()
const rota = useRoute()
const router = useRouter()
const titulo = ref<HTMLElement | null>(null)
const orcamento = ref<OrcamentoMensal | null>(null)
const carregando = ref(true)
const erro = ref('')
const sucesso = ref('')
const janela = ref<Janela | null>(null)
const excluindo = ref(false)
const erroExclusao = ref('')
const importando = ref(false)
const erroImportacao = ref('')
const avisoImportacao = ref<HTMLElement | null>(null)
let consulta = 0

const id = computed(() => {
  const valor = rota.params.id
  const id = Number(valor)
  return typeof valor === 'string' && /^[1-9]\d*$/.test(valor) && Number.isSafeInteger(id)
    ? id
    : null
})
const mes = computed(() =>
  orcamento.value ? formatarCompetencia(orcamento.value.competencia, locale.value) : '',
)
const hoje = competenciaAtual()
const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const destinoLista = computed(() => ({
  name: 'orcamentos-mensais',
  query: { ano: rota.query.ano },
}))
const ocupado = computed(() => carregando.value || excluindo.value || importando.value)

async function carregar() {
  const atual = ++consulta
  if (id.value === null) {
    erro.value = t('orcamentos.naoEncontrado')
    carregando.value = false
    return
  }
  carregando.value = true
  erro.value = ''
  try {
    const dados = await orcamentosApi.buscar(id.value)
    if (atual === consulta) orcamento.value = dados
  } catch (falha) {
    if (atual !== consulta) return
    const mensagem = await erroOrcamento(falha, router)
    if (atual === consulta) erro.value = mensagem
  } finally {
    if (atual === consulta) carregando.value = false
  }
}

function editar(item: OrcamentoEntrada | OrcamentoDespesa) {
  janela.value = { editar: 'tipo' in item ? { tipo: 'despesa', item } : { tipo: 'entrada', item } }
}

function fecharJanela() {
  janela.value = null
  erroExclusao.value = ''
}

async function atualizarDetalhe(chaveSucesso: string) {
  fecharJanela()
  sucesso.value = t(chaveSucesso)
  await carregar()
  await nextTick()
  titulo.value?.focus()
}

async function salvo() {
  const atual = janela.value
  if (!atual || !('editar' in atual)) return
  await atualizarDetalhe(
    atual.editar.tipo === 'entrada' ? 'orcamentos.entradas.salva' : 'orcamentos.despesas.salva',
  )
}

async function importarPrevisoes() {
  const orcamentoId = orcamento.value?.id
  if (ocupado.value || orcamentoId === undefined) return
  const atual = consulta
  importando.value = true
  sucesso.value = ''
  erroImportacao.value = ''
  try {
    const resultado = await orcamentosApi.importarPrevisoes(orcamentoId)
    if (atual !== consulta) return
    orcamento.value = resultado.orcamento
    const quantidade = resultado.quantidadeImportada
    sucesso.value = quantidade
      ? t('orcamentos.importacao.sucesso', { quantidade }, quantidade)
      : t('orcamentos.importacao.vazia')
    await nextTick()
    titulo.value?.focus()
  } catch (falha) {
    if (atual !== consulta) return
    const mensagem = await erroOrcamento(falha, router)
    if (atual !== consulta) return
    erroImportacao.value = mensagem
    await nextTick()
    avisoImportacao.value?.focus()
  } finally {
    importando.value = false
  }
}

async function confirmarExclusao(exclusao: Exclusao) {
  const orcamentoId = orcamento.value?.id
  if (excluindo.value || orcamentoId === undefined) return
  const { tipo } = exclusao
  excluindo.value = true
  erroExclusao.value = ''
  try {
    if (tipo === 'orcamento') {
      await orcamentosApi.excluir(orcamentoId)
      if (id.value === orcamentoId) {
        fecharJanela()
        await router.push(destinoLista.value)
      }
    } else {
      const api = tipo === 'entrada' ? orcamentosApi.entradas : orcamentosApi.despesas
      await api.excluir(orcamentoId, exclusao.item.id)
      if (id.value === orcamentoId) {
        await atualizarDetalhe(
          tipo === 'entrada' ? 'orcamentos.entradas.excluida' : 'orcamentos.despesas.excluida',
        )
      }
    }
  } catch (falha) {
    if (id.value === orcamentoId) erroExclusao.value = await erroOrcamento(falha, router)
  } finally {
    excluindo.value = false
  }
}

function avisoExclusao(exclusao: Exclusao) {
  if (exclusao.tipo === 'orcamento')
    return t('orcamentos.exclusao.avisoOrcamento', { mes: mes.value })
  const chave = exclusao.tipo === 'entrada' ? 'avisoEntrada' : 'avisoDespesa'
  return t('orcamentos.exclusao.' + chave, { nome: nomeClassificacao(exclusao.item) })
}

watch(
  () => rota.params.id,
  async () => {
    orcamento.value = null
    sucesso.value = ''
    erroImportacao.value = ''
    fecharJanela()
    await carregar()
    await nextTick()
    titulo.value?.focus()
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  consulta++
})
</script>

<template>
  <main class="page">
    <RouterLink class="voltar" :to="destinoLista">{{ t('orcamentos.voltar') }}</RouterLink>
    <div class="page-heading">
      <div class="competencia">
        <h1 ref="titulo" tabindex="-1">{{ mes || t('orcamentos.titulo') }}</h1>
        <span v-if="orcamento && orcamento.competencia > hoje" class="futuro badge">{{
          t('orcamentos.futuro')
        }}</span>
      </div>
    </div>

    <p v-if="sucesso" class="notice success" role="status">{{ sucesso }}</p>
    <p v-if="erroImportacao" ref="avisoImportacao" class="notice error" role="alert" tabindex="-1">
      {{ erroImportacao }}
    </p>
    <div v-if="erro" class="falha">
      <p class="notice error" role="alert">{{ erro }}</p>
      <button v-if="id !== null" type="button" class="button secondary" @click="carregar">
        {{ t('orcamentos.tentarNovamente') }}
      </button>
    </div>
    <p v-if="carregando && !orcamento" class="panel empty-state" role="status">
      {{ t('orcamentos.carregandoDetalhe') }}
    </p>

    <div v-if="orcamento" :aria-busy="carregando || importando">
      <dl class="resumo">
        <div class="panel total">
          <dt>{{ t('orcamentos.entradasPrevistas') }}</dt>
          <dd>{{ formatarReais(orcamento.totalEntradas, formatoReais) }}</dd>
        </div>
        <div class="panel total">
          <dt>{{ t('orcamentos.despesasPrevistas') }}</dt>
          <dd>{{ formatarReais(orcamento.totalDespesas, formatoReais) }}</dd>
        </div>
        <div class="panel total saldo">
          <dt>{{ t('orcamentos.saldoPrevisto') }}</dt>
          <dd :class="orcamento.saldoPrevisto.startsWith('-') ? 'negativo' : 'positivo'">
            {{ formatarReais(orcamento.saldoPrevisto, formatoReais) }}
          </dd>
        </div>
      </dl>
      <div class="lancamentos">
        <ListaLancamentosOrcamento
          tipo="entrada"
          :itens="orcamento.entradas"
          :ocupado="ocupado"
          @novo="janela = { editar: { tipo: 'entrada', item: null } }"
          @editar="editar"
          @excluir="(item) => (janela = { excluir: { tipo: 'entrada', item } })"
        />
        <ListaLancamentosOrcamento
          tipo="despesa"
          :itens="orcamento.despesas"
          :ocupado="ocupado"
          @novo="janela = { editar: { tipo: 'despesa', item: null } }"
          @editar="editar"
          @excluir="(item) => (janela = { excluir: { tipo: 'despesa', item } })"
        >
          <template #acoes>
            <button
              class="button secondary"
              type="button"
              :disabled="ocupado"
              @click="importarPrevisoes"
            >
              {{
                t(importando ? 'orcamentos.importacao.importando' : 'orcamentos.importacao.acao')
              }}
            </button>
          </template>
        </ListaLancamentosOrcamento>
      </div>

      <div class="acoes-orcamento">
        <button
          class="text-button danger-text excluir-orcamento"
          type="button"
          aria-haspopup="dialog"
          :disabled="ocupado"
          @click="janela = { excluir: { tipo: 'orcamento' } }"
        >
          {{ t('orcamentos.exclusao.orcamento') }}
        </button>
      </div>

      <FormularioLancamentoOrcamento
        v-if="janela && 'editar' in janela"
        :orcamento-id="orcamento.id"
        :mes="mes"
        :total-entradas="orcamento.totalEntradas"
        :edicao="janela.editar"
        @fechar="fecharJanela"
        @salvo="salvo"
      />
      <AppModal
        v-else-if="janela && 'excluir' in janela"
        :titulo="t('orcamentos.exclusao.' + janela.excluir.tipo)"
        :ocupado="excluindo"
        @fechar="fecharJanela"
      >
        <div class="confirmacao">
          <p class="form-hint">{{ avisoExclusao(janela.excluir) }}</p>
          <p v-if="erroExclusao" class="notice error" role="alert">{{ erroExclusao }}</p>
          <div class="form-actions">
            <button
              type="button"
              class="button secondary"
              :disabled="excluindo"
              @click="fecharJanela"
            >
              {{ t('comum.cancelar') }}
            </button>
            <button
              type="button"
              class="button danger"
              :disabled="excluindo"
              @click="confirmarExclusao(janela.excluir)"
            >
              {{ t(excluindo ? 'orcamentos.exclusao.excluindo' : 'orcamentos.exclusao.confirmar') }}
            </button>
          </div>
        </div>
      </AppModal>
    </div>
  </main>
</template>

<style scoped>
h1:focus {
  outline: none;
}

.voltar {
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  margin-bottom: 12px;
  color: var(--cor-link);
  font-size: 14px;
  font-weight: 650;
}

.competencia {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}

.futuro {
  background: var(--cor-superficie-hover);
  color: var(--cor-link);
}

.excluir-orcamento {
  min-height: 44px;
}

.acoes-orcamento {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.resumo {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  margin: 0 0 24px;
}

.total {
  min-width: 0;
  padding: 18px 20px;
  overflow-wrap: anywhere;
}

.total dt {
  color: var(--cor-texto-secundario);
  font-size: 13px;
  font-weight: 650;
}

.total dd {
  margin: 8px 0 0;
  font-size: clamp(20px, 3vw, 30px);
  font-weight: 750;
  font-variant-numeric: tabular-nums;
}

.positivo {
  color: var(--cor-valor-positivo);
}

.negativo {
  color: var(--cor-valor-negativo);
}

.lancamentos {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.9fr);
  align-items: start;
  gap: 18px;
}

.falha {
  margin-bottom: 20px;
}

.confirmacao {
  padding: 24px;
}

@media (max-width: 940px) {
  .lancamentos {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 560px) {
  .resumo {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .total {
    padding: 12px 14px;
  }

  .total dd {
    font-size: 17px;
  }

  .saldo {
    grid-column: 1 / -1;
  }

  .saldo dd {
    font-size: 24px;
  }
}
</style>
