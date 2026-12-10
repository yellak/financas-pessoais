<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import FormularioGastoDistribuicao from '../components/FormularioGastoDistribuicao.vue'
import { calcularPrevia, erroDistribuicao, normalizarValorDistribuicao } from '../distribuicaoValor'
import {
  distribuicaoValorApi,
  type DistribuicaoValor,
  type GastoDistribuicao,
} from '../services/distribuicaoValor'
import { formatarReais } from '../valores'

type Janela =
  | { tipo: 'formulario'; gasto: GastoDistribuicao | null }
  | { tipo: 'excluir'; gasto: GastoDistribuicao }
  | { tipo: 'zerar' }

const { t, locale } = useI18n()
const router = useRouter()
const distribuicao = ref<DistribuicaoValor | null>(null)
const valorDistribuir = ref('')
const considerarDizimo = ref(false)
const campoValor = ref<HTMLInputElement | null>(null)
const tituloGastos = ref<HTMLHeadingElement | null>(null)
const janela = ref<Janela | null>(null)
const carregando = ref(true)
const salvando = ref(false)
const confirmando = ref(false)
const erroCarregamento = ref('')
const erroConfiguracao = ref('')
const erroConfirmacao = ref('')
const sucesso = ref('')

const ocupado = computed(
  () => carregando.value || salvando.value || confirmando.value || !!erroCarregamento.value,
)
const formatoMoeda = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const formatoCampo = computed(
  () => new Intl.NumberFormat(locale.value, { minimumFractionDigits: 2, maximumFractionDigits: 2 }),
)
const valorNormalizado = computed(() => normalizarValorDistribuicao(valorDistribuir.value))
const configuracaoAlterada = computed(
  () =>
    !!distribuicao.value &&
    (valorNormalizado.value !== distribuicao.value.valorDistribuir ||
      considerarDizimo.value !== distribuicao.value.considerarDizimo),
)
const previa = computed(() => {
  const atual = distribuicao.value
  if (!atual || !configuracaoAlterada.value) return atual
  if (valorNormalizado.value === null) return null
  return calcularPrevia(valorNormalizado.value, considerarDizimo.value, atual.totalGastos)
})
const podeZerar = computed(
  () =>
    !!distribuicao.value &&
    (configuracaoAlterada.value ||
      distribuicao.value.considerarDizimo ||
      distribuicao.value.valorDistribuir !== '0.00' ||
      distribuicao.value.totalGastos !== '0.00'),
)
const confirmacao = computed(() => {
  const atual = janela.value
  return atual?.tipo === 'excluir' || atual?.tipo === 'zerar' ? atual : null
})

function formatar(valor: string) {
  return formatarReais(valor, formatoMoeda.value)
}

function preencherConfiguracao(atual: DistribuicaoValor) {
  valorDistribuir.value = formatarReais(atual.valorDistribuir, formatoCampo.value)
  considerarDizimo.value = atual.considerarDizimo
  erroConfiguracao.value = ''
}

async function carregar() {
  const preservarEdicao = configuracaoAlterada.value
  carregando.value = true
  erroCarregamento.value = ''
  try {
    const atual = await distribuicaoValorApi.consultar()
    distribuicao.value = atual
    if (!preservarEdicao) preencherConfiguracao(atual)
  } catch (falha) {
    erroCarregamento.value = await erroDistribuicao(falha, router)
  } finally {
    carregando.value = false
  }
}

async function salvarConfiguracao() {
  if (ocupado.value || !configuracaoAlterada.value) return
  erroConfiguracao.value = ''
  sucesso.value = ''
  if (valorNormalizado.value === null) {
    erroConfiguracao.value = t('distribuicao.valorInvalido')
    campoValor.value?.focus()
    return
  }

  salvando.value = true
  try {
    const atual = await distribuicaoValorApi.atualizar({
      valorDistribuir: valorNormalizado.value,
      considerarDizimo: considerarDizimo.value,
    })
    distribuicao.value = atual
    preencherConfiguracao(atual)
    sucesso.value = t('distribuicao.sucesso.configuracaoSalva')
  } catch (falha) {
    erroConfiguracao.value = await erroDistribuicao(falha, router)
  } finally {
    salvando.value = false
  }
}

function abrirJanela(novaJanela: Janela) {
  if (ocupado.value) return
  erroConfirmacao.value = ''
  sucesso.value = ''
  janela.value = novaJanela
}

async function concluirOperacao(mensagem: string, zerou = false) {
  janela.value = null
  sucesso.value = mensagem
  if (zerou) distribuicao.value = null
  await carregar()
  await nextTick()
  if (zerou) campoValor.value?.focus()
  else tituloGastos.value?.focus()
}

async function confirmarOperacao() {
  const atual = confirmacao.value
  if (ocupado.value || !atual) return

  confirmando.value = true
  erroConfirmacao.value = ''
  try {
    if (atual.tipo === 'excluir') await distribuicaoValorApi.excluirGasto(atual.gasto.id)
    else await distribuicaoValorApi.zerarTudo()
  } catch (falha) {
    erroConfirmacao.value = await erroDistribuicao(falha, router)
    return
  } finally {
    confirmando.value = false
  }

  const zerou = atual.tipo === 'zerar'
  await concluirOperacao(
    t(zerou ? 'distribuicao.sucesso.zerada' : 'distribuicao.sucesso.excluido'),
    zerou,
  )
}

onMounted(carregar)
</script>

<template>
  <main class="page">
    <div class="page-heading">
      <h1>{{ t('distribuicao.titulo') }}</h1>
    </div>

    <p v-if="sucesso" class="notice success" role="status">{{ sucesso }}</p>
    <div v-if="erroCarregamento" class="falha-carregamento">
      <p class="notice error" role="alert">{{ erroCarregamento }}</p>
      <button type="button" class="button secondary" @click="carregar">
        {{ t('distribuicao.tentarNovamente') }}
      </button>
    </div>
    <p v-if="carregando && !distribuicao" class="panel empty-state" role="status">
      {{ t('distribuicao.carregando') }}
    </p>

    <template v-if="distribuicao">
      <section
        class="panel distribuicao"
        :aria-label="t('distribuicao.resumo')"
        :aria-busy="carregando || salvando"
      >
        <form class="configuracao" novalidate @submit.prevent="salvarConfiguracao">
          <p v-if="erroConfiguracao" class="notice error" role="alert">{{ erroConfiguracao }}</p>
          <div class="field">
            <label for="valor-distribuir">{{ t('distribuicao.valorDistribuir') }}</label>
            <div class="campo-moeda">
              <span aria-hidden="true">{{ t('distribuicao.moeda') }}</span>
              <input
                id="valor-distribuir"
                ref="campoValor"
                v-model="valorDistribuir"
                inputmode="decimal"
                required
                :disabled="ocupado"
                :aria-invalid="(!!erroConfiguracao && valorNormalizado === null) || undefined"
                @input="erroConfiguracao = ''"
              />
            </div>
          </div>
          <label class="checkbox-field opcao-dizimo">
            <input v-model="considerarDizimo" type="checkbox" :disabled="ocupado" />
            {{ t('distribuicao.considerarDizimo') }}
          </label>
          <button type="submit" class="button primary" :disabled="ocupado || !configuracaoAlterada">
            {{ t(salvando ? 'comum.salvando' : 'comum.salvarAlteracoes') }}
          </button>
        </form>

        <div class="resumo">
          <dl class="totais" aria-live="polite">
            <div class="total">
              <dt>{{ t('distribuicao.dizimo') }}</dt>
              <dd>{{ previa ? formatar(previa.dizimo) : t('distribuicao.totalIndisponivel') }}</dd>
              <dd class="total-descricao">
                {{
                  t(
                    considerarDizimo
                      ? 'distribuicao.dizimoPercentual'
                      : 'distribuicao.dizimoDesmarcado',
                  )
                }}
              </dd>
            </div>
            <div class="total">
              <dt>{{ t('distribuicao.totalGastos') }}</dt>
              <dd>{{ formatar(distribuicao.totalGastos) }}</dd>
            </div>
            <div class="total total-restante">
              <dt>{{ t('distribuicao.restante') }}</dt>
              <dd :class="{ negativo: previa?.restante.startsWith('-') }">
                {{ previa ? formatar(previa.restante) : t('distribuicao.totalIndisponivel') }}
              </dd>
              <dd class="total-descricao">{{ t('distribuicao.restanteDescricao') }}</dd>
            </div>
          </dl>
          <button
            type="button"
            class="button secondary botao-zerar"
            aria-haspopup="dialog"
            :disabled="ocupado || !podeZerar"
            @click="abrirJanela({ tipo: 'zerar' })"
          >
            {{ t('distribuicao.zeramento.acao') }}
          </button>
        </div>
      </section>

      <section class="panel" aria-labelledby="distribuicao-lista" :aria-busy="carregando">
        <div class="panel-heading">
          <h2 id="distribuicao-lista" ref="tituloGastos" tabindex="-1">
            {{ t('distribuicao.gastos') }}
          </h2>
          <button
            type="button"
            class="button primary novo-gasto"
            aria-haspopup="dialog"
            :disabled="ocupado"
            @click="abrirJanela({ tipo: 'formulario', gasto: null })"
          >
            <span aria-hidden="true">＋</span> {{ t('distribuicao.gasto.novo') }}
          </button>
        </div>
        <div v-if="!distribuicao.gastos.length" class="empty-state">
          <h3>{{ t('distribuicao.listaVazia') }}</h3>
        </div>
        <table v-else class="gastos" aria-labelledby="distribuicao-lista">
          <thead>
            <tr>
              <th scope="col">{{ t('distribuicao.gasto.nome') }}</th>
              <th scope="col" class="gasto-valor">{{ t('distribuicao.gasto.valor') }}</th>
              <th scope="col" class="gasto-acoes">{{ t('distribuicao.gasto.acoes') }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="gasto in distribuicao.gastos" :key="gasto.id">
              <th scope="row" class="gasto-nome">{{ gasto.nome }}</th>
              <td class="gasto-valor">{{ formatar(gasto.valor) }}</td>
              <td class="gasto-acoes">
                <div class="acoes-linha">
                  <button
                    type="button"
                    class="text-button"
                    aria-haspopup="dialog"
                    :aria-label="t('distribuicao.gasto.editarNome', { nome: gasto.nome })"
                    :disabled="ocupado"
                    @click="abrirJanela({ tipo: 'formulario', gasto })"
                  >
                    {{ t('comum.editar') }}
                  </button>
                  <button
                    type="button"
                    class="text-button danger-text"
                    aria-haspopup="dialog"
                    :aria-label="t('distribuicao.gasto.excluirNome', { nome: gasto.nome })"
                    :disabled="ocupado"
                    @click="abrirJanela({ tipo: 'excluir', gasto })"
                  >
                    {{ t('comum.excluir') }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </section>
    </template>

    <FormularioGastoDistribuicao
      v-if="janela?.tipo === 'formulario'"
      :gasto="janela.gasto"
      @fechar="janela = null"
      @salvo="concluirOperacao"
    />
    <AppModal
      v-else-if="confirmacao"
      :titulo="
        t(
          confirmacao.tipo === 'excluir'
            ? 'distribuicao.exclusao.titulo'
            : 'distribuicao.zeramento.titulo',
        )
      "
      :ocupado="confirmando"
      @fechar="janela = null"
    >
      <div class="category-form">
        <p v-if="erroConfirmacao" class="notice error" role="alert">{{ erroConfirmacao }}</p>
        <p class="form-hint">
          {{
            confirmacao.tipo === 'excluir'
              ? t('distribuicao.exclusao.aviso', { nome: confirmacao.gasto.nome })
              : t('distribuicao.zeramento.aviso', { valor: formatar('0.00') })
          }}
        </p>
        <div class="form-actions">
          <button
            type="button"
            class="button secondary"
            :disabled="confirmando"
            @click="janela = null"
          >
            {{ t('comum.cancelar') }}
          </button>
          <button
            type="button"
            class="button danger"
            :disabled="confirmando"
            @click="confirmarOperacao"
          >
            {{
              confirmacao.tipo === 'excluir'
                ? t(
                    confirmando
                      ? 'distribuicao.exclusao.excluindo'
                      : 'distribuicao.exclusao.confirmar',
                  )
                : t(confirmando ? 'distribuicao.zeramento.zerando' : 'distribuicao.zeramento.acao')
            }}
          </button>
        </div>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.distribuicao {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 3fr);
  gap: 24px;
  margin-bottom: 24px;
  padding: 24px;
}

.configuracao {
  padding-right: 24px;
  border-right: 1px solid var(--cor-divisor);
}

.configuracao .field {
  margin-bottom: 10px;
}

.campo-moeda {
  position: relative;
}

.campo-moeda span {
  position: absolute;
  top: 50%;
  left: 12px;
  padding-right: 10px;
  border-right: 1px solid var(--cor-divisor);
  color: var(--cor-texto-secundario);
  font-size: 13px;
  font-weight: 650;
  transform: translateY(-50%);
  pointer-events: none;
}

.campo-moeda input {
  padding-left: 54px;
  font-size: 16px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.opcao-dizimo {
  align-items: center;
  width: fit-content;
  min-height: 44px;
  margin: 0 0 12px;
  font-weight: 650;
}

.opcao-dizimo input {
  width: 18px;
  height: 18px;
  margin: 0;
}

.resumo {
  display: grid;
  align-content: space-between;
  justify-items: end;
  gap: 16px;
}

.totais {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  width: 100%;
  margin: 0;
}

.total {
  padding: 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 10px;
  background: var(--cor-fundo);
  overflow-wrap: anywhere;
}

.total-restante {
  border-color: var(--cor-borda-botao-secundario);
  background: var(--cor-superficie-hover);
}

.total dt {
  font-size: 14px;
  font-weight: 650;
}

.total dd {
  margin: 8px 0 0;
  font-size: clamp(18px, 2.1vw, 26px);
  font-weight: 750;
  font-variant-numeric: tabular-nums;
}

.total .total-descricao {
  color: var(--cor-texto-secundario);
  font-size: 12px;
  font-weight: 400;
  line-height: 1.4;
}

.negativo {
  color: var(--cor-valor-negativo);
}

.botao-zerar {
  color: var(--cor-perigo);
  border-color: var(--cor-borda-confirmacao-exclusao);
}

.botao-zerar:hover:enabled {
  background: var(--cor-fundo-confirmacao-exclusao);
}

.falha-carregamento {
  margin-bottom: 24px;
}

.novo-gasto {
  flex-shrink: 0;
}

.gastos {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  text-align: left;
}

.gastos th,
.gastos td {
  padding: 8px 12px;
  border-bottom: 1px solid var(--cor-divisor);
  font-size: 14px;
  overflow-wrap: anywhere;
}

.gastos thead th {
  padding-block: 12px;
  color: var(--cor-texto-secundario);
  background: var(--cor-fundo);
  font-size: 13px;
}

.gastos tr > :first-child {
  padding-left: 24px;
}

.gastos tr > :last-child {
  padding-right: 24px;
}

.gastos tbody tr:last-child > * {
  border-bottom: 0;
}

.gasto-nome {
  font-weight: 650;
  white-space: pre-wrap;
}

.gasto-valor {
  width: 30%;
  text-align: right;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.gasto-acoes {
  width: 10.5rem;
  text-align: right;
}

.acoes-linha {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

.acoes-linha button {
  min-height: 36px;
}

@media (max-width: 900px) {
  .distribuicao {
    grid-template-columns: minmax(0, 1fr);
  }

  .configuracao {
    padding-right: 0;
    padding-bottom: 24px;
    border-right: 0;
    border-bottom: 1px solid var(--cor-divisor);
  }
}

@media (max-width: 520px) {
  .distribuicao {
    gap: 18px;
    padding: 18px;
  }

  .configuracao {
    padding-bottom: 18px;
  }

  .totais {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .total-restante {
    grid-column: 1 / -1;
  }

  .gastos th,
  .gastos td {
    padding: 8px;
  }

  .gastos tr > :first-child {
    padding-left: 16px;
  }

  .gastos tr > :last-child {
    padding-right: 16px;
  }

  .gasto-acoes {
    width: 5rem;
  }

  .acoes-linha {
    flex-direction: column;
    align-items: flex-end;
    gap: 0;
  }
}
</style>
