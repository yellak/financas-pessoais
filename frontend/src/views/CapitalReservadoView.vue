<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRouter } from 'vue-router'
import {
  erroCapitalReservado,
  normalizarValorReserva,
  type RegistroCapital,
} from '../capitalReservado'
import AppModal from '../components/AppModal.vue'
import FormularioCapitalReservado from '../components/FormularioCapitalReservado.vue'
import PercentualProposito from '../components/PercentualProposito.vue'
import {
  capitalReservadoApi,
  locaisReserva,
  type CapitalReservado,
} from '../services/capitalReservado'
import { formatarReais, paraCampoDecimal } from '../valores'

type Janela =
  | { tipo: 'formulario'; registro: RegistroCapital; somenteLeitura: boolean }
  | { tipo: 'excluir'; registro: RegistroCapital; nome: string }
  | { tipo: 'processar' }

const props = defineProps<{ reservando?: boolean }>()
const { t, locale } = useI18n()
const router = useRouter()
const dados = ref<CapitalReservado | null>(null)
const carregando = ref(true)
const gravando = ref(false)
const erro = ref('')
const erroJanela = ref('')
const erroEsperado = ref('')
const sucesso = ref('')
const janela = ref<Janela | null>(null)
const esperado = ref('')
const esperadoNormalizado = computed(() => normalizarValorReserva(esperado.value))
const titulo = ref<HTMLHeadingElement | null>(null)
const tituloLista = ref<HTMLHeadingElement | null>(null)
const propositos = computed(() => dados.value?.propositos ?? [])
const reservas = computed(() => dados.value?.reservasPendentes ?? [])
const tipo = computed(() => (props.reservando ? 'reserva' : 'proposito'))
const totais = computed(() =>
  props.reservando ? dados.value?.resumo.reservasPendentes : dados.value?.resumo.propositos,
)
const pendencias = computed(() => new Set(reservas.value.map(({ propositoId }) => propositoId)))
const formato = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const ocupado = computed(() => carregando.value || gravando.value)
const esperadoAlterado = computed(
  () => esperadoNormalizado.value !== dados.value?.resumo.valorEsperado,
)
const esperadoConfere = computed(
  () => esperadoNormalizado.value === dados.value?.resumo.reservasPendentes.totalReservado,
)

const linhas = computed(() => {
  if (props.reservando) {
    const porId = new Map(propositos.value.map((item) => [item.id, item]))
    return reservas.value.map((item) => ({
      id: item.id,
      registro: { tipo: 'reserva', item } satisfies RegistroCapital,
      nome:
        porId.get(item.propositoId)?.nome ?? t('capitalReservado.reserva.propositoIndisponivel'),
      local: porId.get(item.propositoId)?.localReserva,
      valorReservado: item.valorReservado,
      valorEstimado: null,
      motivo: '',
    }))
  }
  return propositos.value.map((item) => ({
    id: item.id,
    registro: { tipo: 'proposito', item } satisfies RegistroCapital,
    nome: item.nome,
    local: item.localReserva,
    valorReservado: item.valorReservado,
    valorEstimado: item.valorEstimado,
    motivo:
      Number(item.valorReservado) > 0
        ? t('capitalReservado.proposito.saldoPositivo')
        : pendencias.value.has(item.id)
          ? t('capitalReservado.proposito.reservasPendentes')
          : '',
  }))
})

function moeda(valor: string) {
  return formatarReais(valor, formato.value)
}

async function carregar(preservarEsperado = false) {
  const manterEdicao = preservarEsperado && esperadoAlterado.value
  carregando.value = true
  erro.value = ''
  try {
    const resultado = await capitalReservadoApi.consultar()
    dados.value = resultado
    if (!manterEdicao) esperado.value = paraCampoDecimal(resultado.resumo.valorEsperado)
  } catch (falha) {
    erro.value = await erroCapitalReservado(falha, router)
  } finally {
    carregando.value = false
  }
}

function abrirJanela(nova: Janela) {
  if (ocupado.value) return
  erroJanela.value = ''
  sucesso.value = ''
  janela.value = nova
}

function abrirFormulario(registro: RegistroCapital, somenteLeitura = false) {
  abrirJanela({ tipo: 'formulario', registro, somenteLeitura })
}

async function concluir(mensagem: string) {
  janela.value = null
  sucesso.value = mensagem
  await carregar(true)
  await nextTick()
  tituloLista.value?.focus()
}

function exibirValorEsperado(valor: string) {
  if (dados.value) dados.value.resumo.valorEsperado = valor
  esperado.value = paraCampoDecimal(valor)
  erroEsperado.value = ''
}

async function salvarEsperado() {
  if (ocupado.value || !esperadoAlterado.value || !dados.value) return
  const valor = esperadoNormalizado.value
  erroEsperado.value = ''
  sucesso.value = ''
  if (valor === null) {
    erroEsperado.value = t('capitalReservado.valorInvalido')
    return
  }
  gravando.value = true
  try {
    await capitalReservadoApi.atualizarValorEsperado(valor)
    exibirValorEsperado(valor)
    sucesso.value = t('capitalReservado.reservar.esperadoSalvo')
  } catch (falha) {
    erroEsperado.value = await erroCapitalReservado(falha, router)
  } finally {
    gravando.value = false
  }
}

async function confirmar() {
  const atual = janela.value
  if (ocupado.value || !atual || atual.tipo === 'formulario') return
  gravando.value = true
  erroJanela.value = ''
  try {
    if (atual.tipo === 'processar') {
      await capitalReservadoApi.aplicarReservas()
      exibirValorEsperado('0.00')
      await concluir(t('capitalReservado.reservar.processadas'))
    } else {
      const { registro } = atual
      if (!registro.item) return
      if (registro.tipo === 'proposito')
        await capitalReservadoApi.excluirProposito(registro.item.id)
      else await capitalReservadoApi.excluirReserva(registro.item.id)
      await concluir(t(`capitalReservado.${registro.tipo}.excluido`))
    }
  } catch (falha) {
    erroJanela.value = await erroCapitalReservado(falha, router)
  } finally {
    gravando.value = false
  }
}

watch(
  () => props.reservando,
  async () => {
    janela.value = null
    sucesso.value = ''
    erroEsperado.value = ''
    await nextTick()
    titulo.value?.focus()
  },
)

onMounted(() => carregar())
</script>

<template>
  <main class="page capital-reservado">
    <div class="page-heading">
      <h1 ref="titulo" tabindex="-1">
        {{ t(reservando ? 'capitalReservado.reservar.titulo' : 'capitalReservado.titulo') }}
      </h1>
      <RouterLink
        v-if="reservando"
        :to="{ name: 'capital-reservado' }"
        class="button secondary navegar"
        :aria-label="t('capitalReservado.reservar.voltarParaCapital')"
      >
        <span aria-hidden="true">←</span> {{ t('capitalReservado.reservar.voltar') }}
      </RouterLink>
      <RouterLink
        v-else
        :to="{ name: 'capital-reservado-reservar' }"
        class="button primary navegar"
      >
        {{ t('capitalReservado.reservar.titulo') }} <span aria-hidden="true">→</span>
      </RouterLink>
    </div>

    <p v-if="sucesso" class="notice success" role="status">{{ sucesso }}</p>
    <div v-if="erro" class="panel aviso-lista">
      <p class="notice error" role="alert">{{ erro }}</p>
      <button type="button" class="button secondary" @click="carregar(Boolean(dados))">
        {{ t('capitalReservado.tentarNovamente') }}
      </button>
    </div>
    <p v-else-if="carregando && !dados" class="panel empty-state" role="status">
      {{ t('capitalReservado.carregando') }}
    </p>
    <template v-else-if="dados && totais">
      <dl class="totais" :aria-label="t('capitalReservado.totais')" :aria-busy="carregando">
        <div class="panel total principal">
          <dt>
            {{ t(reservando ? 'capitalReservado.reservar.total' : 'capitalReservado.total') }}
          </dt>
          <dd>{{ moeda(totais.totalReservado) }}</dd>
        </div>
        <div v-for="local in locaisReserva" :key="local" class="panel total">
          <dt>{{ t(`capitalReservado.locais.${local}`) }}</dt>
          <dd>{{ moeda(totais.totaisPorLocal[local]) }}</dd>
        </div>
      </dl>

      <form
        v-if="reservando"
        class="panel conferencia"
        :aria-busy="ocupado"
        novalidate
        @submit.prevent="salvarEsperado"
      >
        <div class="field campo-esperado" :class="esperadoConfere ? 'confere' : 'divergente'">
          <label for="capital-valor-esperado">{{ t('capitalReservado.reservar.esperaSe') }}</label>
          <input
            id="capital-valor-esperado"
            v-model="esperado"
            aria-describedby="capital-conferencia"
            :aria-invalid="esperadoNormalizado === null"
            :disabled="ocupado"
            @input="erroEsperado = ''"
          />
          <p id="capital-conferencia" role="status">
            {{
              t(
                esperadoNormalizado === null
                  ? 'capitalReservado.valorInvalido'
                  : esperadoConfere
                    ? 'capitalReservado.reservar.confere'
                    : 'capitalReservado.reservar.diferente',
              )
            }}
          </p>
        </div>
        <div class="form-actions">
          <button
            type="submit"
            class="button secondary"
            :disabled="ocupado || !esperadoAlterado || esperadoNormalizado === null"
          >
            {{ t('capitalReservado.reservar.salvarEsperado') }}
          </button>
          <button
            type="button"
            class="button primary"
            aria-haspopup="dialog"
            :disabled="ocupado || !reservas.length"
            @click="abrirJanela({ tipo: 'processar' })"
          >
            {{ t('capitalReservado.reservar.processar') }}
          </button>
        </div>
        <p v-if="erroEsperado" class="notice error" role="alert">{{ erroEsperado }}</p>
      </form>

      <section class="panel" aria-labelledby="capital-lista" :aria-busy="carregando">
        <div class="panel-heading">
          <h2 id="capital-lista" ref="tituloLista" tabindex="-1">
            {{ t(`capitalReservado.${tipo}.lista`) }}
          </h2>
          <button
            type="button"
            class="button secondary"
            aria-haspopup="dialog"
            :disabled="ocupado || (reservando && !propositos.length)"
            @click="abrirFormulario({ tipo, item: null })"
          >
            {{ t(`capitalReservado.${tipo}.novo`) }}
          </button>
        </div>
        <p v-if="!linhas.length" class="empty-state">
          {{
            t(
              reservando && !propositos.length
                ? 'capitalReservado.reserva.semPropositos'
                : `capitalReservado.${tipo}.vazio`,
            )
          }}
        </p>
        <ul v-else class="category-list">
          <li v-for="linha in linhas" :key="linha.id" class="category-item registro">
            <div class="registro-cabecalho">
              <h3>{{ linha.nome }}</h3>
              <strong class="registro-valor">{{ moeda(linha.valorReservado) }}</strong>
            </div>
            <p class="registro-detalhes">
              <span v-if="linha.local">{{ t(`capitalReservado.locais.${linha.local}`) }}</span>
              <span v-if="linha.valorEstimado !== null">
                {{
                  t('capitalReservado.proposito.estimadoValor', {
                    valor: moeda(linha.valorEstimado),
                  })
                }}
              </span>
              <PercentualProposito
                v-if="linha.valorEstimado !== null"
                :valor-estimado="linha.valorEstimado"
                :valor-reservado="linha.valorReservado"
              />
            </p>
            <div class="row-actions">
              <button
                type="button"
                class="text-button"
                aria-haspopup="dialog"
                :aria-label="t(`capitalReservado.${tipo}.visualizarNome`, { nome: linha.nome })"
                :disabled="ocupado"
                @click="abrirFormulario(linha.registro, true)"
              >
                {{ t('comum.visualizar') }}
              </button>
              <button
                type="button"
                class="text-button"
                aria-haspopup="dialog"
                :aria-label="t(`capitalReservado.${tipo}.editarNome`, { nome: linha.nome })"
                :disabled="ocupado"
                @click="abrirFormulario(linha.registro)"
              >
                {{ t('comum.editar') }}
              </button>
              <button
                type="button"
                class="text-button danger-text"
                aria-haspopup="dialog"
                :aria-label="t(`capitalReservado.${tipo}.excluirNome`, { nome: linha.nome })"
                :aria-describedby="linha.motivo ? `capital-bloqueio-${linha.id}` : undefined"
                :disabled="ocupado || Boolean(linha.motivo)"
                @click="
                  abrirJanela({ tipo: 'excluir', registro: linha.registro, nome: linha.nome })
                "
              >
                {{ t('comum.excluir') }}
              </button>
            </div>
            <p v-if="linha.motivo" :id="`capital-bloqueio-${linha.id}`" class="form-hint">
              {{ linha.motivo }}
            </p>
          </li>
        </ul>
      </section>
    </template>

    <FormularioCapitalReservado
      v-if="janela?.tipo === 'formulario'"
      :registro="janela.registro"
      :somente-leitura="janela.somenteLeitura"
      :propositos="propositos"
      @fechar="janela = null"
      @salvo="concluir"
    />
    <AppModal
      v-else-if="janela"
      :titulo="
        t(
          janela.tipo === 'processar'
            ? 'capitalReservado.reservar.confirmarTitulo'
            : 'capitalReservado.excluirTitulo',
        )
      "
      :ocupado="gravando"
      @fechar="janela = null"
    >
      <div class="confirmacao">
        <p v-if="erroJanela" class="notice error" role="alert">{{ erroJanela }}</p>
        <p class="form-hint">
          {{
            janela.tipo === 'processar'
              ? t('capitalReservado.reservar.confirmarAviso')
              : t(`capitalReservado.${janela.registro.tipo}.confirmarExclusao`, {
                  nome: janela.nome,
                })
          }}
        </p>
        <div class="form-actions">
          <button
            type="button"
            class="button secondary"
            :disabled="gravando"
            @click="janela = null"
          >
            {{ t('comum.cancelar') }}
          </button>
          <button
            type="button"
            class="button"
            :class="janela.tipo === 'processar' ? 'primary' : 'danger'"
            :disabled="gravando"
            @click="confirmar"
          >
            {{
              t(
                janela.tipo === 'processar'
                  ? gravando
                    ? 'capitalReservado.reservar.processando'
                    : 'capitalReservado.reservar.confirmar'
                  : gravando
                    ? 'capitalReservado.excluindo'
                    : 'comum.excluir',
              )
            }}
          </button>
        </div>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.capital-reservado {
  max-width: 1024px;
}

.navegar {
  text-decoration: none;
}

.navegar:hover {
  background: var(--cor-superficie-hover);
}

.navegar.primary:hover {
  background: var(--cor-primaria-hover);
}

.totais {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 0 0 20px;
}

.total {
  padding: 16px;
}

.total.principal {
  background: var(--cor-superficie-hover);
}

.total dt,
.registro-detalhes {
  color: var(--cor-texto-secundario);
  font-size: 13px;
}

.total dd {
  margin: 4px 0 0;
  font-size: clamp(18px, 3vw, 24px);
  font-weight: 700;
}

.total dd,
.registro-valor {
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.conferencia {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px 24px;
  margin-bottom: 20px;
}

.conferencia,
.registro,
.aviso-lista,
.confirmacao {
  padding: 16px 24px;
}

.campo-esperado {
  flex: 1 1 200px;
  gap: 4px;
  margin: 0;
}

.campo-esperado p {
  margin: 6px 0 0;
  font-size: 13px;
  font-weight: 650;
}

.campo-esperado.confere {
  color: var(--cor-valor-positivo);
}

.campo-esperado.divergente {
  color: var(--cor-valor-negativo);
}

.campo-esperado input {
  margin-top: 4px;
  border-color: currentColor;
  color: inherit;
  font-variant-numeric: tabular-nums;
}

.conferencia .notice {
  flex-basis: 100%;
  margin: 0;
}

.conferencia .form-actions {
  align-self: center;
  margin: 0;
}

.conferencia[aria-busy='false'] button:disabled {
  cursor: default;
}

.registro-cabecalho {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 4px 16px;
  overflow-wrap: anywhere;
}

.registro-detalhes {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px 16px;
  margin: 4px 0 0;
}

.registro .form-hint {
  margin: 0;
}

.registro button:disabled {
  cursor: default;
}

.confirmacao {
  overflow-wrap: anywhere;
}

@media (max-width: 600px) {
  .totais {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .total.principal {
    grid-column: 1 / -1;
  }

  .conferencia,
  .registro,
  .aviso-lista,
  .confirmacao {
    padding: 16px;
  }
}
</style>
