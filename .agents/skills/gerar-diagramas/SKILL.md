---
name: gerar-diagramas
description: Cria ou atualiza diagramas editáveis em .drawio para o aplicativo Finanças pessoais, incluindo mockups de tela, fluxos, UML, modelos de banco e diagramas de API solicitados para o diagrams.net.
---

# Gerar diagramas

Salve a entrega em `diagramas/<nome-da-funcionalidade>.drawio` na raiz do repositório, usando nomes de arquivo em minúsculas separados por hífens. Entregue o arquivo nativo para abrir diretamente no [diagrams.net](https://app.diagrams.net/). O próprio editor serve para visualizar e editar o diagrama.

## Montar o conteúdo

1. Consulte [Previsão de Gastos](../../../diagramas/previsao-de-gastos.drawio) como exemplo de composição. O arquivo reúne um mockup na aba “Previsão de Gastos” e o modelo de dados e as rotas na aba “UML · Banco e API”. Use o exemplo como referência visual. Confira os dados técnicos no código atual.
2. Para mockups, use a tela correspondente em `frontend/src/`, as cores de `frontend/src/assets/theme.css` e os rótulos de `frontend/src/i18n/locales/pt-BR.json` como referência. Represente controles, estados e ações relevantes ao pedido com formas e textos editáveis e dados fictícios.
3. Para o banco, confira `backend/src/main/resources/db/migration/` e represente as tabelas, chaves, relacionamentos e cardinalidades pertinentes. Para a API, confira os controllers e DTOs em `backend/src/main/java/br/com/financas/backend/` e indique os métodos e caminhos relevantes. Identifique telas, regras ou estruturas futuras como propostas.
4. Dê nomes claros em português às abas. Use abas distintas quando o pedido combinar vistas como tela, fluxo ou modelo de dados. Ao atualizar um arquivo, preserve as páginas fora do escopo e seus vínculos.

## Gravar e validar o .drawio

- Gere XML UTF-8 sem compactação. Use `<mxfile>` como raiz e um `<diagram id="..." name="...">` por aba, contendo `<mxGraphModel><root>…</root></mxGraphModel>`. Em páginas novas, inclua uma célula raiz com ID `0` e uma camada padrão com ID `1` e `parent="0"`.
- Represente formas e conectores com células nativas `mxCell` e sua `mxGeometry`. Mantenha textos, formas e conectores selecionáveis no editor. Escape caracteres especiais nos atributos XML.
- Antes de entregar, analise o arquivo com um parser XML. Confira a estrutura das abas, os IDs únicos por aba, as referências `parent`, `source` e `target` e os destinos de links internos quando existirem. Confira se formas e textos cabem sem cortes ou sobreposições acidentais. Quando houver acesso ao editor, abra o arquivo pelo dispositivo e confira as abas e a edição dos elementos.
- Informe o caminho do arquivo em `diagramas/` e o que foi validado.

[Referência oficial do formato .drawio](https://www.drawio.com/docs/reference/file-format/)
