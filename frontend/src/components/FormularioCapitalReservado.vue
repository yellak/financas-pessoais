<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import {
  erroCapitalReservado,
  normalizarValorReserva,
  type RegistroCapital,
} from '../capitalReservado'
import {
  capitalReservadoApi,
  locaisReserva,
  type LocalReserva,
  type PropositoReserva,
} from '../services/capitalReservado'
import { paraCampoDecimal } from '../valores'
import AppModal from './AppModal.vue'
import PercentualProposito from './PercentualProposito.vue'

const props = defineProps<{
  registro: RegistroCapital
  somenteLeitura: boolean
  propositos: PropositoReserva[]
}>()
const emit = defineEmits<{ fechar: []; salvo: [mensagem: string] }>()
const { t } = useI18n()
const router = useRouter()

const proposito = props.registro.tipo === 'proposito' ? props.registro.item : null
const reserva = props.registro.tipo === 'reserva' ? props.registro.item : null
const nome = ref(proposito?.nome ?? '')
const local = ref<LocalReserva>(proposito?.localReserva ?? locaisReserva[0])
const propositoId = ref<number | ''>(reserva?.propositoId ?? '')
const valorEstimado = ref(paraCampoDecimal(proposito?.valorEstimado ?? null))
const valorReservado = ref(paraCampoDecimal(props.registro.item?.valorReservado ?? null))
const erro = ref('')
const salvando = ref(false)
const editando = computed(() => props.registro.item !== null)
const estimado = computed(() => normalizarValorReserva(valorEstimado.value))
const saldo = computed(() => {
  if (proposito) return proposito.valorReservado
  return valorReservado.value.trim() ? normalizarValorReserva(valorReservado.value) : '0.00'
})
const titulo = computed(() => {
  const modo = props.somenteLeitura ? 'visualizar' : editando.value ? 'editar' : 'novo'
  return t(`capitalReservado.${props.registro.tipo}.${modo}`)
})

async function salvarProposito() {
  const descricao = nome.value.trim()
  if (!descricao) return t('capitalReservado.proposito.nomeObrigatorio')
  if ((estimado.value === null && valorEstimado.value.trim()) || estimado.value?.startsWith('-')) {
    return t('capitalReservado.proposito.estimadoInvalido')
  }
  const dados = { nome: descricao, localReserva: local.value, valorEstimado: estimado.value }
  if (proposito) {
    await capitalReservadoApi.atualizarProposito(proposito.id, dados)
  } else {
    const reservado = normalizarValorReserva(valorReservado.value)
    if (reservado === null && valorReservado.value.trim()) {
      return t('capitalReservado.valorInvalido')
    }
    await capitalReservadoApi.criarProposito({
      ...dados,
      ...(reservado === null ? {} : { valorReservado: reservado }),
    })
  }
}

async function salvarReserva() {
  const valor = normalizarValorReserva(valorReservado.value)
  if (propositoId.value === '') return t('capitalReservado.reserva.propositoObrigatorio')
  if (valor === null) return t('capitalReservado.valorInvalido')
  if (valor === '0.00') return t('capitalReservado.reserva.valorZero')
  const dados = { propositoId: propositoId.value, valorReservado: valor }
  if (reserva) await capitalReservadoApi.atualizarReserva(reserva.id, dados)
  else await capitalReservadoApi.criarReserva(dados)
}

async function salvar() {
  if (salvando.value || props.somenteLeitura) return
  erro.value = ''
  salvando.value = true
  try {
    const erroValidacao =
      props.registro.tipo === 'proposito' ? await salvarProposito() : await salvarReserva()
    if (erroValidacao) {
      erro.value = erroValidacao
      return
    }
    emit(
      'salvo',
      t(`capitalReservado.${props.registro.tipo}.${editando.value ? 'atualizado' : 'cadastrado'}`),
    )
  } catch (falha) {
    erro.value = await erroCapitalReservado(falha, router)
  } finally {
    salvando.value = false
  }
}
</script>

<template>
  <AppModal :titulo="titulo" :ocupado="salvando" @fechar="emit('fechar')">
    <form class="category-form" novalidate @submit.prevent="salvar">
      <p v-if="erro" class="notice error" role="alert">{{ erro }}</p>
      <fieldset class="campos" :disabled="salvando">
        <template v-if="registro.tipo === 'proposito'">
          <label class="field">
            {{ t('capitalReservado.proposito.nome') }}
            <input v-model="nome" :readonly="somenteLeitura" maxlength="100" required />
          </label>
          <label class="field">
            {{ t('capitalReservado.proposito.local') }}
            <select v-model="local" :disabled="somenteLeitura">
              <option v-for="opcao in locaisReserva" :key="opcao" :value="opcao">
                {{ t(`capitalReservado.locais.${opcao}`) }}
              </option>
            </select>
          </label>
          <label class="field">
            {{ t('capitalReservado.proposito.estimadoOpcional') }}
            <input v-model="valorEstimado" inputmode="decimal" :readonly="somenteLeitura" />
          </label>
        </template>
        <label v-else class="field">
          {{ t('capitalReservado.reserva.proposito') }}
          <select v-model="propositoId" :disabled="somenteLeitura" required>
            <option disabled value="">
              {{ t('capitalReservado.reserva.selecionarProposito') }}
            </option>
            <option v-for="item in propositos" :key="item.id" :value="item.id">
              {{
                t('capitalReservado.reserva.opcaoProposito', {
                  nome: item.nome,
                  local: t(`capitalReservado.locais.${item.localReserva}`),
                })
              }}
            </option>
          </select>
        </label>
        <label class="field">
          {{
            t(
              registro.tipo === 'proposito' && !editando
                ? 'capitalReservado.proposito.saldoInicial'
                : 'capitalReservado.valorReservado',
            )
          }}
          <input
            v-model="valorReservado"
            :placeholder="
              registro.tipo === 'proposito' && !editando ? t('capitalReservado.zero') : undefined
            "
            :readonly="somenteLeitura || (registro.tipo === 'proposito' && editando)"
            :required="registro.tipo === 'reserva'"
          />
        </label>
        <PercentualProposito
          v-if="registro.tipo === 'proposito'"
          :valor-estimado="estimado"
          :valor-reservado="saldo"
        />
        <p v-if="registro.tipo === 'proposito' && editando && !somenteLeitura" class="form-hint">
          {{ t('capitalReservado.proposito.alterarSaldo') }}
        </p>
      </fieldset>
      <div class="form-actions">
        <button type="button" class="button secondary" :disabled="salvando" @click="emit('fechar')">
          {{ t(somenteLeitura ? 'comum.fechar' : 'comum.cancelar') }}
        </button>
        <button v-if="!somenteLeitura" type="submit" class="button primary" :disabled="salvando">
          {{ t(salvando ? 'comum.salvando' : 'capitalReservado.salvar') }}
        </button>
      </div>
    </form>
  </AppModal>
</template>

<style scoped>
.campos {
  display: grid;
  gap: 18px;
  border: 0;
  margin: 0 0 20px;
  padding: 0;
  min-inline-size: 0;
}

.campos :is(.field, .form-hint) {
  margin: 0;
}

.campos .field {
  font-size: 13px;
  font-weight: 650;
}

.campos :is(input[readonly], select:disabled) {
  background: var(--cor-fundo);
  color: var(--cor-texto-secundario);
}

.campos input[readonly] {
  border-color: var(--cor-borda);
}
</style>
