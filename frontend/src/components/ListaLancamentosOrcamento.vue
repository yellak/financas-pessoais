<script setup lang="ts">
import { computed, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { nomeClassificacao } from '../classificacaoOrcamentaria'
import { formatarReais, paraCampoDecimal } from '../orcamento'
import type { OrcamentoDespesa, OrcamentoEntrada } from '../services/orcamentos'

const props = defineProps<{
  tipo: 'entrada' | 'despesa'
  itens: (OrcamentoEntrada | OrcamentoDespesa)[]
  ocupado: boolean
}>()
const emit = defineEmits<{
  novo: []
  editar: [item: OrcamentoEntrada | OrcamentoDespesa]
  excluir: [item: OrcamentoEntrada | OrcamentoDespesa]
}>()
const { t, locale } = useI18n()
const titulo = useId()
const secao = computed(() =>
  props.tipo === 'entrada' ? 'orcamentos.entradas' : 'orcamentos.despesas',
)
const formatoReais = computed(
  () => new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'BRL' }),
)
</script>

<template>
  <section class="panel" :aria-labelledby="titulo">
    <div class="panel-heading">
      <h2 :id="titulo">{{ t(secao + '.titulo') }}</h2>
      <div class="acoes-painel">
        <button
          class="button"
          :class="tipo === 'despesa' ? 'primary' : 'secondary'"
          type="button"
          aria-haspopup="dialog"
          :disabled="ocupado"
          @click="emit('novo')"
        >
          <span aria-hidden="true">+</span> {{ t(secao + '.nova') }}
        </button>
        <slot name="acoes" />
      </div>
    </div>
    <p v-if="!itens.length" class="empty-state">{{ t(secao + '.vazia') }}</p>
    <table
      v-else
      class="lancamentos"
      :class="{ despesas: tipo === 'despesa' }"
      role="table"
      :aria-labelledby="titulo"
    >
      <thead role="rowgroup">
        <tr role="row">
          <th scope="col" role="columnheader">
            {{
              t(tipo === 'entrada' ? 'orcamentos.categoria' : 'classificacaoOrcamentaria.titulo')
            }}
          </th>
          <th v-if="tipo === 'despesa'" scope="col" role="columnheader" class="tipo">
            {{ t('orcamentos.tipo') }}
          </th>
          <th scope="col" role="columnheader" class="valor">{{ t('orcamentos.valor') }}</th>
          <th scope="col" role="columnheader" class="acoes">{{ t('orcamentos.acoes') }}</th>
        </tr>
      </thead>
      <tbody role="rowgroup">
        <tr v-for="item in itens" :key="item.id" role="row">
          <th scope="row" role="rowheader">{{ nomeClassificacao(item) }}</th>
          <td v-if="'tipo' in item" role="cell" class="tipo">
            {{ t('orcamentos.tipos.' + item.tipo) }}
            <small v-if="item.tipo === 'PARCELA'">
              {{
                item.percentual === null
                  ? t('orcamentos.despesas.percentualIndisponivel')
                  : t('orcamentos.despesas.percentualDasEntradas', {
                      percentual: paraCampoDecimal(item.percentual),
                    })
              }}
            </small>
            <small
              v-else-if="item.itens?.length === 1 && item.itens[0]?.comentario"
              class="comentario-item"
              :title="item.itens[0].comentario"
            >
              {{ item.itens[0].comentario }}
            </small>
            <small v-else-if="item.itens">
              {{
                t(
                  'orcamentos.despesas.quantidadeItens',
                  { quantidade: item.itens.length },
                  item.itens.length,
                )
              }}
            </small>
          </td>
          <td role="cell" class="valor">{{ formatarReais(item.valor, formatoReais) }}</td>
          <td role="cell" class="acoes">
            <div class="row-actions">
              <button
                class="text-button"
                type="button"
                aria-haspopup="dialog"
                :aria-label="t(secao + '.editarNome', { nome: nomeClassificacao(item) })"
                :disabled="ocupado"
                @click="emit('editar', item)"
              >
                {{ t('comum.editar') }}
              </button>
              <button
                class="text-button danger-text"
                type="button"
                aria-haspopup="dialog"
                :aria-label="t(secao + '.excluirNome', { nome: nomeClassificacao(item) })"
                :disabled="ocupado"
                @click="emit('excluir', item)"
              >
                {{ t('comum.excluir') }}
              </button>
            </div>
          </td>
        </tr>
      </tbody>
    </table>
  </section>
</template>

<style scoped>
.panel-heading {
  flex-wrap: wrap;
}

.acoes-painel {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.lancamentos {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 14px;
  overflow-wrap: anywhere;
}

.lancamentos thead {
  color: var(--cor-texto-secundario);
  background: var(--cor-fundo);
  font-size: 13px;
}

.lancamentos th,
.lancamentos td {
  padding: 8px;
  text-align: left;
}

.lancamentos thead th {
  padding-block: 12px;
}

.lancamentos tr > :first-child {
  padding-left: 18px;
}

.lancamentos tr > :last-child {
  padding-right: 18px;
}

.lancamentos tbody tr {
  border-top: 1px solid var(--cor-divisor);
}

.lancamentos .valor {
  text-align: right;
}

.lancamentos thead .valor {
  width: 30%;
}

.lancamentos.despesas thead .valor {
  width: 22%;
}

.lancamentos .acoes {
  text-align: right;
}

.lancamentos thead .acoes {
  width: 122px;
}

.lancamentos thead .tipo {
  width: 27%;
}

.tipo small {
  display: block;
  margin-top: 4px;
  color: var(--cor-texto-secundario);
  font-size: 12px;
}

.comentario-item {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-actions {
  justify-content: flex-end;
  gap: 0 4px;
}

.row-actions .text-button {
  padding-inline: 2px;
}

.empty-state {
  margin: 0;
  padding-block: 36px;
}

@media (max-width: 620px) {
  .lancamentos,
  .lancamentos tbody {
    display: block;
  }

  .lancamentos thead {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }

  .lancamentos tbody tr {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    align-items: baseline;
    gap: 6px 12px;
    padding: 14px 18px 8px;
  }

  .lancamentos tbody tr:first-child {
    border-top: 0;
  }

  .lancamentos tbody tr > *,
  .lancamentos tbody tr > :first-child,
  .lancamentos tbody tr > :last-child {
    padding: 0;
  }

  .lancamentos .valor {
    grid-column: 2;
    grid-row: 1;
  }

  .lancamentos .tipo,
  .lancamentos .acoes {
    grid-column: 1 / -1;
  }

  .row-actions {
    justify-content: flex-start;
    gap: 8px;
  }

  .row-actions .text-button {
    padding-inline: 8px;
  }
}
</style>
