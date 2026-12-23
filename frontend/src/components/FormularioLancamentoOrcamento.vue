<script setup lang="ts">
import { computed, nextTick, onMounted, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRouter } from 'vue-router'
import {
  chaveClassificacao,
  opcoesClassificacao,
  type VinculoOrcamentario,
} from '../classificacaoOrcamentaria'
import {
  calcularPercentualParcela,
  calcularValorParcela,
  erroOrcamento,
  formatarReais,
  normalizarDecimal,
  paraCampoDecimal,
  somarValoresOrcamento,
  type EdicaoLancamentoOrcamento,
} from '../orcamento'
import { categoriasApi, type Categoria } from '../services/categorias'
import { gruposApi, type GrupoOrcamentario } from '../services/grupos'
import {
  orcamentosApi,
  type ItemDespesaOrcamento,
  type OrcamentoDespesaInput,
  type TipoDespesaOrcamento,
} from '../services/orcamentos'
import AppModal from './AppModal.vue'

const props = defineProps<{
  orcamentoId: number
  mes: string
  totalEntradas: string
  edicao: EdicaoLancamentoOrcamento
}>()
const emit = defineEmits<{ fechar: []; salvo: [] }>()
const { t, locale } = useI18n()
const router = useRouter()
const campos = useId()
const botaoAdicionar = ref<HTMLButtonElement | null>(null)
const avisoErro = ref<HTMLElement | null>(null)
const categorias = ref<Categoria[]>([])
const grupos = ref<GrupoOrcamentario[]>([])
const carregando = ref(true)
const carregado = ref(false)
const salvando = ref(false)
const erro = ref('')
const campoInvalido = ref('')
const despesa = props.edicao.tipo === 'despesa' ? props.edicao.item : null
const classificacao = ref(props.edicao.item ? chaveClassificacao(props.edicao.item) : '')
const opcoes = computed(() => {
  const compararPorNome = (a: { nome: string }, b: { nome: string }) =>
    a.nome.localeCompare(b.nome, locale.value)
  return opcoesClassificacao(
    [...categorias.value].sort(compararPorNome),
    [...grupos.value].sort(compararPorNome),
  )
})
const itensClassificacao = computed(() => opcoes.value.flatMap((secao) => secao.itens))
const tipo = ref<TipoDespesaOrcamento>(despesa?.tipo ?? 'FIXO')
const tipos: TipoDespesaOrcamento[] = ['FIXO', 'PARCELA', 'LISTA_VALORES']
const valor = ref(paraCampoDecimal(props.edicao.item?.valor ?? null))
const percentual = ref(paraCampoDecimal(despesa?.percentualInformado ?? null))
const base = ref<'valor' | 'percentual'>(
  despesa?.percentualInformado != null ? 'percentual' : 'valor',
)
let proximoItem = 0

function novoItem(item?: ItemDespesaOrcamento) {
  return {
    id: ++proximoItem,
    valor: paraCampoDecimal(item?.valor ?? null),
    comentario: item?.comentario ?? '',
  }
}

const itens = ref(
  despesa?.itens?.map(novoItem) ?? (props.edicao.tipo === 'despesa' ? [novoItem()] : []),
)
const secao = props.edicao.tipo === 'entrada' ? 'orcamentos.entradas' : 'orcamentos.despesas'
const titulo = t(secao + (props.edicao.item ? '.editar' : '.nova'))
const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const totalLista = computed(() => {
  const valores = itens.value.map((item) => normalizarDecimal(item.valor, 2))
  if (valores.some((valor) => valor === null)) return null
  return somarValoresOrcamento(valores.filter((valor) => valor !== null))
})

const valorNoCampo = computed({
  get() {
    if (tipo.value !== 'PARCELA' || base.value === 'valor') return valor.value
    const decimal = normalizarDecimal(percentual.value, 6)
    return decimal === null
      ? ''
      : paraCampoDecimal(calcularValorParcela(props.totalEntradas, decimal))
  },
  set(novo: string) {
    base.value = 'valor'
    valor.value = novo
  },
})

const percentualNoCampo = computed({
  get() {
    if (base.value === 'percentual') return percentual.value
    const decimal = normalizarDecimal(valor.value, 2)
    return decimal === null
      ? ''
      : paraCampoDecimal(calcularPercentualParcela(props.totalEntradas, decimal))
  },
  set(novo: string) {
    base.value = 'percentual'
    percentual.value = novo
  },
})

function erroDoCampo(chave: string, campo: string) {
  erro.value = t(chave)
  campoInvalido.value = campos + '-' + campo
  document.getElementById(campoInvalido.value)?.focus()
}

function mensagemDoCampo(campo: string) {
  return campoInvalido.value === campos + '-' + campo ? campos + '-erro' : undefined
}

async function adicionarItem() {
  const item = novoItem()
  itens.value.push(item)
  await nextTick()
  document.getElementById(campos + '-valor-' + item.id)?.focus()
}

async function removerItem(indice: number) {
  itens.value.splice(indice, 1)
  const vizinho = itens.value[indice] ?? itens.value[indice - 1]
  await nextTick()
  if (campoInvalido.value && !document.getElementById(campoInvalido.value)?.isConnected) {
    erro.value = ''
    campoInvalido.value = ''
  }
  if (vizinho) document.getElementById(campos + '-valor-' + vizinho.id)?.focus()
  else botaoAdicionar.value?.focus()
}

function limparErro() {
  erro.value = ''
  campoInvalido.value = ''
}

async function carregarClassificacoes() {
  carregando.value = true
  erro.value = ''
  try {
    const [categoriasAtuais, gruposAtuais] = await Promise.all([
      categoriasApi.listar(),
      props.edicao.tipo === 'despesa' ? gruposApi.listar() : [],
    ])
    categorias.value = categoriasAtuais
    grupos.value = gruposAtuais
    carregado.value = true
  } catch (falha) {
    erro.value = await erroOrcamento(falha, router)
  } finally {
    carregando.value = false
  }
}

function dadosDespesa(vinculo: VinculoOrcamentario): OrcamentoDespesaInput | null {
  if (tipo.value === 'LISTA_VALORES') {
    const lista: ItemDespesaOrcamento[] = []
    for (const item of itens.value) {
      const decimal = normalizarDecimal(item.valor, 2)
      if (decimal === null) {
        erroDoCampo('orcamentos.formulario.valorInvalido', 'valor-' + item.id)
        return null
      }
      lista.push({ valor: decimal, comentario: item.comentario })
    }
    return { ...vinculo, tipo: 'LISTA_VALORES', itens: lista }
  }

  if (tipo.value === 'PARCELA' && base.value === 'percentual') {
    const decimal = normalizarDecimal(percentual.value, 6)
    if (decimal === null) {
      erroDoCampo('orcamentos.formulario.percentualInvalido', 'percentual')
      return null
    }
    return { ...vinculo, tipo: 'PARCELA', percentualInformado: decimal }
  }

  const decimal = normalizarDecimal(valor.value, 2)
  if (decimal === null) {
    erroDoCampo('orcamentos.formulario.valorInvalido', 'valor')
    return null
  }
  return { ...vinculo, tipo: tipo.value, valorInformado: decimal }
}

async function salvar() {
  if (salvando.value || !carregado.value) return
  limparErro()
  const { edicao, orcamentoId } = props
  const vinculo = itensClassificacao.value.find(
    (item) => item.chave === classificacao.value,
  )?.vinculo
  if (!vinculo) {
    erroDoCampo(
      edicao.tipo === 'entrada'
        ? 'orcamentos.formulario.categoriaObrigatoria'
        : 'classificacaoOrcamentaria.obrigatoria',
      'classificacao',
    )
    return
  }

  salvando.value = true
  try {
    if (edicao.tipo === 'entrada') {
      if (vinculo.categoriaId === undefined) return
      const decimal = normalizarDecimal(valor.value, 2)
      if (decimal === null) {
        erroDoCampo('orcamentos.formulario.valorInvalido', 'valor')
        return
      }
      const dados = { categoriaId: vinculo.categoriaId, valor: decimal }
      if (edicao.item) await orcamentosApi.entradas.atualizar(orcamentoId, edicao.item.id, dados)
      else await orcamentosApi.entradas.criar(orcamentoId, dados)
    } else {
      const dados = dadosDespesa(vinculo)
      if (!dados) return
      if (edicao.item) await orcamentosApi.despesas.atualizar(orcamentoId, edicao.item.id, dados)
      else await orcamentosApi.despesas.criar(orcamentoId, dados)
    }
    emit('salvo')
  } catch (falha) {
    erro.value = await erroOrcamento(falha, router)
    await nextTick()
    avisoErro.value?.focus()
  } finally {
    salvando.value = false
  }
}

onMounted(carregarClassificacoes)
</script>

<template>
  <AppModal class="editor-lancamento" :titulo="titulo" :ocupado="salvando" @fechar="emit('fechar')">
    <p v-if="carregando" class="empty-state" role="status">
      {{
        t(
          edicao.tipo === 'entrada'
            ? 'orcamentos.formulario.carregandoCategorias'
            : 'orcamentos.formulario.carregandoClassificacoes',
        )
      }}
    </p>
    <div v-else class="editor">
      <p
        v-if="erro"
        :id="campos + '-erro'"
        ref="avisoErro"
        class="notice error"
        role="alert"
        tabindex="-1"
      >
        {{ erro }}
      </p>
      <form
        v-if="carregado && itensClassificacao.length"
        novalidate
        :aria-busy="salvando"
        @submit.prevent="salvar"
      >
        <p class="mes">{{ mes }}</p>

        <div class="campos" :class="{ 'duas-colunas': edicao.tipo === 'despesa' }">
          <div class="field">
            <label :for="campos + '-classificacao'">
              {{
                t(
                  edicao.tipo === 'entrada'
                    ? 'orcamentos.categoria'
                    : 'classificacaoOrcamentaria.titulo',
                )
              }}
            </label>
            <select
              :id="campos + '-classificacao'"
              v-model="classificacao"
              :name="edicao.tipo === 'entrada' ? 'categoriaId' : 'classificacao'"
              :aria-invalid="!!mensagemDoCampo('classificacao') || undefined"
              :aria-describedby="mensagemDoCampo('classificacao')"
              :disabled="salvando"
              required
            >
              <option value="" disabled>
                {{
                  t(
                    edicao.tipo === 'entrada'
                      ? 'orcamentos.formulario.selecionarCategoria'
                      : 'classificacaoOrcamentaria.selecionar',
                  )
                }}
              </option>
              <template v-if="edicao.tipo === 'entrada'">
                <option v-for="item in itensClassificacao" :key="item.chave" :value="item.chave">
                  {{ item.nome }}
                </option>
              </template>
              <template v-else>
                <optgroup v-for="secao in opcoes" :key="secao.tipo" :label="secao.rotulo">
                  <option v-for="item in secao.itens" :key="item.chave" :value="item.chave">
                    {{ item.nome }}
                  </option>
                </optgroup>
              </template>
            </select>
          </div>
          <div v-if="edicao.tipo === 'despesa'" class="field">
            <label :for="campos + '-tipo'">{{ t('orcamentos.tipo') }}</label>
            <select
              :id="campos + '-tipo'"
              v-model="tipo"
              name="tipo"
              :disabled="salvando"
              @change="limparErro"
            >
              <option v-for="opcao in tipos" :key="opcao" :value="opcao">
                {{ t('orcamentos.tipos.' + opcao) }}
              </option>
            </select>
          </div>
        </div>

        <template v-if="tipo !== 'LISTA_VALORES'">
          <div class="campos" :class="{ 'duas-colunas': tipo === 'PARCELA' }">
            <div class="field">
              <label :for="campos + '-valor'">{{ t('orcamentos.valorEmReais') }}</label>
              <input
                :id="campos + '-valor'"
                v-model="valorNoCampo"
                type="text"
                name="valor"
                inputmode="decimal"
                autocomplete="off"
                :placeholder="t('orcamentos.formulario.valorExemplo')"
                :aria-required="tipo !== 'PARCELA' || base === 'valor'"
                :aria-invalid="!!mensagemDoCampo('valor') || undefined"
                :aria-describedby="mensagemDoCampo('valor')"
                :disabled="salvando"
              />
            </div>
            <div v-if="tipo === 'PARCELA'" class="field">
              <label :for="campos + '-percentual'">{{ t('orcamentos.despesas.percentual') }}</label>
              <input
                :id="campos + '-percentual'"
                v-model="percentualNoCampo"
                type="text"
                name="percentual"
                inputmode="decimal"
                autocomplete="off"
                :aria-required="base === 'percentual'"
                :aria-invalid="!!mensagemDoCampo('percentual') || undefined"
                :aria-describedby="mensagemDoCampo('percentual') ?? campos + '-base'"
                :disabled="salvando"
              />
            </div>
          </div>
          <p v-if="tipo === 'PARCELA'" :id="campos + '-base'" class="form-hint">
            {{
              t('orcamentos.despesas.baseParcela', {
                valor: formatarReais(totalEntradas, formatoReais),
              })
            }}
            <span
              v-if="totalEntradas === '0.00' && base === 'valor'"
              class="percentual-indisponivel"
            >
              {{ t('orcamentos.despesas.percentualIndisponivel') }}
            </span>
          </p>
        </template>

        <section v-else class="itens" :aria-labelledby="campos + '-itens'">
          <h3 :id="campos + '-itens'">{{ t('orcamentos.despesas.itens') }}</h3>
          <ol class="lista-itens">
            <li v-for="(item, indice) in itens" :key="item.id" class="item">
              <div class="field item-valor">
                <label :for="campos + '-valor-' + item.id">{{
                  t('orcamentos.valorEmReais')
                }}</label>
                <input
                  :id="campos + '-valor-' + item.id"
                  v-model="item.valor"
                  type="text"
                  name="itemValor"
                  inputmode="decimal"
                  autocomplete="off"
                  :placeholder="t('orcamentos.formulario.valorExemplo')"
                  :aria-label="t('orcamentos.despesas.itemValor', { numero: indice + 1 })"
                  :aria-invalid="!!mensagemDoCampo('valor-' + item.id) || undefined"
                  :aria-describedby="mensagemDoCampo('valor-' + item.id)"
                  :disabled="salvando"
                  required
                />
              </div>
              <div class="field item-comentario">
                <label :for="campos + '-comentario-' + item.id">{{
                  t('orcamentos.despesas.comentario')
                }}</label>
                <input
                  :id="campos + '-comentario-' + item.id"
                  v-model="item.comentario"
                  type="text"
                  name="itemComentario"
                  maxlength="500"
                  :aria-label="t('orcamentos.despesas.itemComentario', { numero: indice + 1 })"
                  :disabled="salvando"
                />
              </div>
              <button
                class="text-button danger-text remover"
                type="button"
                :aria-label="t('orcamentos.despesas.removerItem', { numero: indice + 1 })"
                :disabled="salvando"
                @click="removerItem(indice)"
              >
                {{ t('orcamentos.despesas.remover') }}
              </button>
            </li>
          </ol>
          <button
            ref="botaoAdicionar"
            class="button secondary"
            type="button"
            :disabled="salvando"
            @click="adicionarItem"
          >
            <span aria-hidden="true">+</span> {{ t('orcamentos.despesas.adicionarItem') }}
          </button>
        </section>

        <div class="rodape">
          <div v-if="tipo === 'LISTA_VALORES'" class="total-itens" role="status">
            <span>{{ t('orcamentos.despesas.total') }}</span>
            <strong v-if="totalLista !== null">{{
              formatarReais(totalLista, formatoReais)
            }}</strong>
            <small v-else>{{ t('orcamentos.despesas.totalComValorInvalido') }}</small>
          </div>
          <div class="form-actions">
            <button
              class="button secondary"
              type="button"
              :disabled="salvando"
              @click="emit('fechar')"
            >
              {{ t('comum.cancelar') }}
            </button>
            <button class="button primary" type="submit" :disabled="salvando">
              {{
                t(
                  salvando
                    ? 'comum.salvando'
                    : edicao.item
                      ? 'comum.salvarAlteracoes'
                      : secao + '.salvar',
                )
              }}
            </button>
          </div>
        </div>
      </form>
      <template v-else-if="carregado">
        <p class="form-hint">
          {{
            t(
              edicao.tipo === 'entrada'
                ? 'orcamentos.formulario.semCategorias'
                : 'orcamentos.formulario.semClassificacoes',
            )
          }}
        </p>
        <div class="form-actions">
          <RouterLink class="button primary" to="/categorias">
            {{ t('orcamentos.formulario.abrirCategorias') }}
          </RouterLink>
          <RouterLink
            v-if="edicao.tipo === 'despesa'"
            class="button secondary"
            to="/grupos-orcamentarios"
          >
            {{ t('orcamentos.formulario.abrirGrupos') }}
          </RouterLink>
        </div>
      </template>
      <button v-else class="button secondary" type="button" @click="carregarClassificacoes">
        {{ t('orcamentos.tentarNovamente') }}
      </button>
    </div>
  </AppModal>
</template>

<style scoped>
dialog.editor-lancamento {
  width: min(640px, calc(100% - 32px));
  scroll-padding-top: 96px;
}

.editor {
  padding: 20px 24px 24px;
}

.mes {
  margin: 0 0 18px;
  color: var(--cor-texto-secundario);
  font-size: 14px;
}

.campos {
  display: grid;
  gap: 0 16px;
}

.duas-colunas {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.field [aria-invalid='true'] {
  border-color: var(--cor-perigo);
}

.percentual-indisponivel {
  display: block;
  margin-top: 6px;
}

.lista-itens {
  margin: 8px 0 14px;
  padding: 0;
  list-style: none;
}

.item {
  display: grid;
  grid-template-columns: minmax(104px, 1fr) minmax(0, 2fr) auto;
  align-items: end;
  gap: 10px;
  padding-block: 8px;
}

.item .field {
  margin: 0;
}

.item .remover {
  min-height: 44px;
}

.rodape {
  margin-top: 18px;
}

.total-itens {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: baseline;
  gap: 8px 16px;
  margin: 0 0 18px;
  padding: 14px 16px;
  border-radius: 8px;
  background: var(--cor-superficie-hover);
  color: var(--cor-texto);
  font-size: 14px;
  font-weight: 650;
  overflow-wrap: anywhere;
}

.total-itens strong {
  font-size: 20px;
  font-variant-numeric: tabular-nums;
}

.total-itens small {
  color: var(--cor-texto-secundario);
  font-weight: 400;
}

.empty-state {
  margin: 0;
}

@media (max-width: 520px) {
  .editor {
    padding: 18px;
  }

  .duas-colunas,
  .item {
    grid-template-columns: minmax(0, 1fr);
  }

  .item {
    gap: 8px;
    padding-block: 12px;
  }

  .item + .item {
    border-top: 1px solid var(--cor-divisor);
  }

  .item .remover {
    justify-self: end;
  }
}
</style>
