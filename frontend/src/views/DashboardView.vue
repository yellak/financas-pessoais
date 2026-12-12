<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRouter } from 'vue-router'
import ImportarOfx from '../components/ImportarOfx.vue'
import OrcamentoDashboard from '../components/OrcamentoDashboard.vue'
import { competenciaAtual, formatarCompetencia } from '../orcamento'
import { capitalReservadoApi, type CapitalReservado } from '../services/capitalReservado'
import { ErroApi } from '../services/http'
import { transacoesApi, type ResumoMensalTransacoes } from '../services/transacoes'
import { formatarReais } from '../valores'

const { t, locale } = useI18n()
const router = useRouter()
const competencia = ref(competenciaAtual())
const resumo = ref<ResumoMensalTransacoes | null>(null)
const capital = ref<CapitalReservado | null>(null)
const carregandoResumo = ref(true)
const carregandoCapital = ref(true)
const erroResumo = ref('')
const erroCapital = ref('')
const erroMes = ref(false)
const tentativaResumo = ref(0)
const erroImportacao = ref('')
const avisoImportacao = ref('')

const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const formatoResultado = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'currency',
      currency: 'BRL',
      signDisplay: 'always',
    }),
)
const formatoData = computed(() => new Intl.DateTimeFormat(locale.value, { timeZone: 'UTC' }))
const rotuloMes = computed(() => formatarCompetencia(competencia.value, locale.value))
const maiorGasto = computed(() => resumo.value?.gastosPorCategoria[0]?.valor ?? '0.00')
const metas = computed(() =>
  (capital.value?.propositos ?? [])
    .flatMap((proposito) => {
      const { valorEstimado } = proposito
      if (valorEstimado === null) return []

      const metaEmCentavos = BigInt(valorEstimado.replace('.', ''))
      if (metaEmCentavos <= 0n) return []

      const saldoEmCentavos = BigInt(proposito.valorReservado.replace('.', ''))
      return [{ ...proposito, valorEstimado, metaEmCentavos, saldoEmCentavos }]
    })
    // O produto cruzado compara os percentuais antes do arredondamento.
    .sort((a, b) =>
      Number(b.saldoEmCentavos * a.metaEmCentavos - a.saldoEmCentavos * b.metaEmCentavos),
    ),
)

function reais(valor: string) {
  return formatarReais(valor, formatoReais.value)
}

function formatarData(data: string) {
  return formatoData.value.format(new Date(data + 'T00:00:00Z'))
}

function larguraBarra(valor: string, referencia: string) {
  const percentual = (Number(valor) / Number(referencia)) * 100
  return `${Math.max(0, Math.min(100, percentual))}%`
}

function mudarMes(evento: Event) {
  const campo = evento.currentTarget as HTMLInputElement
  erroMes.value = !/^(?!0000)[0-9]{4}-(0[1-9]|1[0-2])$/.test(campo.value)
  if (erroMes.value) {
    campo.value = competencia.value
  } else {
    competencia.value = campo.value
  }
}

async function mensagemErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : t('erros.inesperado')
}

watch(
  [competencia, tentativaResumo],
  async ([mes], _, cancelar) => {
    let vigente = true
    cancelar(() => (vigente = false))
    resumo.value = null
    erroResumo.value = ''
    carregandoResumo.value = true
    try {
      const dados = await transacoesApi.resumirMes(mes)
      if (vigente) resumo.value = dados
    } catch (falha) {
      if (vigente) {
        const mensagem = await mensagemErro(falha)
        if (vigente) erroResumo.value = mensagem
      }
    } finally {
      if (vigente) carregandoResumo.value = false
    }
  },
  { immediate: true },
)

async function carregarCapital() {
  carregandoCapital.value = true
  erroCapital.value = ''
  try {
    capital.value = await capitalReservadoApi.consultar()
  } catch (falha) {
    erroCapital.value = await mensagemErro(falha)
  } finally {
    carregandoCapital.value = false
  }
}

function limparAvisosImportacao() {
  erroImportacao.value = ''
  avisoImportacao.value = ''
}

onMounted(carregarCapital)
</script>

<template>
  <main class="page dashboard" aria-labelledby="titulo-dashboard">
    <div class="page-heading">
      <h1 id="titulo-dashboard">{{ t('dashboard.titulo') }}</h1>
      <div class="acoes-dashboard">
        <ImportarOfx
          :rotulo="t('dashboard.importarOfx')"
          @iniciar="limparAvisosImportacao"
          @erro="erroImportacao = $event"
          @sucesso="avisoImportacao = $event"
        />
        <RouterLink
          class="button primary nova-transacao"
          :to="{ name: 'transacoes', query: { acao: 'nova' } }"
        >
          <span aria-hidden="true">＋</span> {{ t('transacoes.nova') }}
        </RouterLink>
      </div>
    </div>

    <p v-if="erroImportacao" class="notice error" role="alert">{{ erroImportacao }}</p>
    <p v-if="avisoImportacao" class="notice success" role="status">{{ avisoImportacao }}</p>

    <section aria-labelledby="titulo-resumo" :aria-busy="carregandoResumo">
      <div class="cabecalho-resumo">
        <h2 id="titulo-resumo">{{ t('dashboard.resumoFinanceiro') }}</h2>
        <input
          class="seletor-mes"
          type="month"
          :value="competencia"
          :aria-label="t('dashboard.mesReferencia')"
          :aria-invalid="erroMes || undefined"
          :aria-describedby="erroMes ? 'erro-mes-dashboard' : undefined"
          :placeholder="t('dashboard.formatoMes')"
          min="0001-01"
          max="9999-12"
          @change="mudarMes"
        />
      </div>
      <p v-if="erroMes" id="erro-mes-dashboard" class="notice error" role="alert">
        {{ t('dashboard.mesInvalido') }}
      </p>
      <p v-if="carregandoResumo" class="notice" role="status">{{ t('dashboard.carregando') }}</p>
      <div v-else-if="erroResumo" class="notice error" role="alert">
        {{ erroResumo }}
        <button type="button" class="text-button" @click="tentativaResumo++">
          {{ t('dashboard.tentarNovamente') }}
        </button>
      </div>
      <dl v-else-if="resumo" class="metricas">
        <div class="panel metrica saldo">
          <dt>{{ t('transacoes.saldo.atual') }}</dt>
          <dd>{{ reais(resumo.saldoAtual.valor) }}</dd>
          <dd class="complemento">
            {{ t('dashboard.saldoEm', { data: formatarData(resumo.saldoAtual.data) }) }}
          </dd>
        </div>
        <div class="panel metrica">
          <dt>{{ t('dashboard.entradasMes') }}</dt>
          <dd class="positivo">{{ reais(resumo.entradas) }}</dd>
        </div>
        <div class="panel metrica">
          <dt>{{ t('dashboard.saidasMes') }}</dt>
          <dd class="negativo">{{ reais(resumo.saidas) }}</dd>
        </div>
        <div class="panel metrica">
          <dt>{{ t('dashboard.resultadoMes') }}</dt>
          <dd
            :class="{
              negativo: resumo.resultado.startsWith('-'),
              positivo: Number(resumo.resultado) > 0,
            }"
          >
            {{
              Number(resumo.resultado) === 0
                ? reais(resumo.resultado)
                : formatarReais(resumo.resultado, formatoResultado)
            }}
          </dd>
          <dd class="complemento">{{ t('dashboard.calculoResultado') }}</dd>
        </div>
      </dl>
    </section>

    <OrcamentoDashboard :competencia="competencia" />

    <div class="paineis-dashboard">
      <section class="panel" aria-labelledby="titulo-gastos" :aria-busy="carregandoResumo">
        <div class="cabecalho-painel">
          <h2 id="titulo-gastos">{{ t('dashboard.gastosPorCategoria') }}</h2>
          <p class="complemento">{{ t('dashboard.maioresGastos', { mes: rotuloMes }) }}</p>
        </div>
        <div v-if="resumo" class="corpo-painel">
          <p v-if="!resumo.gastosPorCategoria.length" class="complemento vazio">
            {{ t('dashboard.semGastos') }}
          </p>
          <ul v-else class="lista-barras">
            <li v-for="gasto in resumo.gastosPorCategoria" :key="gasto.id">
              <div class="linha-barra">
                <span>{{ gasto.nome }}</span>
                <strong>{{ reais(gasto.valor) }}</strong>
              </div>
              <span
                class="barra-gasto"
                aria-hidden="true"
                :style="{ width: larguraBarra(gasto.valor, maiorGasto) }"
              />
            </li>
          </ul>
        </div>
      </section>

      <section class="panel" aria-labelledby="titulo-reservado" :aria-busy="carregandoCapital">
        <div class="cabecalho-painel">
          <h2 id="titulo-reservado">{{ t('capitalReservado.titulo') }}</h2>
          <dl v-if="capital" class="total-reservado">
            <dt class="complemento">{{ t('capitalReservado.total') }}</dt>
            <dd>{{ reais(capital.resumo.propositos.totalReservado) }}</dd>
          </dl>
        </div>
        <div class="corpo-painel">
          <p v-if="carregandoCapital" class="complemento vazio" role="status">
            {{ t('capitalReservado.carregando') }}
          </p>
          <div v-else-if="erroCapital" class="notice error" role="alert">
            {{ erroCapital }}
            <button type="button" class="text-button" @click="carregarCapital">
              {{ t('dashboard.tentarNovamente') }}
            </button>
          </div>
          <template v-else-if="capital">
            <ul v-if="metas.length" class="lista-barras">
              <li v-for="meta in metas" :key="meta.id">
                <div class="linha-barra">
                  <strong>{{ meta.nome }}</strong>
                  <span class="complemento">{{
                    t('dashboard.progressoMeta', {
                      reservado: reais(meta.valorReservado),
                      meta: reais(meta.valorEstimado),
                    })
                  }}</span>
                </div>
                <div class="trilho-meta" aria-hidden="true">
                  <span
                    class="barra-meta"
                    :style="{ width: larguraBarra(meta.valorReservado, meta.valorEstimado) }"
                  />
                </div>
              </li>
            </ul>
            <p v-else class="complemento vazio">
              {{
                t(
                  capital.propositos.length
                    ? 'dashboard.semMetas'
                    : 'capitalReservado.proposito.vazio',
                )
              }}
            </p>
            <div class="reservas-pendentes linha-barra">
              <strong>{{ t('capitalReservado.reserva.lista') }}</strong>
              <span>{{
                t('dashboard.lancamentosPendentes', capital.reservasPendentes.length)
              }}</span>
            </div>
          </template>
        </div>
      </section>
    </div>
  </main>
</template>

<style scoped>
.acoes-dashboard,
.cabecalho-resumo,
.linha-barra {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.cabecalho-resumo,
.linha-barra {
  justify-content: space-between;
}

.nova-transacao {
  text-decoration: none;
}

.nova-transacao:hover {
  background: var(--cor-primaria-hover);
}

.dashboard h2 {
  font-size: 21px;
}

.cabecalho-resumo {
  margin-bottom: 16px;
}

.seletor-mes {
  min-height: 44px;
  max-width: 100%;
  padding: 8px 12px;
  border: 1px solid var(--cor-borda-botao-secundario);
  border-radius: 8px;
  color: var(--cor-texto);
  background: var(--cor-superficie);
}

.metricas,
.paineis-dashboard {
  display: grid;
  gap: 16px;
}

.metricas {
  grid-template-columns: repeat(4, minmax(0, 1fr));
  margin: 0;
}

.metrica {
  min-height: 118px;
  padding: 16px 20px;
}

.metrica dt {
  margin-bottom: 6px;
  font-size: 14px;
  font-weight: 650;
}

.metrica dd,
.total-reservado dd {
  margin: 0;
  font-size: clamp(22px, 2.5vw, 30px);
  font-weight: 750;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.saldo,
.reservas-pendentes {
  background: var(--cor-superficie-hover);
}

.metrica .complemento,
.complemento {
  font-size: 13px;
  color: var(--cor-texto-secundario);
  font-weight: 400;
}

.metrica .complemento {
  margin-top: 5px;
}

.positivo {
  color: var(--cor-valor-positivo);
}

.negativo {
  color: var(--cor-valor-negativo);
}

.paineis-dashboard {
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  margin-top: 24px;
}

.cabecalho-painel,
.corpo-painel {
  padding: 20px 24px;
}

.cabecalho-painel {
  border-bottom: 1px solid var(--cor-divisor);
}

.cabecalho-painel p,
.total-reservado {
  margin: 8px 0 0;
}

.total-reservado dt {
  margin-bottom: 3px;
}

.lista-barras {
  display: grid;
  gap: 14px;
  list-style: none;
  margin: 0;
  padding: 0;
  font-size: 14px;
}

.linha-barra {
  overflow-wrap: anywhere;
}

.barra-gasto,
.barra-meta,
.trilho-meta {
  display: block;
  height: 8px;
  border-radius: 8px;
}

.barra-gasto,
.trilho-meta {
  margin-top: 8px;
}

.barra-gasto {
  background: var(--cor-destaque);
}

.trilho-meta {
  background: var(--cor-superficie-hover);
}

.barra-meta {
  background: var(--cor-valor-positivo);
}

.reservas-pendentes {
  margin-top: 20px;
  padding: 14px;
  border-radius: 8px;
  font-size: 14px;
}

.vazio {
  margin: 0;
  padding: 8px 0;
}

@media (max-width: 840px) {
  .metricas {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .paineis-dashboard {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 420px) {
  .cabecalho-painel,
  .corpo-painel,
  .metrica {
    padding: 16px;
  }
}
</style>
