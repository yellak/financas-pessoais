<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import FormularioPrevisaoGasto from '../components/FormularioPrevisaoGasto.vue'
import { ErroApi } from '../services/http'
import { previsoesApi, type ListaPrevisoes, type PrevisaoGasto } from '../services/previsoes'

type Janela =
  | { tipo: 'formulario'; id: number | null }
  | { tipo: 'totais' }
  | { tipo: 'excluir'; gasto: PrevisaoGasto }
  | { tipo: 'zerar' }

const { t, n, locale } = useI18n()
const router = useRouter()
const lista = ref<ListaPrevisoes | null>(null)
const carregando = ref(true)
const confirmando = ref(false)
const janela = ref<Janela | null>(null)
const erro = ref('')
const erroConfirmacao = ref('')
const sucesso = ref('')
const tituloLista = ref<HTMLHeadingElement | null>(null)

const ocupado = computed(() => carregando.value || confirmando.value)
const formatoMoeda = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const secoesTotais = computed(() => {
  const secoes = [
    {
      tipo: 'categorias',
      titulo: t('previsoes.totaisPorCategoria'),
      totais: (lista.value?.totaisPorCategoria ?? []).map((total) => ({
        ...total,
        id: total.categoriaId,
      })),
    },
    {
      tipo: 'grupos',
      titulo: t('previsoes.totaisPorGrupo'),
      totais: (lista.value?.totaisPorGrupoOrcamentario ?? []).map((total) => ({
        ...total,
        id: total.grupoOrcamentarioId,
      })),
    },
  ]
  const maior = Math.max(...secoes.map(({ totais }) => Number(totais[0]?.totalEstimado ?? 0)))
  return secoes
    .filter(({ totais }) => totais.length)
    .map((secao) => ({
      ...secao,
      totais: secao.totais.map((total) => ({
        ...total,
        largura: maior === 0 ? 0 : (Number(total.totalEstimado) / maior) * 100,
      })),
    }))
})
const confirmacao = computed(() => {
  const atual = janela.value
  return atual?.tipo === 'excluir' || atual?.tipo === 'zerar' ? atual : null
})

function formatarValor(valor: string) {
  const [inteiro = '0', centavos = '00'] = valor.split('.')
  return formatoMoeda.value
    .formatToParts(BigInt(inteiro))
    .map((parte) => (parte.type === 'fraction' ? centavos : parte.value))
    .join('')
}

async function mensagemErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : t('erros.inesperado')
}

async function carregar() {
  carregando.value = true
  erro.value = ''
  try {
    lista.value = await previsoesApi.listar()
  } catch (falha) {
    lista.value = null
    erro.value = await mensagemErro(falha)
  } finally {
    carregando.value = false
  }
}

function abrirJanela(novaJanela: Janela) {
  if (ocupado.value) return
  erroConfirmacao.value = ''
  sucesso.value = ''
  janela.value = novaJanela
}

function fecharJanela() {
  janela.value = null
}

async function concluirOperacao(mensagem: string) {
  fecharJanela()
  sucesso.value = mensagem
  await carregar()
  await nextTick()
  tituloLista.value?.focus()
}

function concluirFormulario(atualizado: boolean) {
  return concluirOperacao(
    t(atualizado ? 'previsoes.sucesso.atualizado' : 'previsoes.sucesso.criado'),
  )
}

async function confirmarOperacao() {
  const atual = confirmacao.value
  if (ocupado.value || !atual) return
  erroConfirmacao.value = ''
  confirmando.value = true
  try {
    if (atual.tipo === 'excluir') await previsoesApi.excluir(atual.gasto.id)
    else await previsoesApi.zerarValores()
  } catch (falha) {
    erroConfirmacao.value = await mensagemErro(falha)
    return
  } finally {
    confirmando.value = false
  }
  await concluirOperacao(
    t(atual.tipo === 'excluir' ? 'previsoes.sucesso.excluido' : 'previsoes.sucesso.zerados'),
  )
}

onMounted(carregar)
</script>

<template>
  <main class="page">
    <div class="page-heading">
      <div>
        <h1>{{ t('previsoes.titulo') }}</h1>
        <p class="subtitle">{{ t('previsoes.subtitulo') }}</p>
      </div>
      <button
        type="button"
        class="button primary novo-gasto"
        aria-haspopup="dialog"
        :disabled="ocupado || !lista"
        @click="abrirJanela({ tipo: 'formulario', id: null })"
      >
        <span aria-hidden="true">＋</span> {{ t('previsoes.novoGasto') }}
      </button>
    </div>

    <p v-if="sucesso" class="notice success" role="status">{{ sucesso }}</p>

    <section
      v-if="lista"
      class="panel resumo"
      aria-labelledby="previsao-total"
      :aria-busy="carregando"
    >
      <div class="resumo-valor">
        <h2 id="previsao-total">{{ t('previsoes.totalEstimado') }}</h2>
        <strong>{{ formatarValor(lista.totalEstimado) }}</strong>
      </div>
      <div class="form-actions">
        <button
          type="button"
          class="button secondary botao-zerar"
          aria-haspopup="dialog"
          :disabled="ocupado || !lista.itens.length"
          @click="abrirJanela({ tipo: 'zerar' })"
        >
          {{ t('previsoes.zeramento.acao') }}
        </button>
        <button
          type="button"
          class="button secondary"
          aria-haspopup="dialog"
          :disabled="ocupado"
          @click="abrirJanela({ tipo: 'totais' })"
        >
          {{ t('previsoes.verTotais') }}
        </button>
      </div>
    </section>

    <section class="panel" aria-labelledby="previsao-lista" :aria-busy="carregando">
      <div class="panel-heading">
        <div class="section-title">
          <h2 id="previsao-lista" ref="tituloLista" tabindex="-1">{{ t('previsoes.lista') }}</h2>
          <span v-if="lista" class="count">{{ n(lista.itens.length) }}</span>
        </div>
      </div>
      <div v-if="carregando && !lista" class="empty-state" role="status">
        {{ t('previsoes.carregando') }}
      </div>
      <div v-else-if="erro" class="erro-lista">
        <p class="notice error" role="alert">{{ erro }}</p>
        <button type="button" class="button secondary" @click="carregar">
          {{ t('previsoes.tentarNovamente') }}
        </button>
      </div>
      <div v-else-if="lista && !lista.itens.length" class="empty-state">
        <h3>{{ t('previsoes.listaVazia') }}</h3>
      </div>
      <table v-else-if="lista" class="gastos" role="table" aria-labelledby="previsao-lista">
        <thead role="rowgroup">
          <tr role="row">
            <th scope="col" role="columnheader">{{ t('previsoes.tipoGasto') }}</th>
            <th scope="col" role="columnheader" class="coluna-categoria">
              {{ t('previsoes.classificacao') }}
            </th>
            <th scope="col" role="columnheader" class="coluna-valor">{{ t('previsoes.valor') }}</th>
            <th scope="col" role="columnheader" class="coluna-acoes">{{ t('previsoes.acoes') }}</th>
          </tr>
        </thead>
        <tbody role="rowgroup">
          <tr v-for="gasto in lista.itens" :key="gasto.id" role="row">
            <th scope="row" role="rowheader" class="gasto-descricao">{{ gasto.descricao }}</th>
            <td role="cell" class="gasto-categoria">
              <span class="categoria">
                {{
                  gasto.grupoOrcamentarioId != null
                    ? t('previsoes.nomeGrupo', { nome: gasto.grupoOrcamentarioNome })
                    : gasto.categoriaNome
                }}
              </span>
            </td>
            <td role="cell" class="gasto-valor">{{ formatarValor(gasto.valorEstimado) }}</td>
            <td role="cell" class="gasto-acoes">
              <div class="row-actions">
                <button
                  type="button"
                  class="text-button"
                  aria-haspopup="dialog"
                  :disabled="ocupado"
                  :aria-label="t('previsoes.editarDescricao', { descricao: gasto.descricao })"
                  @click="abrirJanela({ tipo: 'formulario', id: gasto.id })"
                >
                  {{ t('comum.editar') }}
                </button>
                <button
                  type="button"
                  class="text-button danger-text"
                  aria-haspopup="dialog"
                  :disabled="ocupado"
                  :aria-label="t('previsoes.excluirDescricao', { descricao: gasto.descricao })"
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

    <FormularioPrevisaoGasto
      v-if="janela?.tipo === 'formulario'"
      :id="janela.id"
      @fechar="fecharJanela"
      @salvo="concluirFormulario"
    />

    <AppModal
      v-else-if="janela?.tipo === 'totais' && lista"
      :titulo="t('previsoes.totais')"
      @fechar="fecharJanela"
    >
      <div class="modal-corpo">
        <div class="total-popup">
          <strong>{{ t('previsoes.totalEstimado') }}</strong>
          <strong class="total-popup-valor">{{ formatarValor(lista.totalEstimado) }}</strong>
        </div>
        <div v-if="secoesTotais.length" class="secoes-totais">
          <section
            v-for="secao in secoesTotais"
            :key="secao.tipo"
            :aria-labelledby="`previsao-totais-${secao.tipo}`"
          >
            <h3 :id="`previsao-totais-${secao.tipo}`">{{ secao.titulo }}</h3>
            <ul class="totais">
              <li v-for="total in secao.totais" :key="total.id" class="total-categoria">
                <span class="total-categoria-nome">{{ total.nome }}</span>
                <span class="trilho" aria-hidden="true">
                  <span class="barra" :style="{ width: `${total.largura}%` }" />
                </span>
                <strong class="total-categoria-valor">{{
                  formatarValor(total.totalEstimado)
                }}</strong>
              </li>
            </ul>
          </section>
        </div>
        <p v-else class="totais-vazios">{{ t('previsoes.listaVazia') }}</p>
        <div class="form-actions">
          <button type="button" class="button secondary" @click="fecharJanela">
            {{ t('comum.fechar') }}
          </button>
        </div>
      </div>
    </AppModal>

    <AppModal
      v-else-if="confirmacao"
      :titulo="
        t(
          confirmacao.tipo === 'excluir'
            ? 'previsoes.exclusao.titulo'
            : 'previsoes.zeramento.titulo',
        )
      "
      :ocupado="confirmando"
      @fechar="fecharJanela"
    >
      <div class="modal-corpo">
        <p v-if="erroConfirmacao" class="notice error" role="alert">{{ erroConfirmacao }}</p>
        <p class="form-hint">
          {{
            confirmacao.tipo === 'excluir'
              ? t('previsoes.exclusao.aviso', { descricao: confirmacao.gasto.descricao })
              : t('previsoes.zeramento.aviso', { valor: formatarValor('0.00') })
          }}
        </p>
        <div class="form-actions">
          <button
            type="button"
            class="button secondary"
            :disabled="confirmando"
            @click="fecharJanela"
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
                ? t(confirmando ? 'previsoes.exclusao.excluindo' : 'previsoes.exclusao.confirmar')
                : t(confirmando ? 'previsoes.zeramento.zerando' : 'previsoes.zeramento.acao')
            }}
          </button>
        </div>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.novo-gasto {
  flex-shrink: 0;
}

.resumo {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px 24px;
  margin-bottom: 16px;
  padding: 16px 24px;
}

.resumo-valor {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.resumo-valor strong {
  font-size: clamp(22px, 3vw, 28px);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.botao-zerar {
  color: var(--cor-perigo);
  border-color: var(--cor-borda-confirmacao-exclusao);
}

.botao-zerar:hover:enabled {
  background: var(--cor-fundo-confirmacao-exclusao);
}

.gastos {
  width: 100%;
  table-layout: fixed;
  border-collapse: collapse;
  text-align: left;
}

.gastos th,
.gastos td {
  padding: 4px 12px;
  border-bottom: 1px solid var(--cor-divisor);
  overflow-wrap: anywhere;
}

.gastos tr > :first-child {
  padding-left: 24px;
}

.gastos tr > :last-child {
  padding-right: 24px;
}

.gastos thead th {
  padding-block: 13px;
  color: var(--cor-texto-secundario);
  background: var(--cor-fundo);
  font-size: 13px;
}

.gastos tbody tr:last-child > * {
  border-bottom: 0;
}

.coluna-categoria {
  width: 22%;
}

.coluna-valor {
  width: 24%;
  text-align: right;
}

.coluna-acoes {
  width: 10rem;
}

.gasto-acoes .row-actions {
  flex-wrap: nowrap;
}

.gasto-descricao,
.gasto-valor {
  font-size: 14px;
  font-weight: 650;
}

.gasto-descricao {
  white-space: pre-wrap;
}

.categoria {
  display: inline-block;
  padding: 4px 10px;
  border-radius: 6px;
  color: var(--cor-texto-contador);
  background: var(--cor-fundo-contador);
  font-size: 12px;
}

.gasto-valor,
.total-popup-valor,
.total-categoria-valor {
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.modal-corpo,
.erro-lista {
  padding: 24px;
  overflow-wrap: anywhere;
}

.total-popup {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 16px;
  padding: 14px 16px;
  border-radius: 8px;
  background: var(--cor-superficie-hover);
  font-size: 14px;
}

.total-popup-valor {
  font-size: 21px;
}

.secoes-totais {
  display: grid;
  gap: 20px;
  margin: 20px 0 24px;
}

.totais {
  display: grid;
  gap: 14px;
  padding: 0;
  margin: 12px 0 0;
  list-style: none;
}

.total-categoria {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr) minmax(0, 1fr);
  align-items: center;
  gap: 12px;
  font-size: 14px;
}

.total-categoria-nome {
  font-weight: 650;
}

.trilho {
  display: block;
  height: 8px;
  border-radius: 4px;
  background: var(--cor-fundo-contador);
}

.barra {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--cor-destaque);
}

.totais-vazios {
  margin: 20px 0;
  color: var(--cor-texto-secundario);
  font-size: 14px;
}

@media (max-width: 760px) {
  .resumo,
  .modal-corpo,
  .erro-lista {
    padding: 18px;
  }

  .gastos,
  .gastos tbody {
    display: block;
  }

  .gastos thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }

  .gastos tbody tr {
    display: grid;
    grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
    align-items: center;
    gap: 8px;
    padding: 14px 18px 8px;
  }

  .gastos tbody tr + tr {
    border-top: 1px solid var(--cor-divisor);
  }

  .gastos tbody tr > *,
  .gastos tbody tr > :first-child,
  .gastos tbody tr > :last-child {
    padding: 0;
    border: 0;
  }

  .gasto-descricao,
  .gasto-acoes {
    grid-column: 1 / -1;
  }
}

@media (max-width: 460px) {
  .total-categoria {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 6px 12px;
  }

  .trilho {
    grid-area: 2 / 1 / 3 / -1;
  }
}
</style>
