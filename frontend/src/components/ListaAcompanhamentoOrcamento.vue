<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import TransacoesAcompanhamentoOrcamento from './TransacoesAcompanhamentoOrcamento.vue'
import type { ConsumoOrcamento } from '../services/orcamentos'
import { formatarDecimalExato, formatarReais } from '../valores'

const props = defineProps<{ itens: ConsumoOrcamento[]; orcamentoId?: number }>()
const { t, locale } = useI18n()
const listaId = useId()
const selecionado = ref<ConsumoOrcamento | null>(null)
const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
const formatoPercentual = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'unit',
      unit: 'percent',
      unitDisplay: 'narrow',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }),
)

function alternarTransacoes(item: ConsumoOrcamento) {
  if (props.orcamentoId === undefined) return
  selecionado.value = selecionado.value === item ? null : item
}

function largura(item: ConsumoOrcamento) {
  const percentual =
    item.percentualUtilizado === null
      ? item.excedido
        ? 100
        : 0
      : Math.min(100, Number(item.percentualUtilizado))
  return `${percentual}%`
}
</script>

<template>
  <ul class="acompanhamento-lista" role="list">
    <li
      v-for="item in itens"
      :key="`${item.classificacao.tipo}-${item.classificacao.id}`"
      :class="{ excedido: item.excedido }"
    >
      <component
        :is="orcamentoId === undefined ? 'div' : 'button'"
        class="acompanhamento-resumo"
        :type="orcamentoId === undefined ? undefined : 'button'"
        :aria-expanded="orcamentoId === undefined ? undefined : selecionado === item"
        :aria-controls="selecionado === item ? `${listaId}-transacoes` : undefined"
        @click="alternarTransacoes(item)"
      >
        <span class="acompanhamento-linha">
          <span class="classificacao">
            <strong>{{ item.classificacao.nome }}</strong>
            <span class="rotulo">{{
              t(`dashboard.orcamento.tipos.${item.classificacao.tipo}`)
            }}</span>
          </span>
          <span class="valores-acompanhamento">
            <span>
              <span class="rotulo">{{ t('dashboard.orcamento.realizado') }}</span>
              <span class="valor">{{ formatarReais(item.realizado, formatoReais) }}</span>
            </span>
            <span>
              <span class="rotulo">{{ t('dashboard.orcamento.previsto') }}</span>
              <span class="valor">{{ formatarReais(item.previsto, formatoReais) }}</span>
            </span>
            <span>
              <span class="rotulo">{{ t('dashboard.orcamento.uso') }}</span>
              <span class="valor">
                {{
                  item.percentualUtilizado === null
                    ? t('dashboard.orcamento.semLimite')
                    : formatarDecimalExato(item.percentualUtilizado, formatoPercentual)
                }}
              </span>
              <span v-if="item.excedido" class="rotulo aviso">
                {{ t('dashboard.orcamento.excedido') }}
              </span>
            </span>
          </span>
        </span>
        <span class="trilho" aria-hidden="true">
          <span :style="{ width: largura(item) }" />
        </span>
        <span v-if="orcamentoId !== undefined" class="indicador" aria-hidden="true" />
      </component>
      <TransacoesAcompanhamentoOrcamento
        v-if="orcamentoId !== undefined && selecionado === item"
        :id="`${listaId}-transacoes`"
        :orcamento-id="orcamentoId"
        :classificacao="item.classificacao"
      />
    </li>
  </ul>
</template>

<style scoped>
.acompanhamento-lista {
  display: grid;
  gap: 14px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 14px;
}

.acompanhamento-lista > li {
  min-width: 0;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  overflow-wrap: anywhere;
}

.acompanhamento-resumo {
  display: block;
  padding: 12px 14px;
  border-radius: inherit;
}

button.acompanhamento-resumo {
  position: relative;
  width: 100%;
  padding-inline-end: 34px;
  border: 0;
  background: transparent;
  color: inherit;
  font: inherit;
  text-align: start;
}

button.acompanhamento-resumo:hover,
button.acompanhamento-resumo[aria-expanded='true'] {
  background: var(--cor-superficie-hover);
}

button.acompanhamento-resumo:hover .trilho,
button.acompanhamento-resumo[aria-expanded='true'] .trilho {
  background: var(--cor-borda);
}

.indicador {
  position: absolute;
  inset-block-start: 17px;
  inset-inline-end: 16px;
  width: 8px;
  height: 8px;
  border-inline-end: 2px solid currentColor;
  border-block-end: 2px solid currentColor;
  color: var(--cor-texto-secundario);
  transform: rotate(45deg);
}

[aria-expanded='true'] .indicador {
  transform: rotate(225deg);
}

.acompanhamento-linha,
.valores-acompanhamento {
  display: grid;
  gap: 12px;
}

.acompanhamento-linha {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.65fr);
  align-items: start;
}

.rotulo {
  display: block;
  color: var(--cor-texto-secundario);
  font-size: 12px;
}

.classificacao .rotulo {
  margin-top: 4px;
}

.valores-acompanhamento {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 0;
}

.valor {
  display: block;
  margin-top: 4px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.trilho,
.trilho span {
  display: block;
  height: 6px;
  border-radius: 6px;
}

.trilho {
  margin-top: 10px;
  background: var(--cor-superficie-hover);
}

.trilho span {
  background: var(--cor-destaque);
}

.excedido .trilho span {
  background: var(--cor-valor-negativo);
}

.excedido .aviso {
  margin-top: 2px;
  color: var(--cor-valor-negativo);
}

@media (max-width: 640px) {
  .acompanhamento-linha {
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
  }
}
</style>
