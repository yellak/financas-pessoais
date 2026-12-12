<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { ConsumoOrcamento } from '../services/orcamentos'
import { formatarDecimalExato, formatarReais } from '../valores'

defineProps<{ itens: ConsumoOrcamento[] }>()
const { t, locale } = useI18n()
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
      <div class="acompanhamento-linha">
        <div class="classificacao">
          <strong>{{ item.classificacao.nome }}</strong>
          <span>{{ t(`dashboard.orcamento.tipos.${item.classificacao.tipo}`) }}</span>
        </div>
        <dl class="valores-acompanhamento">
          <div>
            <dt>{{ t('dashboard.orcamento.realizado') }}</dt>
            <dd>{{ formatarReais(item.realizado, formatoReais) }}</dd>
          </div>
          <div>
            <dt>{{ t('dashboard.orcamento.previsto') }}</dt>
            <dd>{{ formatarReais(item.previsto, formatoReais) }}</dd>
          </div>
          <div>
            <dt>{{ t('dashboard.orcamento.uso') }}</dt>
            <dd class="uso-orcamento">
              {{
                item.percentualUtilizado === null
                  ? t('dashboard.orcamento.semLimite')
                  : formatarDecimalExato(item.percentualUtilizado, formatoPercentual)
              }}
              <span v-if="item.excedido">{{ t('dashboard.orcamento.excedido') }}</span>
            </dd>
          </div>
        </dl>
      </div>
      <div class="trilho" aria-hidden="true">
        <span :style="{ width: largura(item) }" />
      </div>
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
  padding: 12px 14px;
  border: 1px solid var(--cor-borda);
  border-radius: 8px;
  overflow-wrap: anywhere;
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

.classificacao span,
.valores-acompanhamento dt,
.uso-orcamento span {
  display: block;
  color: var(--cor-texto-secundario);
  font-size: 12px;
}

.classificacao span {
  margin-top: 4px;
}

.valores-acompanhamento {
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: 0;
}

.valores-acompanhamento dd {
  margin: 4px 0 0;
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

.excedido .uso-orcamento span {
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
