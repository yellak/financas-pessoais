<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRouter } from 'vue-router'
import AppModal from '../components/AppModal.vue'
import { categoriasApi, type Categoria } from '../services/categorias'
import { gruposApi, type GrupoOrcamentario, type GrupoOrcamentarioInput } from '../services/grupos'
import { ErroApi } from '../services/http'

type Janela =
  { modo: 'formulario'; id: number | null } | { modo: 'excluir'; grupo: GrupoOrcamentario }

const { t, n, locale } = useI18n()
const router = useRouter()
const nomeId = useId()
const nomeInput = ref<HTMLInputElement | null>(null)
const tituloLista = ref<HTMLHeadingElement | null>(null)
const grupos = ref<GrupoOrcamentario[]>([])
const categorias = ref<Categoria[]>([])
const formulario = reactive<GrupoOrcamentarioInput>({ nome: '', categoriaIds: [] })
const janela = ref<Janela | null>(null)
const carregando = ref(true)
const carregandoFormulario = ref(false)
const formularioPronto = ref(false)
const gravando = ref(false)
const erro = ref('')
const erroModal = ref('')
const sucesso = ref('')

const gruposOrdenados = computed(() =>
  [...grupos.value].sort((a, b) => a.nome.localeCompare(b.nome, locale.value)),
)
const categoriasOrdenadas = computed(() =>
  [...categorias.value].sort((a, b) => a.nome.localeCompare(b.nome, locale.value)),
)

function nomeCategoria(categoria: GrupoOrcamentario['categorias'][number]) {
  return categoria.ativa
    ? categoria.nome
    : t('grupos.formulario.categoriaInativa', { nome: categoria.nome })
}

async function mensagemErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return ''
  }
  return falha instanceof Error ? falha.message : t('erros.inesperado')
}

async function carregar() {
  erro.value = ''
  carregando.value = true
  try {
    grupos.value = await gruposApi.listar()
  } catch (falha) {
    erro.value = await mensagemErro(falha)
  } finally {
    carregando.value = false
  }
}

function abrirJanela(nova: Janela) {
  erroModal.value = ''
  sucesso.value = ''
  janela.value = nova
  if (nova.modo === 'formulario') return carregarFormulario()
}

function fecharJanela() {
  janela.value = null
}

async function carregarFormulario() {
  const atual = janela.value
  if (atual?.modo !== 'formulario' || carregandoFormulario.value) return
  erroModal.value = ''
  formularioPronto.value = false
  carregandoFormulario.value = true
  try {
    const grupo = atual.id === null ? null : await gruposApi.buscar(atual.id)
    categorias.value = await categoriasApi.listar()
    const vinculadas = new Set(grupo?.categorias.map((categoria) => categoria.id))
    formulario.nome = grupo?.nome ?? ''
    formulario.categoriaIds = categorias.value
      .filter((categoria) => vinculadas.has(categoria.id))
      .map((categoria) => categoria.id)
    formularioPronto.value = true
  } catch (falha) {
    erroModal.value = await mensagemErro(falha)
  } finally {
    carregandoFormulario.value = false
  }
  await nextTick()
  nomeInput.value?.focus()
}

async function salvar() {
  const atual = janela.value
  if (atual?.modo !== 'formulario' || !formularioPronto.value || gravando.value) return
  const nome = formulario.nome.trim()
  if (!nome) {
    erroModal.value = t('grupos.formulario.nomeObrigatorio')
    nomeInput.value?.focus()
    return
  }
  erroModal.value = ''
  gravando.value = true
  const dados = { nome, categoriaIds: [...formulario.categoriaIds] }
  try {
    const salvo =
      atual.id === null ? await gruposApi.criar(dados) : await gruposApi.atualizar(atual.id, dados)
    grupos.value = [...grupos.value.filter((grupo) => grupo.id !== salvo.id), salvo]
    sucesso.value = t(atual.id === null ? 'grupos.sucesso.criado' : 'grupos.sucesso.atualizado')
    fecharJanela()
  } catch (falha) {
    erroModal.value = await mensagemErro(falha)
  } finally {
    gravando.value = false
  }
}

async function excluir() {
  const atual = janela.value
  if (atual?.modo !== 'excluir' || gravando.value) return
  erroModal.value = ''
  gravando.value = true
  try {
    await gruposApi.excluir(atual.grupo.id)
    grupos.value = grupos.value.filter((grupo) => grupo.id !== atual.grupo.id)
    sucesso.value = t('grupos.sucesso.excluido')
    fecharJanela()
    await nextTick()
    tituloLista.value?.focus()
  } catch (falha) {
    erroModal.value = await mensagemErro(falha)
  } finally {
    gravando.value = false
  }
}

onMounted(carregar)
</script>

<template>
  <main class="page">
    <div class="page-heading">
      <div>
        <h1>{{ t('grupos.titulo') }}</h1>
        <p class="subtitle">{{ t('grupos.subtitulo') }}</p>
      </div>
      <button
        class="button primary"
        type="button"
        aria-haspopup="dialog"
        :disabled="carregando || !!erro"
        @click="abrirJanela({ modo: 'formulario', id: null })"
      >
        <span aria-hidden="true">＋</span> {{ t('grupos.novo') }}
      </button>
    </div>

    <p v-if="sucesso" class="notice success" role="status">{{ sucesso }}</p>
    <section class="panel" aria-labelledby="titulo-grupos" :aria-busy="carregando">
      <div class="panel-heading">
        <div class="section-title">
          <h2 id="titulo-grupos" ref="tituloLista" tabindex="-1">{{ t('grupos.lista') }}</h2>
          <span v-if="!carregando && !erro" class="count">{{ n(grupos.length) }}</span>
        </div>
      </div>
      <div v-if="carregando" class="empty-state" role="status">{{ t('grupos.carregando') }}</div>
      <div v-else-if="erro" class="category-form">
        <p class="notice error" role="alert">{{ erro }}</p>
        <button class="button secondary" type="button" @click="carregar">
          {{ t('grupos.tentarNovamente') }}
        </button>
      </div>
      <div v-else-if="!grupos.length" class="empty-state">
        <h3>{{ t('grupos.listaVazia') }}</h3>
      </div>
      <ul v-else class="category-list">
        <li v-for="grupo in gruposOrdenados" :key="grupo.id" class="category-item">
          <div class="category-row">
            <div class="category-content">
              <h3>{{ grupo.nome }}</h3>
              <ul v-if="grupo.categorias.length" class="vinculos">
                <li
                  v-for="categoria in grupo.categorias"
                  :key="categoria.id"
                  class="badge"
                  :class="{ inactive: !categoria.ativa }"
                >
                  {{ nomeCategoria(categoria) }}
                </li>
              </ul>
              <p v-else>{{ t('grupos.semCategorias') }}</p>
            </div>
            <div class="row-actions">
              <button
                class="text-button"
                type="button"
                aria-haspopup="dialog"
                :aria-label="t('grupos.editarNome', { nome: grupo.nome })"
                @click="abrirJanela({ modo: 'formulario', id: grupo.id })"
              >
                {{ t('comum.editar') }}
              </button>
              <button
                class="text-button danger-text"
                type="button"
                aria-haspopup="dialog"
                :aria-label="t('grupos.excluirNome', { nome: grupo.nome })"
                @click="abrirJanela({ modo: 'excluir', grupo })"
              >
                {{ t('comum.excluir') }}
              </button>
            </div>
          </div>
        </li>
      </ul>
    </section>

    <AppModal
      v-if="janela?.modo === 'formulario'"
      :titulo="t(janela.id === null ? 'grupos.novo' : 'grupos.editar')"
      :ocupado="carregandoFormulario || gravando"
      @fechar="fecharJanela"
    >
      <div v-if="carregandoFormulario" class="empty-state" role="status">
        {{ t('grupos.formulario.carregando') }}
      </div>
      <div v-else class="category-form">
        <p v-if="erroModal" class="notice error" role="alert">{{ erroModal }}</p>
        <form v-if="formularioPronto" novalidate :aria-busy="gravando" @submit.prevent="salvar">
          <div class="field">
            <label :for="nomeId">{{ t('grupos.formulario.nome') }}</label>
            <input
              :id="nomeId"
              ref="nomeInput"
              v-model="formulario.nome"
              name="nome"
              :placeholder="t('grupos.formulario.nomeExemplo')"
              maxlength="100"
              :disabled="gravando"
              required
            />
          </div>
          <fieldset v-if="categorias.length" class="categorias-opcoes" :disabled="gravando">
            <legend>{{ t('grupos.formulario.categorias') }}</legend>
            <div class="categorias-grade">
              <label
                v-for="categoria in categoriasOrdenadas"
                :key="categoria.id"
                class="categoria-opcao"
              >
                <input
                  v-model="formulario.categoriaIds"
                  name="categoriaIds"
                  type="checkbox"
                  :value="categoria.id"
                />
                <span>{{ nomeCategoria(categoria) }}</span>
              </label>
            </div>
          </fieldset>
          <p v-else class="form-hint sem-categorias">
            {{ t('grupos.formulario.semCategorias') }}
            <RouterLink to="/categorias">{{ t('grupos.formulario.abrirCategorias') }}</RouterLink>
          </p>
          <div class="form-actions">
            <button type="submit" class="button primary" :disabled="gravando">
              {{
                t(
                  gravando
                    ? 'comum.salvando'
                    : janela.id === null
                      ? 'grupos.formulario.cadastrar'
                      : 'comum.salvarAlteracoes',
                )
              }}
            </button>
            <button
              type="button"
              class="button secondary"
              :disabled="gravando"
              @click="fecharJanela"
            >
              {{ t('comum.cancelar') }}
            </button>
          </div>
        </form>
        <button v-else type="button" class="button secondary" @click="carregarFormulario">
          {{ t('grupos.tentarNovamente') }}
        </button>
      </div>
    </AppModal>

    <AppModal
      v-else-if="janela?.modo === 'excluir'"
      :titulo="t('grupos.exclusao.titulo')"
      :ocupado="gravando"
      @fechar="fecharJanela"
    >
      <div class="category-form">
        <p v-if="erroModal" class="notice error" role="alert">{{ erroModal }}</p>
        <p class="form-hint">{{ t('grupos.exclusao.aviso', { nome: janela.grupo.nome }) }}</p>
        <div class="form-actions">
          <button type="button" class="button secondary" :disabled="gravando" @click="fecharJanela">
            {{ t('comum.cancelar') }}
          </button>
          <button type="button" class="button danger" :disabled="gravando" @click="excluir">
            {{ t(gravando ? 'grupos.exclusao.excluindo' : 'grupos.exclusao.confirmar') }}
          </button>
        </div>
      </div>
    </AppModal>
  </main>
</template>

<style scoped>
.vinculos {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
}

.vinculos li {
  max-width: 100%;
}

.categorias-opcoes {
  min-width: 0;
  margin: 0 0 24px;
  padding: 0;
  border: 0;
}

.categorias-opcoes legend {
  padding: 0;
  margin-bottom: 9px;
  font-size: 13px;
  font-weight: 650;
}

.categorias-grade {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(190px, 100%), 1fr));
  gap: 6px 10px;
}

.categoria-opcao {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding: 6px 10px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  font-size: 14px;
  overflow-wrap: anywhere;
  cursor: pointer;
}

.categoria-opcao:hover,
.categoria-opcao:has(:checked) {
  background: var(--cor-superficie-hover);
}

.categoria-opcao input {
  flex: none;
  width: 16px;
  height: 16px;
  margin: 0;
  accent-color: var(--cor-link);
}

.sem-categorias a {
  display: block;
  color: var(--cor-link);
}
</style>
