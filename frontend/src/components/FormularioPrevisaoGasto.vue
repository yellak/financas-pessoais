<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { RouterLink, useRouter } from 'vue-router'
import { categoriasApi, type Categoria } from '../services/categorias'
import { gruposApi, type GrupoOrcamentario } from '../services/grupos'
import { ErroApi } from '../services/http'
import { previsoesApi } from '../services/previsoes'
import AppModal from './AppModal.vue'

const props = defineProps<{ id: number | null }>()
const emit = defineEmits<{ fechar: []; salvo: [atualizado: boolean] }>()
const { t } = useI18n()
const router = useRouter()
const campoId = useId()
const campoDescricao = ref<HTMLTextAreaElement | null>(null)
const campoClassificacao = ref<HTMLSelectElement | null>(null)
const campoValor = ref<HTMLInputElement | null>(null)
const categorias = ref<Categoria[]>([])
const grupos = ref<GrupoOrcamentario[]>([])
const formulario = reactive({ descricao: '', classificacao: '', valor: '' })
const carregando = ref(true)
const carregado = ref(false)
const salvando = ref(false)
const erro = ref('')

const opcoes = computed(() =>
  [
    {
      tipo: 'categorias',
      rotulo: t('previsoes.formulario.categorias'),
      itens: categorias.value.map((categoria) => ({
        chave: `categoria:${categoria.id}`,
        nome: categoria.ativa
          ? categoria.nome
          : t('previsoes.formulario.categoriaInativa', { nome: categoria.nome }),
        vinculo: { categoriaId: categoria.id },
      })),
    },
    {
      tipo: 'grupos',
      rotulo: t('previsoes.formulario.grupos'),
      itens: grupos.value.map((grupo) => ({
        chave: `grupo:${grupo.id}`,
        nome: grupo.nome,
        vinculo: { grupoOrcamentarioId: grupo.id },
      })),
    },
  ].filter((secao) => secao.itens.length),
)

async function tratarErro(falha: unknown) {
  if (falha instanceof ErroApi && falha.status === 401) {
    await router.replace({ name: 'login', query: { sessao: 'expirada' } })
    return
  }
  erro.value = falha instanceof Error ? falha.message : t('erros.inesperado')
}

async function carregar() {
  carregando.value = true
  erro.value = ''
  try {
    const [categoriasAtuais, gruposAtuais, previsao] = await Promise.all([
      categoriasApi.listar(),
      gruposApi.listar(),
      props.id === null ? null : previsoesApi.buscar(props.id),
    ])
    categorias.value = categoriasAtuais
    grupos.value = gruposAtuais
    if (previsao) {
      formulario.descricao = previsao.descricao
      formulario.classificacao =
        previsao.grupoOrcamentarioId != null
          ? `grupo:${previsao.grupoOrcamentarioId}`
          : `categoria:${previsao.categoriaId}`
      formulario.valor = previsao.valorEstimado.replace('.', ',')
    }
    carregado.value = true
  } catch (falha) {
    await tratarErro(falha)
  } finally {
    carregando.value = false
  }
  await nextTick()
  campoDescricao.value?.focus()
}

function informarCampo(chave: string, campo: HTMLElement | null) {
  erro.value = t(chave)
  campo?.focus()
}

async function salvar() {
  if (!carregado.value || salvando.value) return
  const descricao = formulario.descricao.trim()
  const opcao = opcoes.value
    .map((secao) => secao.itens)
    .flat()
    .find((item) => item.chave === formulario.classificacao)
  const valorEstimado = formulario.valor.trim().replace(',', '.')
  if (!descricao)
    return informarCampo('previsoes.formulario.descricaoObrigatoria', campoDescricao.value)
  if (!opcao)
    return informarCampo('previsoes.formulario.classificacaoObrigatoria', campoClassificacao.value)
  if (!/^\d{1,17}(?:\.\d{1,2})?$/.test(valorEstimado))
    return informarCampo('previsoes.formulario.valorInvalido', campoValor.value)

  erro.value = ''
  salvando.value = true
  const dados = { descricao, ...opcao.vinculo, valorEstimado }
  try {
    if (props.id === null) await previsoesApi.criar(dados)
    else await previsoesApi.atualizar(props.id, dados)
  } catch (falha) {
    await tratarErro(falha)
    return
  } finally {
    salvando.value = false
  }
  emit('salvo', props.id !== null)
}

onMounted(carregar)
</script>

<template>
  <AppModal
    :titulo="t(id === null ? 'previsoes.novoGasto' : 'previsoes.editarGasto')"
    :ocupado="carregando || salvando"
    @fechar="emit('fechar')"
  >
    <div v-if="carregando" class="empty-state" role="status">
      {{ t('previsoes.formulario.carregando') }}
    </div>
    <div v-else class="editor">
      <p v-if="erro" class="notice error" role="alert">{{ erro }}</p>
      <form
        v-if="carregado && opcoes.length"
        novalidate
        :aria-busy="salvando"
        @submit.prevent="salvar"
      >
        <div class="field">
          <label :for="`${campoId}-descricao`">{{ t('previsoes.tipoGasto') }}</label>
          <textarea
            :id="`${campoId}-descricao`"
            ref="campoDescricao"
            v-model="formulario.descricao"
            :placeholder="t('previsoes.formulario.tipoExemplo')"
            name="descricao"
            rows="3"
            maxlength="500"
            :disabled="salvando"
            required
          />
        </div>
        <div class="campos">
          <div class="field">
            <label :for="`${campoId}-classificacao`">{{ t('previsoes.classificacao') }}</label>
            <select
              :id="`${campoId}-classificacao`"
              ref="campoClassificacao"
              v-model="formulario.classificacao"
              name="classificacao"
              :disabled="salvando"
              required
            >
              <option value="" disabled>
                {{ t('previsoes.formulario.selecionarClassificacao') }}
              </option>
              <optgroup v-for="secao in opcoes" :key="secao.tipo" :label="secao.rotulo">
                <option v-for="item in secao.itens" :key="item.chave" :value="item.chave">
                  {{ item.nome }}
                </option>
              </optgroup>
            </select>
          </div>
          <div class="field">
            <label :for="`${campoId}-valor`">{{ t('previsoes.valor') }}</label>
            <input
              :id="`${campoId}-valor`"
              ref="campoValor"
              v-model="formulario.valor"
              name="valorEstimado"
              type="text"
              inputmode="decimal"
              autocomplete="off"
              :placeholder="t('previsoes.formulario.valorExemplo')"
              :aria-describedby="`${campoId}-valor-ajuda`"
              :disabled="salvando"
              required
            />
            <small :id="`${campoId}-valor-ajuda`" class="field-hint">
              {{ t('previsoes.formulario.valorAjuda') }}
            </small>
          </div>
        </div>
        <div class="form-actions">
          <button type="submit" class="button primary" :disabled="salvando">
            {{
              t(
                salvando
                  ? 'comum.salvando'
                  : id === null
                    ? 'previsoes.formulario.cadastrar'
                    : 'comum.salvarAlteracoes',
              )
            }}
          </button>
          <button
            type="button"
            class="button secondary"
            :disabled="salvando"
            @click="emit('fechar')"
          >
            {{ t('comum.cancelar') }}
          </button>
        </div>
      </form>
      <template v-else-if="carregado">
        <p class="form-hint">{{ t('previsoes.formulario.semClassificacoes') }}</p>
        <div class="form-actions">
          <RouterLink class="button primary" to="/categorias">
            {{ t('previsoes.formulario.abrirCategorias') }}
          </RouterLink>
          <RouterLink class="button secondary" to="/grupos-orcamentarios">
            {{ t('previsoes.formulario.abrirGrupos') }}
          </RouterLink>
        </div>
      </template>
      <button v-else class="button secondary" type="button" @click="carregar">
        {{ t('previsoes.tentarNovamente') }}
      </button>
    </div>
  </AppModal>
</template>

<style scoped>
.editor {
  padding: 24px;
}

.campos {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.field-hint {
  color: var(--cor-texto-secundario);
  font-size: 13px;
}

@media (max-width: 520px) {
  .editor {
    padding: 20px 18px;
  }

  .campos {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
