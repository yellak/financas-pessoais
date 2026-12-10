<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import { competenciaAtual, erroOrcamento, formatarCompetencia, formatarReais } from '../orcamento'
import { orcamentosApi, type OrcamentoMensalResumo } from '../services/orcamentos'

const { t, locale } = useI18n()
const rota = useRoute()
const router = useRouter()
const campos = useId()
const titulo = ref<HTMLElement | null>(null)
const campoAno = ref<HTMLInputElement | null>(null)
const orcamentos = ref<OrcamentoMensalResumo[]>([])
const carregando = ref(true)
const erroLista = ref('')
const criando = ref(false)
const salvando = ref<'criar' | 'importar' | null>(null)
const erroFormulario = ref('')
const anoInvalido = ref(false)
const mesNovo = ref('')
const anoNovo = ref('')

const ano = computed(() => {
  const valor = rota.query.ano
  return typeof valor === 'string' && /^[1-9]\d{0,3}$/.test(valor) ? valor : ''
})
const anos = computed(() => {
  const valores = new Set(
    orcamentos.value.map((orcamento) => anoDaCompetencia(orcamento.competencia)),
  )
  if (ano.value) valores.add(ano.value)
  return [...valores].sort((a, b) => Number(b) - Number(a))
})
const visiveis = computed(() =>
  ano.value
    ? orcamentos.value.filter((orcamento) => anoDaCompetencia(orcamento.competencia) === ano.value)
    : orcamentos.value,
)
const hoje = competenciaAtual()
const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const meses = computed(() => {
  const formato = new Intl.DateTimeFormat(locale.value, { timeZone: 'UTC', month: 'long' })
  return Array.from({ length: 12 }, (_, indice) => {
    const nome = formato.format(new Date(Date.UTC(2000, indice, 1)))
    return {
      numero: String(indice + 1).padStart(2, '0'),
      nome: nome.charAt(0).toLocaleUpperCase(locale.value) + nome.slice(1),
    }
  })
})

function anoDaCompetencia(competencia: string) {
  return String(Number(competencia.slice(0, 4)))
}

function destino(id: number) {
  return { name: 'orcamento-mensal', params: { id }, query: ano.value ? { ano: ano.value } : {} }
}

function alterarAno(evento: Event) {
  const valor = (evento.target as HTMLSelectElement).value
  void router.replace({ name: 'orcamentos-mensais', query: valor ? { ano: valor } : {} })
}

async function carregar() {
  carregando.value = true
  erroLista.value = ''
  try {
    orcamentos.value = await orcamentosApi.listar()
  } catch (falha) {
    erroLista.value = await erroOrcamento(falha, router)
  } finally {
    carregando.value = false
  }
}

function abrirFormulario() {
  anoNovo.value = ano.value || anoDaCompetencia(hoje)
  mesNovo.value = hoje.slice(5)
  anoInvalido.value = false
  erroFormulario.value = ''
  criando.value = true
}

async function criar(importar = false) {
  if (salvando.value) return
  anoInvalido.value = !/^\d{1,4}$/.test(anoNovo.value) || Number(anoNovo.value) < 1
  if (anoInvalido.value) {
    erroFormulario.value = t('orcamentos.anoInvalido')
    campoAno.value?.focus()
    return
  }

  erroFormulario.value = ''
  salvando.value = importar ? 'importar' : 'criar'
  try {
    const orcamento = await orcamentosApi.criar({
      competencia: anoNovo.value.padStart(4, '0') + '-' + mesNovo.value,
      importarGastosPrevistos: importar ? true : undefined,
    })
    criando.value = false
    await router.push(destino(orcamento.id))
  } catch (falha) {
    erroFormulario.value = await erroOrcamento(falha, router)
  } finally {
    salvando.value = null
  }
}

onMounted(async () => {
  await nextTick()
  titulo.value?.focus()
  await carregar()
})
</script>

<template>
  <main class="page">
    <div class="page-heading">
      <h1 ref="titulo" tabindex="-1">{{ t('orcamentos.titulo') }}</h1>
      <button class="button primary" type="button" aria-haspopup="dialog" @click="abrirFormulario">
        <span aria-hidden="true">+</span> {{ t('orcamentos.novo') }}
      </button>
    </div>

    <div v-if="anos.length && !erroLista" class="field filtro-ano">
      <label :for="campos + '-filtro'">{{ t('orcamentos.ano') }}</label>
      <select :id="campos + '-filtro'" :value="ano" name="ano" @change="alterarAno">
        <option value="">{{ t('orcamentos.todosAnos') }}</option>
        <option v-for="opcao in anos" :key="opcao" :value="opcao">{{ opcao }}</option>
      </select>
    </div>

    <section class="panel" :aria-label="t('orcamentos.titulo')" :aria-busy="carregando">
      <p v-if="carregando" class="empty-state" role="status">
        {{ t('orcamentos.carregandoLista') }}
      </p>
      <div v-else-if="erroLista" class="falha-lista">
        <p class="notice error" role="alert">{{ erroLista }}</p>
        <button type="button" class="button secondary" @click="carregar">
          {{ t('orcamentos.tentarNovamente') }}
        </button>
      </div>
      <p v-else-if="!visiveis.length" class="empty-state" role="status">
        {{ ano ? t('orcamentos.anoVazio', { ano }) : t('orcamentos.listaVazia') }}
      </p>
      <template v-else>
        <div class="linha cabecalho" aria-hidden="true">
          <span>{{ t('orcamentos.competencia') }}</span>
          <div class="indicadores">
            <span>{{ t('orcamentos.entradasPrevistas') }}</span>
            <span>{{ t('orcamentos.despesasPrevistas') }}</span>
            <span>{{ t('orcamentos.saldoPrevisto') }}</span>
          </div>
        </div>
        <ul class="lista">
          <li v-for="orcamento in visiveis" :key="orcamento.id">
            <RouterLink class="linha orcamento" :to="destino(orcamento.id)">
              <span class="competencia">
                <strong>{{ formatarCompetencia(orcamento.competencia, locale) }}</strong>
                <span v-if="orcamento.competencia > hoje" class="futuro badge">{{
                  t('orcamentos.futuro')
                }}</span>
              </span>
              <dl class="indicadores">
                <div>
                  <dt>{{ t('orcamentos.entradasPrevistas') }}</dt>
                  <dd>{{ formatarReais(orcamento.totalEntradas, formatoReais) }}</dd>
                </div>
                <div>
                  <dt>{{ t('orcamentos.despesasPrevistas') }}</dt>
                  <dd>{{ formatarReais(orcamento.totalDespesas, formatoReais) }}</dd>
                </div>
                <div class="saldo">
                  <dt>{{ t('orcamentos.saldoPrevisto') }}</dt>
                  <dd :class="orcamento.saldoPrevisto.startsWith('-') ? 'negativo' : 'positivo'">
                    {{ formatarReais(orcamento.saldoPrevisto, formatoReais) }}
                  </dd>
                </div>
              </dl>
              <span class="abrir" aria-hidden="true">{{ t('orcamentos.abrir') }} ›</span>
            </RouterLink>
          </li>
        </ul>
      </template>
    </section>

    <AppModal
      v-if="criando"
      :titulo="t('orcamentos.novo')"
      :ocupado="salvando !== null"
      @fechar="criando = false"
    >
      <form class="criacao" novalidate @submit.prevent="criar()">
        <p v-if="erroFormulario" :id="campos + '-erro'" class="notice error" role="alert">
          {{ erroFormulario }}
        </p>
        <div class="campos-competencia">
          <div class="field">
            <label :for="campos + '-mes'">{{ t('orcamentos.mes') }}</label>
            <select
              :id="campos + '-mes'"
              v-model="mesNovo"
              name="mes"
              :disabled="salvando !== null"
              required
            >
              <option v-for="mes in meses" :key="mes.numero" :value="mes.numero">
                {{ mes.nome }}
              </option>
            </select>
          </div>
          <div class="field">
            <label :for="campos + '-ano'">{{ t('orcamentos.ano') }}</label>
            <input
              :id="campos + '-ano'"
              ref="campoAno"
              v-model.trim="anoNovo"
              type="text"
              name="ano"
              maxlength="4"
              inputmode="numeric"
              :aria-invalid="anoInvalido || undefined"
              :aria-describedby="anoInvalido ? campos + '-erro' : undefined"
              :disabled="salvando !== null"
              required
            />
          </div>
        </div>
        <div class="form-actions">
          <button
            type="button"
            class="button secondary"
            :disabled="salvando !== null"
            @click="criando = false"
          >
            {{ t('comum.cancelar') }}
          </button>
          <button
            type="button"
            class="button secondary"
            :disabled="salvando !== null"
            @click="criar(true)"
          >
            {{
              t(
                salvando === 'importar'
                  ? 'orcamentos.importacao.criando'
                  : 'orcamentos.importacao.criar',
              )
            }}
          </button>
          <button type="submit" class="button primary" :disabled="salvando !== null">
            {{ t(salvando === 'criar' ? 'comum.salvando' : 'orcamentos.criar') }}
          </button>
        </div>
      </form>
    </AppModal>
  </main>
</template>

<style scoped>
h1:focus {
  outline: none;
}

.filtro-ano {
  flex-direction: row;
  align-items: center;
  gap: 12px;
}

.filtro-ano select {
  width: auto;
  min-width: 150px;
}

.lista,
.indicadores,
.indicadores dd {
  margin: 0;
  padding: 0;
}

.lista {
  list-style: none;
}

.linha {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 2.55fr) 66px;
  align-items: center;
  gap: 18px;
  padding: 20px 24px;
}

.cabecalho {
  color: var(--cor-texto-secundario);
  background: var(--cor-fundo);
  font-size: 13px;
  font-weight: 650;
}

.indicadores {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  text-align: right;
  overflow-wrap: anywhere;
}

.indicadores dt {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
}

.orcamento {
  border-top: 1px solid var(--cor-divisor);
  color: var(--cor-texto);
  text-decoration: none;
  font-size: 14px;
}

.orcamento:hover,
.orcamento:focus-visible {
  background: var(--cor-superficie-hover);
}

.orcamento:focus-visible {
  outline-offset: -4px;
}

.competencia {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: var(--cor-link);
  font-size: 15px;
}

.abrir,
.saldo dd {
  font-weight: 700;
}

.abrir {
  color: var(--cor-link);
  text-align: right;
}

.futuro {
  background: var(--cor-superficie-hover);
  color: var(--cor-link);
}

.positivo {
  color: var(--cor-valor-positivo);
}

.negativo {
  color: var(--cor-valor-negativo);
}

.empty-state {
  margin: 0;
}

.falha-lista,
.criacao {
  padding: 24px;
}

.campos-competencia {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
}

@media (max-width: 760px) {
  .cabecalho {
    display: none;
  }

  .orcamento {
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 14px;
    padding: 18px;
  }

  .lista li:first-child .orcamento {
    border-top: 0;
  }

  .indicadores {
    grid-column: 1 / -1;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px 16px;
    text-align: left;
  }

  .indicadores dt {
    position: static;
    width: auto;
    height: auto;
    overflow: visible;
    clip-path: none;
    color: var(--cor-texto-secundario);
    font-size: 12px;
  }

  .indicadores dd {
    margin-top: 3px;
  }

  .saldo {
    grid-column: 1 / -1;
    grid-row: 1;
  }

  .saldo dd {
    font-size: 18px;
  }

  .abrir {
    grid-column: 2;
    grid-row: 1;
    font-size: 13px;
  }
}
</style>
