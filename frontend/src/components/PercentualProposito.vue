<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { calcularPercentualProposito } from '../capitalReservado'
import { formatarDecimalExato } from '../valores'

const props = defineProps<{ valorReservado: string | null; valorEstimado: string | null }>()
const { t, locale } = useI18n()

const formato = computed(
  () =>
    new Intl.NumberFormat(locale.value, {
      style: 'unit',
      unit: 'percent',
      unitDisplay: 'narrow',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }),
)
const progresso = computed(() => {
  if (props.valorReservado === null || props.valorEstimado === null) return null
  const centesimos = calcularPercentualProposito(props.valorReservado, props.valorEstimado)
  if (centesimos === null) return null

  const negativo = centesimos < 0n
  const magnitude = negativo ? -centesimos : centesimos
  const fracao = (magnitude % 100n).toString().padStart(2, '0')
  const decimal = `${negativo ? '-' : ''}${magnitude / 100n}.${fracao}`
  const intensidade =
    Number(centesimos < 0n ? 0n : centesimos > 10_000n ? 10_000n : centesimos) / 100
  return {
    percentual: formatarDecimalExato(decimal, formato.value),
    intensidade,
  }
})
</script>

<template>
  <span
    v-if="progresso"
    class="percentual-proposito"
    :class="{ escuro: progresso.intensidade >= 77 }"
    :style="{ '--intensidade-progresso': `${progresso.intensidade}%` }"
  >
    {{ t('capitalReservado.proposito.percentualDaMeta', { percentual: progresso.percentual }) }}
  </span>
</template>

<style scoped>
.percentual-proposito {
  --fundo-progresso-alternativo: var(--cor-fundo-progresso-claro);
  display: inline-block;
  justify-self: start;
  max-width: 100%;
  padding: 3px 8px;
  border-radius: 6px;
  background-color: var(--fundo-progresso-alternativo);
  background-color: color-mix(
    in srgb,
    var(--cor-fundo-progresso-claro),
    var(--cor-fundo-progresso-escuro) var(--intensidade-progresso)
  );
  color: var(--cor-texto-progresso-sobre-claro);
  font-size: 13px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}

.percentual-proposito.escuro {
  --fundo-progresso-alternativo: var(--cor-fundo-progresso-escuro);
  color: var(--cor-texto-progresso-sobre-escuro);
}
</style>
