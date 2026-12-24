# Finanças pessoais

CRUD de categorias e usuários em um monorepositório:

- `backend/`: Java 21, Spring Boot 4.1, Maven, Spring Data JPA, Spring Security e Flyway.
- `frontend/`: Vue 3, TypeScript, Vite e Vitest.
- `compose.yaml`: PostgreSQL 18 com volume persistente e healthcheck.

Cada conta tem seu próprio cadastro de categorias. Uma categoria como “Investimento” ou “Outros” pode ser utilizada tanto para receitas quanto para despesas.

## Pré-requisitos

- JDK 21 e `JAVA_HOME` apontando para ele.
- Node.js `^22.18.0` ou `>=24.12.0` e npm.
- Docker com Docker Compose e permissão para acessar o daemon.

O Maven Wrapper baixa o Maven; a primeira execução também precisa de internet para obter dependências. No Windows, use `mvnw.cmd` em vez de `./mvnw`.

Execute os comandos Maven dentro de `backend/`. O arquivo `backend/.mvn/maven.config` seleciona automaticamente `.mvn/settings.xml`, que usa o Maven Central por HTTPS. Assim, este projeto pessoal não depende dos espelhos corporativos configurados em `~/.m2/settings.xml`; a configuração global permanece intacta.

## Gerar a imagem de publicação

Na raiz do repositório, gere a imagem com o Docker.

```bash
docker build -t financas-pessoais .
```

O build compila o Vue e empacota o site no JAR do Spring Boot. O container atende o site e `/api` no mesmo endereço. O Spring entrega `index.html` com `Cache-Control: no-store` ao abrir diretamente as rotas do Vue, para que o navegador carregue a versão vigente após uma publicação. Ao adicionar uma rota web, atualize também `FrontendController`.

No Render, use um **Web Service** com runtime **Docker** e o `Dockerfile` da raiz. A aplicação lê `PORT` no ambiente e usa `8080` como padrão fora do Render. Configure a conexão com o PostgreSQL em `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` no ambiente do serviço. Use `SERVER_SERVLET_SESSION_COOKIE_SECURE=true` para o acesso por HTTPS. A imagem é construída sem carregar o `.env`. [Docker no Render](https://render.com/docs/docker)

## Configuração local

Na raiz, se ainda não houver `.env`:

```bash
cp .env.example .env
```

Edite `.env` e substitua `DB_PASSWORD` por uma senha local. Não sobrescreva um `.env` já configurado. Esse arquivo não é versionado; `.env.example` contém apenas valores de exemplo.

| Variável | Padrão | Uso |
| --- | --- | --- |
| `DB_HOST` | `localhost` | Host do banco usado pelo backend |
| `DB_PORT` | `5432` | Porta local do banco |
| `DB_NAME` | `financas` | Nome do banco |
| `DB_USER` | `financas` | Usuário do banco |
| `DB_PASSWORD` | obrigatório | Senha local, sem valor padrão no backend ou Compose |
| `PORT` | `8080` | Porta HTTP do backend, fornecida pelo Render na publicação |
| `LOG_FORMATO_CONSOLE` | texto | Use `logstash` para emitir logs em JSON na saída padrão do backend |
| `LOG_NIVEL_SQL` | `INFO` | Use `DEBUG` para ver o SQL emitido pelo Hibernate |

O Docker Compose lê o `.env` da raiz. O backend também importa esse arquivo ao ser iniciado a partir da raiz ou de `backend/`; variáveis de ambiente exportadas têm precedência. Use entradas simples `CHAVE=valor`, compatíveis com arquivos de propriedades Java. Não coloque senhas em variáveis `VITE_*`, pois elas são expostas no navegador.

## Iniciar o banco

Na raiz:

```bash
docker compose up -d --wait postgres
docker compose ps
```

O PostgreSQL fica disponível apenas em `127.0.0.1:5432` por padrão. O volume `postgres_data` preserva os dados entre reinícios. Variáveis de usuário, banco e senha do PostgreSQL inicializam somente um volume novo; alterar o `.env` não muda credenciais de um banco já inicializado.

Para parar os serviços preservando os dados:

```bash
docker compose down
```

### Gerar e testar um backup do banco

Com o serviço `postgres` rodando, execute os comandos a partir da raiz do projeto.

```bash
arquivo=$(./bin/backup-banco criar) && ./bin/backup-banco testar-restauracao "$arquivo"
```

`criar` grava o backup em `~/backups/financas-pessoais` e imprime o caminho do arquivo. Para escolher outra pasta, use `./bin/backup-banco criar /caminho/dos/backups`. O `.dump` inclui o esquema e os dados do PostgreSQL e recebe o nome final depois que a exportação termina com sucesso.

`testar-restauracao` aceita um backup já existente. Ele faz uma restauração completa em um container temporário do PostgreSQL 18, isolado da rede, e remove o container e seu volume ao terminar. O arquivo `.dump` é compactado e contém dados financeiros. Para armazenar uma cópia fora do servidor, criptografe o arquivo antes de transferi-lo.

#### Backup de um PostgreSQL remoto

No Neon, copie o host da **conexão direta**. Na tela **Connect**, desligue **Connection pooling** para ver esse host. Use PostgreSQL 18 para manter a mesma versão do ambiente local e do teste de restauração. [Exportar dados do Neon](https://neon.com/docs/guides/export-neon-postgres-compatible)

Crie o arquivo `~/.pgpass` com permissão `600` e adicione uma linha com os dados da conexão. Substitua todos os valores de exemplo, incluindo `SENHA_DO_BANCO`. Escape `:` e `\` com `\` se aparecerem na senha. [Formato do arquivo de senhas do PostgreSQL](https://www.postgresql.org/docs/18/libpq-pgpass.html)

```text
ep-exemplo.neon.tech:5432:neondb:usuario_do_banco:SENHA_DO_BANCO
```

Com o Docker rodando no computador, passe os dados da conexão no terminal.

```bash
chmod 600 "$HOME/.pgpass"
arquivo=$(PGHOST=ep-exemplo.neon.tech PGDATABASE=neondb PGUSER=usuario_do_banco \
  ./bin/backup-banco criar --remoto)
```

O arquivo é salvo na mesma pasta padrão do backup local. Você também pode indicar outra pasta após `--remoto`. Use `PGPORT` se a porta for diferente de `5432` e `PGPASSFILE` para indicar outro arquivo de senha. O `pg_dump` roda no Docker local e verifica o certificado e o nome do servidor usando `/etc/ssl/certs/ca-certificates.crt` do seu computador. Se esse arquivo estiver em outro caminho ou o servidor usar uma CA privada, indique o arquivo de confiança em `PGSSLROOTCERT`. [TLS no PostgreSQL](https://www.postgresql.org/docs/18/libpq-ssl.html)

Com o caminho retornado pela exportação, você pode testar a restauração no próprio computador.

```bash
./bin/backup-banco testar-restauracao "$arquivo"
```

## Iniciar o backend

Em um terminal a partir da raiz:

```bash
cd backend
./mvnw spring-boot:run
```

A API fica em `http://localhost:8080/api`. O Flyway aplica as migrations de categorias e usuários na inicialização. O Hibernate valida o schema com `ddl-auto=validate`.

Ao atualizar um banco existente, a migration `V3__vincular_categorias_a_usuarios.sql` apaga as categorias antigas antes de exigir um usuário para cada categoria. As duas operações são feitas na mesma transação. As contas já cadastradas são preservadas.

### Administrar convites e contas

Gere o JAR uma vez a partir da raiz com `(cd backend && ./mvnw package)`. Execute os comandos abaixo na raiz do projeto. Eles usam as variáveis de conexão do terminal ou o `.env` usado pelo backend. `FINANCAS_BACKEND_JAR` pode apontar para outro JAR do projeto.

```bash
./bin/convites criar --email pessoa@example.com
./bin/convites listar
./bin/convites revogar --email pessoa@example.com
./bin/convites desativar --email pessoa@example.com
./bin/convites alterar-email --email pessoa@example.com --novo-email outro@example.com
```

O comando `criar` mostra o código uma vez. Envie o código à pessoa por uma conversa privada, como no WhatsApp. O código vale por 24 horas, funciona apenas para o e-mail indicado e expira ao criar a conta. Gerar outro convite para o mesmo e-mail substitui o código anterior. `listar` mostra o convite mais recente por e-mail, seu estado e a validade no horário de São Paulo.

`revogar` cancela um convite pendente. Para bloquear uma conta existente, use `desativar`. O bloqueio preserva os dados financeiros, impede novos logins e invalida as sessões na próxima requisição autenticada. `alterar-email` altera o endereço de login da conta e revoga um eventual convite pendente para o novo endereço. Os e-mails são comparados sem distinguir maiúsculas de minúsculas.

#### Gerar convites do Neon pelo computador

Para configurar a conexão uma vez, rode `./bin/convites configurar-remoto`. Informe o host da conexão direta do Neon, o nome do banco, o usuário e a senha. O comando guarda os dados em `~/.config/financas-pessoais/convites-remoto`, ou sob `$XDG_CONFIG_HOME` se estiver definido. O arquivo fica fora do `.env` local e tem permissão `600`. Para trocar as credenciais, rode o mesmo comando novamente. [Dados de conexão do Neon](https://neon.com/docs/connect/connect-from-any-app#get-a-connection-string-from-the-neon-console)

```bash
./bin/convites --remoto criar --email pessoa@example.com
./bin/convites --remoto listar
```

O parâmetro `--remoto` também funciona com `revogar`, `desativar` e `alterar-email`. Ele usa TLS com verificação de certificado e hostname. As migrations do banco remoto são aplicadas pelo backend no deploy, antes de usar os comandos administrativos. [TLS no driver PostgreSQL](https://jdbc.postgresql.org/documentation/ssl/)

### Logs do backend

O backend gera um `X-Request-ID` para cada chamada à API e devolve o mesmo valor no cabeçalho da resposta. Procure esse ID na saída do backend para localizar o método, o padrão da rota, o status HTTP e a duração em milissegundos da chamada.

O nível é `INFO` para respostas de sucesso e erros esperados como `400`, `404` e `409`. Respostas `5xx` usam `ERROR` e incluem o tipo e a pilha da causa quando há uma exceção. O registro da requisição usa o padrão da rota para omitir parâmetros e exclui corpos e mensagens de exceção.

O formato padrão é texto no terminal. Para emitir JSON, defina `LOG_FORMATO_CONSOLE=logstash` no `.env` ou no ambiente do backend.

Para ver o SQL emitido pelo Hibernate, defina `LOG_NIVEL_SQL=DEBUG` no `.env` e reinicie o backend. Para ativar em uma única execução, use `LOG_NIVEL_SQL=DEBUG ./mvnw spring-boot:run` dentro de `backend/`. O logger nativo `org.hibernate.SQL` mostra os comandos com `?` no lugar dos valores dos parâmetros. O SQL emitido durante uma requisição carrega o mesmo `requestId` do log HTTP.

O cadastro bem-sucedido de usuário é registrado após o commit, com o `usuarioId`. O driver PostgreSQL omite detalhes dos erros do servidor que podem conter valores cadastrados.

## Iniciar o frontend

Em outro terminal a partir da raiz:

```bash
cd frontend
npm ci
npm run dev
```

Abra o endereço exibido pelo Vite, normalmente `http://localhost:5173`. A página inicial abre `/dashboard` quando há uma sessão válida e redireciona para `/login` quando é preciso entrar. Na tela de acesso, use **Criar conta** e informe o e-mail, o código do convite e a senha escolhida. Contas existentes entram com e-mail e senha. Use **Sair** no cabeçalho para encerrar a sessão. O proxy de desenvolvimento encaminha `/api` para `http://localhost:8080`.

A navegação fica no botão de três pontos no canto direito do cabeçalho. O **Dashboard** fica separado no topo, e os demais links são ordenados pelo nome no idioma da interface. A opção **Tema** fica no final, em uma seção separada, e expande as escolhas Azul bebê, Azul bebê escuro, Verde e Chumbo com a seleção atual. A troca é aplicada imediatamente e salva neste navegador. O menu fecha ao seguir um link, clicar fora, sair dele pelo teclado ou pressionar Esc.

No **Dashboard**, consulte o saldo de hoje, as entradas, saídas e o resultado do mês, além das cinco categorias com maior gasto líquido. Use o seletor para consultar outro mês. O **Capital Reservado** mostra o total atual, o progresso dos propósitos com meta e a quantidade de reservas pendentes. **Nova transação** abre o formulário de cadastro no extrato e **Importar OFX** abre a seleção de arquivo para iniciar a revisão.

O **Orçamento Mensal** do Dashboard compara as despesas previstas com os gastos líquidos do mês selecionado. As entradas abatem as saídas da mesma categoria ou do mesmo grupo orçamentário. O painel destaca as quatro categorias ou grupos com maior uso do limite, incluindo os que já passaram dele. **Ver todos** abre a lista completa do mês.

Em **Capital Reservado**, consulte o total e os saldos por local. Use **Novo propósito** para cadastrar um objetivo, com valor estimado e saldo inicial opcionais. Para movimentar o saldo de um propósito, abra **Reservar** e crie um lançamento positivo ou negativo. Para excluir um propósito, retire o saldo positivo e processe ou remova os lançamentos pendentes.

Na tela **Reservar**, compare o total pendente com **Espera-se**. Use **Salvar valor esperado** para guardar o valor na conta. **Processar** pede confirmação, aplica os lançamentos aos saldos, esvazia a lista de pendências e zera **Espera-se**.

Em **Previsão de Gastos**, vincule cada gasto estimado a uma categoria ou a um grupo orçamentário. **Ver totais** mostra o total geral e separa os valores por categoria e por grupo. **Zerar valores** pede confirmação e preserva os gastos e seus vínculos ao colocar os valores em zero.

Em **Distribuição de valor**, informe o valor a distribuir e escolha se deseja considerar o dízimo. O resumo mostra a prévia enquanto você edita. Use **Salvar alterações** para gravar a configuração e **Novo gasto** para incluir um item na lista. **Zerar tudo** pede confirmação, zera os valores e desmarca o dízimo, mantendo os gastos cadastrados.

Em **Orçamento Mensal**, use **Novo orçamento** para escolher um mês, inclusive futuro. Selecione um orçamento para ver os totais e cadastrar ou editar entradas e despesas. Para uma despesa, escolha uma categoria ou um grupo orçamentário. Em uma despesa do tipo **Parcela**, o valor e a porcentagem são calculados conforme o campo editado. Em **Lista de valores**, adicione ou remova itens e acompanhe a soma antes de salvar.

Use **Criar e importar gastos previstos** ao escolher um mês ou **Importar gastos previstos** na seção **Despesas** de um orçamento aberto. Cada total por categoria ou grupo orçamentário gera uma nova despesa do tipo **Valor fixo**. Os lançamentos já cadastrados são preservados.

Em **Grupo Orçamentário**, escolha **Novo grupo**, informe o nome e marque as categorias que quer vincular. Use **Editar** para alterar os vínculos e **Excluir** para remover o grupo e preservar as categorias.

A interface lista as categorias e abre janelas modais para cadastrar, editar ou visualizar os detalhes. Os formulários permitem ativar/desativar categorias e exibem os erros dentro da janela; ao salvar com sucesso, a janela fecha e a lista é atualizada. As janelas podem ser fechadas pelo botão de fechar, por Cancelar ou pela tecla Esc, e ficam bloqueadas durante o salvamento. A exclusão continua exigindo confirmação na lista. Há estados de lista vazia, carregamento, sucesso, erros de validação e falhas de conexão.

Em `/transacoes`, o extrato paginado agrupa os lançamentos por dia em cada página, do mais recente para o mais antigo. Use **Nova transação** para cadastrar e as ações de cada linha para visualizar, editar ou excluir. No formulário, digite o valor e use o botão de sinal para alternar entre despesa (`-` em vermelho) e receita (`+` em verde). Novas transações começam como despesas.

Use **Importar** para anexar um extrato bancário ou de cartão em reais. O aplicativo aceita OFX 1.x e 2.x de até 1 MB e 5.000 lançamentos. Em **Transações a inserir**, escolha a categoria de cada lançamento na lista em ordem alfabética e revise a data, a descrição e o valor. Em português do Brasil, a data usa dia, mês e ano. Use **Remover** para tirar um lançamento da revisão. **Finalizar** grava os lançamentos restantes e atualiza o extrato. Ao escolher **Voltar para Transações**, confirme o descarte para apagar a revisão.

No extrato, use **Adicionar filtro** para montar as condições e **Aplicar filtros** para atualizar a lista. Ao escolher **Igual** em **Categoria (nome)** ou **Grupo Orçamentário**, digite qualquer trecho do nome para filtrar as opções, como `ado` para encontrar **Mercado**, e escolha a opção desejada. A busca ignora maiúsculas e minúsculas. O filtro de grupo inclui as transações de todas as categorias vinculadas a ele. Cada condição pode ser negada individualmente. Para voltar à lista completa, remova os filtros e aplique novamente.

**Saldo atual** soma o saldo inicial aos lançamentos da conta até hoje, no horário de São Paulo. Use **Editar saldo atual** no cartão para informar o total desejado. O aplicativo recalcula o saldo inicial e esse ajuste também entra nos saldos históricos. Quando os filtros deslocam a referência para outra data, **Saldo em** mostra o total acumulado nessa data e a edição fica desabilitada. Filtros de categoria, grupo orçamentário, descrição e valor alteram as linhas do extrato.

Ao aplicar filtros que definem um início e um fim, ou uma data específica, o cartão **Variação de saldo no período** mostra as entradas menos as saídas que atendem a todos os filtros, considerando todas as páginas do extrato.

### Rodar no Android com Capacitor

O app roda em Android 7.0 (API 24) ou superior. No Linux, você pode preparar o SDK com a Android CLI e gerar o APK de debug pelo terminal com um JDK 21, sem instalar o Android Studio. Os comandos usam caminhos locais e dispensam a configuração de `PATH`, `JAVA_HOME` e `ANDROID_HOME`.

#### 1. Preparar o SDK Android

Se a plataforma `android-36`, o Build Tools `35.0.0` e o `platform-tools` já estiverem instalados no seu SDK, avance para o passo 2. Para preparar o SDK no Linux x86-64, baixe o binário oficial da Android CLI e execute-o pelo caminho completo. Use o mesmo diretório do SDK em todos os passos. No Linux, `sdk` e `Sdk` são nomes diferentes. [Download da Android CLI](https://developer.android.com/tools/agents/android-cli/download)

```bash
sdk_android="$HOME/Android/sdk"
cli_android="$HOME/Android/cli/android"

mkdir -p "$HOME/Android/cli" "$sdk_android"
curl -fL https://dl.google.com/android/cli/latest/linux_x86_64/android -o "$cli_android"
chmod +x "$cli_android"

"$cli_android" --sdk="$sdk_android" sdk install \
  platforms/android-36 build-tools/35.0.0 platform-tools

"$cli_android" --sdk="$sdk_android" sdk list
```

A opção `--sdk` seleciona o diretório para cada execução. Se a CLI pedir a aceitação de licenças, leia os termos e confirme para prosseguir. Confira se os três pacotes aparecem na lista de instalados. [Referência do comando `android sdk install`](https://developer.android.com/tools/agents/android-cli/commands/sdk_install)

#### 2. Confirmar o endereço do backend no celular

Conecte o celular à mesma rede local do computador. Inicie o PostgreSQL e o backend conforme as seções anteriores. No computador, rode `ip -br -4 addr` e anote o IPv4 da interface Wi-Fi ou Ethernet conectada a essa rede.

Se o IP for `192.168.1.50`, abra `http://192.168.1.50:8080/api/sessao/csrf` no navegador do celular. Uma resposta JSON com o token confirma o acesso. Se a página ficar inacessível, verifique se a porta `8080` está acessível pelo Wi-Fi local e se o backend está rodando.

#### 3. Configurar o endereço e gerar o projeto Android

Crie ou edite `frontend/.env.android.local` com o endereço base da API. Substitua o IP de exemplo pelo IP do computador.

```dotenv
VITE_API_URL=http://192.168.1.50:8080
```

Da raiz do repositório, execute os comandos abaixo para sincronizar o build com o projeto nativo.

```bash
cd frontend
npm ci
npm run android:sync
```

O comando gera os arquivos web em `dist-android/` e prepara o projeto local em `android/`. O endereço entra no APK durante o build. Se o IP mudar, atualize `.env.android.local`, sincronize, compile e instale o APK novamente. Para o emulador, o endereço de exemplo em `frontend/.env.example` é `http://10.0.2.2:8080`.

#### 4. Compilar o APK de debug

Crie ou edite `frontend/android/local.properties` com o caminho absoluto do SDK instalado no passo 1.

```properties
sdk.dir=/home/seu-usuario/Android/sdk
```

No terminal do passo anterior, compile com o Java 21. O caminho abaixo corresponde ao OpenJDK 21 no Ubuntu x86-64. Ajuste-o se o JDK estiver em outro diretório.

```bash
cd android
/usr/lib/jvm/java-21-openjdk-amd64/bin/java \
  -cp gradle/wrapper/gradle-wrapper.jar \
  org.gradle.wrapper.GradleWrapperMain :app:assembleDebug
```

#### 5. Instalar o APK e testar

O arquivo a transferir é o APK gerado no passo 4. A partir da raiz do repositório, ele fica em `frontend/android/app/build/outputs/apk/debug/app-debug.apk`.

**Pelo celular.** Transfira `app-debug.apk` por Bluetooth ou por um serviço de arquivos. Abra o APK no app **Arquivos** e toque em **Instalar**. Se o Android pedir permissão para instalar apps dessa fonte, habilite **Permitir desta fonte** para o app que abriu o APK e volte ao instalador.

**Por USB com `adb`.** Ative as **Opções do desenvolvedor** e a **Depuração USB** no celular. Conecte um cabo USB de dados, desbloqueie o aparelho e autorize a depuração quando o Android pedir. Ainda em `frontend/android`, confira se o aparelho aparece com o status `device` e instale o APK.

```bash
"$HOME/Android/sdk/platform-tools/adb" devices
"$HOME/Android/sdk/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

Abra **Finanças pessoais** no celular com o backend rodando e acessível pela rede local. Entre com sua conta e teste cadastrar, editar e excluir uma categoria de teste.

O HTTP local é permitido na variante `debug`. Use uma URL HTTPS para builds de distribuição. Se preferir abrir o projeto no Android Studio, rode `npm run android:open` em `frontend/`.

### Alterar as cores

As cores da interface, incluindo as popups e os indicadores de status, ficam nas variáveis CSS de [`frontend/src/assets/theme.css`](frontend/src/assets/theme.css), importadas pelo CSS global. As paletas são `azul-bebe` (padrão), `azul-bebe-escuro`, `verde` e `chumbo`. Cada uma tem seu bloco `:root[data-tema='...']`. O primeiro bloco `:root` reúne as cores compartilhadas. O azul bebê também serve de fallback quando o atributo está ausente. O exemplo mostra algumas variáveis do tema azul bebê.

```css
:root {
  --cor-superficie: #fff; /* Cabeçalho, painéis, campos e popups */
}

:root[data-tema='azul-bebe'] {
  --cor-primaria: #b3d9f2; /* Botões principais e checkbox */
  --cor-primaria-hover: #9ccbed; /* Botão principal ao passar o mouse */
  --cor-texto-sobre-destaque: #1e405b; /* Texto dos botões principais */
  --cor-link: #2b638b; /* Navegação e ações em texto */
  --cor-fundo: #f0f7fd; /* Fundo da aplicação */
  --cor-texto: #243e52; /* Texto principal */
}
```

As cores de sucesso, erro e status têm variáveis próprias. Ao mudar o tema, ajuste também as cores de hover e foco e mantenha contraste suficiente entre textos e fundos. Com `npm run dev`, basta salvar o arquivo para ver as alterações no navegador, sem reiniciar os serviços. Em produção, gere e publique um novo build do frontend.

### Selecionar o tema pela interface

Use o botão de três pontos do cabeçalho, abra “Tema” e escolha Azul bebê, Azul bebê escuro, Verde ou Chumbo. O tema inicial é azul bebê quando ainda não existe uma preferência válida salva. Se o armazenamento do navegador estiver indisponível, a seleção continua funcionando durante o uso da página.

[`frontend/src/theme.ts`](frontend/src/theme.ts) centraliza `temasDisponiveis`, o tipo `Tema`, o `temaPadrao`, o estado reativo `temaAtual` e as funções `inicializarTema` e `aplicarTema`. Antes de montar a aplicação, o frontend restaura a preferência salva no `localStorage`, na chave `financas-pessoais:tema`. Outros componentes também podem chamar:

```ts
import { aplicarTema } from '@/theme'

aplicarTema('verde')
aplicarTema('azul-bebe')
```

A função altera `data-tema` no elemento `html`, atualiza `temaAtual` e salva a preferência. O CSS atualiza a página e as popups imediatamente, preservando os dados dos formulários. Use `aplicarTema` para manter o tema, o seletor e a preferência sincronizados.

### Textos e tradução

O idioma atual é português do Brasil (`pt-BR`). Os textos ficam em catálogos separados para Vue I18n e Spring MessageSource; não há seletor de idioma nesta versão.

No frontend, edite [`frontend/src/i18n/locales/pt-BR.json`](frontend/src/i18n/locales/pt-BR.json). Organize chaves semânticas por funcionalidade e inclua mensagens, botões, placeholders, nomes de temas e rótulos de acessibilidade. Nos componentes com Composition API:

```ts
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
// No template: {{ t('categorias.titulo') }}
// Com parâmetros: {{ t('categorias.avisoExclusao', { nome: categoria.nome }) }}
```

Fora dos componentes, como nos serviços HTTP, importe `i18n` de `@/i18n` e use `i18n.global.t('erros.conexao')`. Evite concatenar fragmentos de frases. Os metadados `app.titulo` e `app.descricao` também vêm do catálogo: o Vite os inclui no HTML inicial e `inicializarIdioma` sincroniza título, descrição e `html.lang` no navegador. Ordenações usam o locale da interface.

No backend, edite [`backend/src/main/resources/messages.properties`](backend/src/main/resources/messages.properties), em UTF-8. O `MessageSource` do Spring resolve títulos e detalhes no `ApiExceptionHandler`, usando o locale da requisição. Exceções de negócio carregam apenas os dados necessários à apresentação. Bean Validation referencia as mesmas mensagens por chave:

```java
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record CategoriaRequest(
    @NotBlank(message = "{categoria.nome.obrigatorio}")
    @Size(max = 100, message = "{categoria.nome.tamanho}")
    String nome
) {}
```

Em mensagens do `MessageSource`, os parâmetros são posicionais (`{0}`, `{1}`); Bean Validation usa parâmetros da restrição, como `{max}`. No Vue I18n, use parâmetros nomeados, como `{nome}`. Nomes e descrições cadastrados pelos usuários são dados e permanecem como foram informados.

As chamadas HTTP enviam `Accept-Language` com o locale atual. [`IdiomaConfiguration`](backend/src/main/java/br/com/financas/backend/common/IdiomaConfiguration.java) define os idiomas aceitos e o padrão `pt-BR`, usado também quando o idioma solicitado ainda não é suportado. O catálogo base em português não depende do locale do sistema operacional. Para adicionar um idioma, crie seu JSON no frontend, registre-o em `src/i18n.ts`, acrescente o bundle correspondente no backend (por exemplo, `messages_en_US.properties`) e registre o locale no resolver. Uma futura seleção de idioma deve atualizar `i18n.global.locale.value`.

Os erros da API incluem um `codigo` estável para tratamento pelo cliente; não compare frases traduzidas. O frontend apresenta `erros` por campo ou `detail` retornados pela API e usa traduções locais para falhas de conexão e respostas sem uma mensagem válida. Exemplo:

```json
{
  "type": "about:blank",
  "title": "Nome já utilizado",
  "status": 409,
  "detail": "Já existe uma categoria com esse nome.",
  "codigo": "CATEGORIA_NOME_DUPLICADO"
}
```

## API de categorias

A API exige uma [sessão válida](#sessão-do-aplicativo) para todas as operações. O servidor obtém o usuário da sessão e limita o acesso às categorias da conta. Para criar, atualizar ou excluir, envie também o token CSRF.

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/categorias` | `200`, lista de categorias da conta, inclusive inativas |
| GET | `/api/categorias/{id}` | `200`, categoria |
| POST | `/api/categorias` | `201`, categoria criada e cabeçalho `Location` |
| PUT | `/api/categorias/{id}` | `200`, categoria atualizada |
| DELETE | `/api/categorias/{id}` | `204`, sem corpo |

Corpo de criação e atualização:

```json
{
  "nome": "Alimentação",
  "descricao": "Mercado e refeições",
  "ativa": true
}
```

- `id` é gerado pelo banco. Envie apenas os campos de categoria do exemplo.
- `nome` é obrigatório, tem no máximo 100 caracteres e recebe remoção de espaços nas extremidades. Nomes são únicos por conta sem distinguir maiúsculas de minúsculas. `Mercado` e `mercado` conflitam na mesma conta, inclusive se a categoria estiver inativa.
- `descricao` é opcional, tem no máximo 500 caracteres e fica `null` quando vazia.
- `ativa` tem padrão `true` quando omitida ou `null`, tanto no POST quanto no PUT. Envie `false` explicitamente para manter uma categoria inativa em uma atualização.
- PUT substitui os campos da categoria. DELETE faz exclusão definitiva e retorna `409` com código `CATEGORIA_EM_USO` se houver transações ou previsões de gastos vinculadas.
- Entradas inválidas retornam `400`, sessão ausente ou expirada `401`, token CSRF inválido ou ausente em sessão autenticada `403`, categoria inexistente ou de outra conta `404` e nome duplicado `409`. Erros usam Problem Details com `title` e `detail` traduzidos, `codigo` estável e `erros` por campo quando aplicável.

Exemplo com o cookie da sessão em `cookies.txt` e o token CSRF atualizado em `token_csrf`.

```bash
curl -i -X POST http://localhost:8080/api/categorias \
  -b cookies.txt \
  -H "X-CSRF-TOKEN: $token_csrf" \
  -H 'Content-Type: application/json' \
  -d '{"nome":"Alimentação","descricao":"Mercado e refeições"}'
```

## API de transações

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/transacoes` | `200`, extrato paginado da própria conta |
| GET | `/api/transacoes/resumo-mensal` | `200`, saldo atual, resumo do mês e maiores gastos por categoria |
| GET | `/api/transacoes/saldo-atual` | `200`, saldo atual da própria conta |
| PUT | `/api/transacoes/saldo-atual` | `200`, saldo atual ajustado |
| GET | `/api/transacoes/{id}` | `200`, transação da própria conta |
| POST | `/api/transacoes/busca` | `200`, extrato paginado com filtros combinados |
| POST | `/api/transacoes/importacao` | `200`, identificador da revisão e lançamentos novos |
| POST | `/api/transacoes/importacao/{id}/finalizar` | `200`, contagens de lançamentos inseridos e duplicatas ignoradas |
| DELETE | `/api/transacoes/importacao/{id}` | `204`, revisão descartada |
| POST | `/api/transacoes` | `201`, transação criada e cabeçalho `Location` |
| PUT | `/api/transacoes/{id}` | `200`, transação atualizada |
| DELETE | `/api/transacoes/{id}` | `204`, transação excluída definitivamente |

Para criar ou atualizar uma transação, envie `data`, `categoriaId`, `descricao` e `valor`. O PUT substitui esses quatro campos. As respostas incluem `id` e `usuarioId`, definidos pelo servidor a partir do banco e da sessão.

```json
{
  "data": "2026-11-30",
  "categoriaId": 1,
  "descricao": "Compra no mercado",
  "valor": -125.90
}
```

A data segue o formato `AAAA-MM-DD`. A categoria deve pertencer à conta da sessão. A descrição é obrigatória e tem até 500 caracteres. O valor tem até 17 dígitos inteiros e duas casas decimais. Despesas têm valor negativo e receitas têm valor positivo. O valor zero retorna `400`.

Envie o OFX como `multipart/form-data`, no campo `arquivo`. A prévia devolve `{ id, transacoes }` com data, descrição e valor em texto para cada lançamento. Se todos já tiverem sido importados, o identificador é `null` e a lista é vazia. Para finalizar, envie `{ transacoes: [...] }` com os quatro campos obrigatórios de cada transação mantida, na ordem da prévia. Se algum lançamento foi removido, envie também `indicesRemovidos`, com suas posições originais na prévia, a partir de `0`. A resposta traz `{ inseridas, ignoradas }`, e `ignoradas` conta as duplicatas encontradas ao gravar.

A revisão fica na sessão e a gravação do lote é atômica. O banco identifica duplicatas do mesmo usuário pelo par `conta_origem_id` e `codigo_transacao` (FITID), quando ambos estão preenchidos. Para conta bancária, a origem usa `banco;agência;conta` e deixa o trecho da agência vazio quando ela não aparece no OFX. Para cartão, a origem usa o emissor identificado pelo par `ORG` e `FID` e o identificador da conta do cartão.

| Parâmetro do extrato | Comportamento |
| --- | --- |
| `pagina`, `tamanho` | Página iniciada em `0`, tamanho padrão `20` e máximo `100` |
| `ordenarPor` | `DATA` (padrão), `CATEGORIA`, `DESCRICAO` ou `VALOR`. Categoria usa o nome cadastrado. Nome e descrição são ordenados sem distinguir maiúsculas de minúsculas |
| `direcao` | `ASC` para crescente ou `DESC` para decrescente. O padrão é `DESC` para data e `ASC` para os demais campos |

O extrato retorna `itens`, `pagina`, `tamanho`, `totalElementos`, `totalPaginas`, `saldo` e `variacaoSaldo`. Empates no campo de ordenação são resolvidos pelo ID da transação, na mesma direção.

O objeto `saldo` traz `data` (data de referência), `valor` (decimal em texto, por exemplo `"125.90"`) e `atual` (indica o uso da data de hoje). O banco soma o saldo inicial a todos os lançamentos da conta até a data de referência, independentemente da página e dos filtros em outros campos. Quando as condições de data são incompatíveis, `saldo` é `null`.

Quando os filtros de data delimitam um período válido, `variacaoSaldo` traz `inicio` e `fim` com o primeiro e o último dia admitidos, e `valor` com a soma de todas as transações que atendem aos filtros. O valor é um decimal em texto com duas casas, inclusive `"0.00"` para um período sem lançamentos correspondentes. Nos demais casos, `variacaoSaldo` é `null`.

O resumo mensal aceita `?competencia=AAAA-MM` e usa o mês atual em São Paulo quando o parâmetro é omitido. Retorna `competencia`, `saldoAtual` com `data` e `valor`, `entradas`, `saidas`, `resultado` e até cinco itens em `gastosPorCategoria`, com `id`, `nome` e `valor`, do maior gasto líquido para o menor. Cada item de `gastosPorCategoria` abate as entradas das saídas da própria categoria e aparece quando o gasto líquido é maior que zero. As saídas são exibidas em valores absolutos, o resultado é a diferença entre entradas e saídas do mês, e o saldo atual é calculado até hoje. Os valores monetários são textos com duas casas decimais.

Para ajustar o saldo atual, envie o total desejado em `PUT /api/transacoes/saldo-atual`, com o token CSRF e um corpo como `{"valor":"-250.40"}`. O banco grava como saldo inicial a diferença entre o total informado e a soma dos lançamentos até hoje. GET e PUT devolvem `valor` em texto com duas casas decimais.

Para filtrar, envie `filtros` no corpo JSON do `POST /api/transacoes/busca`. Envie também paginação e ordenação no corpo quando quiser trocar os padrões. Cada filtro recebe `campo`, `operacao`, `valor` como texto e `negar` opcional, com padrão `false`. O banco aplica todas as condições com `AND`, antes de ordenar e paginar. `negar: true` inverte somente a condição da linha.

| Campo | Operações | Formato do valor |
| --- | --- | --- |
| `DATA` | `IGUAL`, `MAIOR`, `MENOR`, `MAIOR_OU_IGUAL`, `MENOR_OU_IGUAL` | Data no formato `AAAA-MM-DD` |
| `VALOR` | `IGUAL`, `MAIOR`, `MENOR`, `MAIOR_OU_IGUAL`, `MENOR_OU_IGUAL` | Valor com sinal opcional e ponto como separador decimal |
| `DESCRICAO`, `CATEGORIA` | `IGUAL`, `CONTEM` | Texto sem distinção entre maiúsculas e minúsculas. Categoria compara o nome e `CONTEM` procura um trecho literal |
| `GRUPO_ORCAMENTARIO` | `IGUAL`, `CONTEM` | Nome do grupo, sem distinção entre maiúsculas e minúsculas. Inclui transações vinculadas a qualquer categoria dos grupos encontrados |

Todas as rotas exigem sessão. POST, PUT e DELETE também exigem o token CSRF. Dados inválidos retornam `400`, sessão ausente ou expirada retorna `401` e token CSRF ausente ou inválido em sessão autenticada retorna `403`. Consultar, editar ou excluir uma transação inexistente ou de outra conta retorna `404`. Criar ou editar com uma categoria inexistente ou de outra conta também retorna `404`.

```bash
curl http://localhost:8080/api/transacoes/busca -b cookies.txt \
  -H "X-CSRF-TOKEN: $token_csrf" -H 'Content-Type: application/json' \
  -d '{"filtros":[
    {"campo":"DATA","operacao":"MAIOR_OU_IGUAL","valor":"2026-11-01"},
    {"campo":"CATEGORIA","operacao":"CONTEM","valor":"mercado"},
    {"campo":"VALOR","operacao":"MAIOR_OU_IGUAL","valor":"0","negar":true}
  ]}'
```

## API de previsão de gastos

Cada conta tem uma lista de gastos previstos que pode ser reutilizada para qualquer período. Todas as rotas exigem [sessão](#sessão-do-aplicativo). POST, PUT e DELETE exigem também o token CSRF.

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/previsoes-gastos` | `200`, itens e totais da própria conta |
| GET | `/api/previsoes-gastos/{id}` | `200`, item da própria conta |
| POST | `/api/previsoes-gastos` | `201`, item criado e cabeçalho `Location` |
| PUT | `/api/previsoes-gastos/{id}` | `200`, item atualizado |
| DELETE | `/api/previsoes-gastos/{id}` | `204`, item excluído |
| POST | `/api/previsoes-gastos/zerar-valores` | `204`, valores da conta zerados em uma operação |

Para criar ou atualizar um item, envie `descricao`, `valorEstimado` e um único vínculo, `categoriaId` ou `grupoOrcamentarioId`. A categoria ou o grupo deve pertencer à conta da sessão. A descrição é obrigatória e tem até 500 caracteres. O valor pode ser zero e aceita até 17 dígitos inteiros e duas casas decimais.

```json
{
  "descricao": "Gasolina",
  "categoriaId": 2,
  "valorEstimado": "175.00"
}
```

A consulta retorna `itens`, `totalEstimado`, `totaisPorCategoria` e `totaisPorGrupoOrcamentario`. Cada item inclui `id`, `descricao`, `valorEstimado`, `categoriaId`, `categoriaNome`, `grupoOrcamentarioId` e `grupoOrcamentarioNome`. Os campos do vínculo ausente são `null`. Cada total inclui o ID da categoria ou do grupo, `nome` e `totalEstimado`. Os itens saem em ordem crescente de ID. Cada lista de totais vem em ordem decrescente de valor, com desempate pelo ID. Todos os valores monetários da resposta são textos decimais com duas casas.

O valor de uma previsão associada a um grupo entra integralmente no total daquele grupo. O total geral soma cada previsão uma vez.

O zeramento dispensa corpo de requisição e preserva os itens, suas descrições e vínculos. As categorias e os grupos dos itens zerados continuam nas listas de totais. Uma conta sem previsões recebe listas vazias e total `"0.00"`, e o zeramento retorna `204`.

Dados inválidos retornam `400` com os códigos `DADOS_INVALIDOS` ou `REQUISICAO_INVALIDA`. Previsões, categorias e grupos inexistentes ou de outra conta retornam `404` com `PREVISAO_GASTO_NAO_ENCONTRADA`, `CATEGORIA_NAO_ENCONTRADA` ou `GRUPO_ORCAMENTARIO_NAO_ENCONTRADO`.

## API de Distribuição de valor

Cada conta tem uma distribuição, com valor a distribuir, opção de considerar dízimo e uma lista de gastos. Todas as rotas exigem [sessão](#sessão-do-aplicativo), e as operações de escrita exigem o token CSRF.

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/distribuicao-valor` | `200`, configuração, totais e gastos da própria conta |
| PUT | `/api/distribuicao-valor` | `200`, configuração salva, totais e gastos |
| POST | `/api/distribuicao-valor/gastos` | `201`, gasto criado e cabeçalho `Location` |
| GET | `/api/distribuicao-valor/gastos/{id}` | `200`, gasto da própria conta |
| PUT | `/api/distribuicao-valor/gastos/{id}` | `200`, gasto atualizado |
| DELETE | `/api/distribuicao-valor/gastos/{id}` | `204`, gasto excluído |
| POST | `/api/distribuicao-valor/zerar-tudo` | `204`, valores zerados, dízimo desmarcado e lista de gastos preservada |

Para salvar a configuração, envie `{"valorDistribuir":"1800.00","considerarDizimo":true}`. Para cadastrar ou editar um gasto, envie `{"nome":"Transporte","valor":"180.00"}`. O nome aceita até 100 caracteres. Os valores de entrada são maiores ou iguais a zero e aceitam até 17 dígitos inteiros e duas casas decimais.

O resumo retorna `valorDistribuir`, `considerarDizimo`, `dizimo`, `totalGastos`, `restante` e `gastos`. Cada gasto tem `id`, `nome` e `valor`, e a lista é ordenada por ID. Os valores monetários da resposta são textos decimais com duas casas. O dízimo é de 10% quando selecionado, arredondado aos centavos com meio centavo para cima. O `totalGastos` soma os gastos, e o `restante` desconta essa soma e o dízimo do valor a distribuir. O restante pode ser negativo.

Antes da primeira gravação, a consulta retorna valores zerados, dízimo desmarcado e lista vazia. O zeramento dispensa corpo de requisição e atualiza o valor a distribuir, a opção de dízimo e os valores dos gastos em uma transação. Dados inválidos retornam `400`, e gastos inexistentes ou de outra conta retornam `404` com `DISTRIBUICAO_GASTO_NAO_ENCONTRADO`.

## API de Orçamento Mensal

Cada conta pode cadastrar um orçamento por competência, incluindo meses futuros. A API usa `AAAA-MM` e o PostgreSQL guarda o primeiro dia do mês em uma coluna `DATE`. As rotas exigem [sessão](#sessão-do-aplicativo), e as operações de escrita também exigem o token CSRF.

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/orcamentos-mensais` | `200`, resumos do mês mais recente ao mais antigo. Aceita `?ano=2027` |
| GET | `/api/orcamentos-mensais/acompanhamento?competencia=AAAA-MM` | `200`, gastos e limites por categoria ou grupo para o mês |
| POST | `/api/orcamentos-mensais` | `201`, orçamento criado e cabeçalho `Location` |
| GET | `/api/orcamentos-mensais/{id}` | `200`, orçamento com as listas de entradas e despesas |
| DELETE | `/api/orcamentos-mensais/{id}` | `204`, orçamento e lançamentos excluídos |
| POST | `/api/orcamentos-mensais/{id}/entradas` ou `/despesas` | `201`, lançamento criado e cabeçalho `Location` |
| POST | `/api/orcamentos-mensais/{id}/despesas/importar-previsoes` | `200`, quantidade importada e orçamento atualizado |
| GET, PUT, DELETE | `/api/orcamentos-mensais/{id}/entradas/{itemId}` ou `/despesas/{itemId}` | `200` para consulta ou edição, `204` para exclusão |

Para criar um orçamento, envie `{"competencia":"2027-01"}`. Cada resumo inclui `id`, `competencia`, `totalEntradas`, `totalDespesas` e `saldoPrevisto`. O saldo é a diferença entre os totais, e a consulta de detalhe inclui também `entradas` e `despesas`.

O acompanhamento soma as despesas planejadas da mesma classificação. Para calcular o gasto realizado, abate as entradas das saídas no extrato do mês. Cada grupo considera as movimentações de todas as suas categorias antes de calcular a diferença. Se as entradas cobrirem as saídas, o gasto realizado é zero. Uma mesma movimentação pode aparecer na comparação da sua categoria e na de um grupo que a inclui. A resposta ordena os itens pelo percentual do limite utilizado. Uma classificação com previsão zerada e gasto realizado vem primeiro e é marcada como excedida. Quando não há orçamento, a API retorna `orcamentoId` como `null` e `itens` vazio.

Envie também `"importarGastosPrevistos":true` para criar o orçamento e importar os gastos previstos da conta na mesma transação. Em um orçamento já cadastrado, o endpoint de importação recebe uma requisição sem corpo e retorna `quantidadeImportada` (despesas criadas) e `orcamento`. Em ambos os casos, a API soma as previsões por categoria ou grupo orçamentário e cria uma despesa `FIXO` por total, inclusive quando já existe uma despesa com a mesma classificação. Se um total ultrapassar o limite de 17 dígitos inteiros de uma despesa, a operação inteira retorna `409` com o código `ORCAMENTO_IMPORTACAO_LIMITE_EXCEDIDO`.

Para criar ou editar uma entrada, envie `categoriaId` e `valor`. Para uma despesa, envie um único vínculo, `categoriaId` ou `grupoOrcamentarioId`, além de `tipo` e dos campos indicados abaixo. A categoria ou o grupo deve pertencer à conta da sessão. Cada operação de edição substitui os campos do lançamento.

| Tipo | Campos adicionais |
| --- | --- |
| `FIXO` | `valorInformado` |
| `PARCELA` | Somente `valorInformado` ou `percentualInformado`, de acordo com o último campo editado |
| `LISTA_VALORES` | `itens`, um array de objetos com `valor` e `comentario` |

Use decimais com ponto, como `"129.90"`. Valores informados aceitam até 17 dígitos inteiros e duas casas decimais. Porcentagens informadas aceitam até 17 dígitos inteiros e seis casas decimais. Os comentários aceitam até 500 caracteres. Uma lista vazia vale zero.

A resposta de despesa inclui o `valor` calculado, o `percentual` quando aplicável e os campos originalmente informados. A classificação é retornada em `categoriaId`, `categoriaNome`, `grupoOrcamentarioId` e `grupoOrcamentarioNome`, com `null` nos campos do vínculo ausente. O valor da parcela baseada em porcentagem é arredondado para centavos. Em uma parcela baseada em valor, a porcentagem é calculada com até seis casas decimais e vem como `null` quando o total de entradas é zero. Os totais e valores da resposta usam textos decimais com duas casas.

Dados inválidos retornam `400`. Orçamentos, lançamentos, categorias ou grupos inexistentes ou de outra conta retornam `404`. Cadastrar duas vezes a mesma competência na mesma conta retorna `409` com o código `ORCAMENTO_COMPETENCIA_DUPLICADA`.

## API de Grupo Orçamentário

Todas as rotas exigem [sessão](#sessão-do-aplicativo), e POST, PUT e DELETE exigem o token CSRF.

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/grupos-orcamentarios` | `200`, grupos da conta com suas categorias |
| GET | `/api/grupos-orcamentarios/{id}` | `200`, grupo da conta com suas categorias |
| POST | `/api/grupos-orcamentarios` | `201`, grupo criado e cabeçalho `Location` |
| PUT | `/api/grupos-orcamentarios/{id}` | `200`, grupo atualizado |
| DELETE | `/api/grupos-orcamentarios/{id}` | `204`, grupo e seus vínculos excluídos |

Para criar ou atualizar, envie `{"nome":"Despesas essenciais","categoriaIds":[1,2]}`. O nome é obrigatório, tem até 100 caracteres e é único por conta sem distinguir maiúsculas de minúsculas. Cada ID deve identificar uma categoria da conta, inclusive inativa, e aparecer uma vez na lista. Envie `[]` para um grupo sem vínculos. A mesma categoria pode pertencer a vários grupos.

As respostas incluem `id`, `nome` e `categorias`, uma lista de objetos com `id`, `nome` e `ativa`. O PUT substitui o nome e a lista de vínculos. Excluir um grupo preserva suas categorias. Quando uma categoria é excluída pelo cadastro de categorias, ela também sai dos grupos que a usavam.

Dados inválidos retornam `400`. Um grupo ou categoria inexistente ou de outra conta retorna `404`. Um nome já usado retorna `409` com código `GRUPO_ORCAMENTARIO_NOME_DUPLICADO`. Excluir um grupo vinculado a previsões de gastos ou despesas do Orçamento Mensal retorna `409` com código `GRUPO_ORCAMENTARIO_EM_USO`.

## API de Capital Reservado

As rotas abaixo usam o prefixo `/api/capital-reservado` e exigem [sessão](#sessão-do-aplicativo). POST, PUT e DELETE exigem o token CSRF.

| Método | Caminho | Resposta de sucesso |
| --- | --- | --- |
| GET | raiz do prefixo | `200`, listas de propósitos e reservas pendentes com o resumo da conta |
| GET | `/propositos` ou `/propositos/{id}` | `200`, lista ou detalhe dos propósitos da conta |
| POST | `/propositos` | `201`, propósito criado e cabeçalho `Location` |
| PUT | `/propositos/{id}` | `200`, propósito atualizado |
| DELETE | `/propositos/{id}` | `204`, propósito excluído |
| GET | `/reservas` ou `/reservas/{id}` | `200`, lista ou detalhe dos lançamentos pendentes da conta |
| POST | `/reservas` | `201`, lançamento criado e cabeçalho `Location` |
| PUT | `/reservas/{id}` | `200`, lançamento atualizado |
| DELETE | `/reservas/{id}` | `204`, lançamento excluído |
| GET | `/resumo` | `200`, totais dos propósitos e das reservas pendentes, com a conferência do valor esperado |
| PUT | `/valor-esperado` | `204`, valor esperado atualizado |
| POST | `/reservas/aplicar` | `204`, reservas pendentes aplicadas |

- Propósito — envie `{"nome":"Viagem","valorEstimado":"2000.00","localReserva":"RENDA_FIXA"}`. O valor estimado é opcional e pode ser zero. Os locais disponíveis são `RENDA_FIXA` e `POUPANCA`. No cadastro, `valorReservado` é opcional e começa em `"0.00"` quando omitido. Depois do cadastro, o saldo é atualizado ao aplicar os lançamentos.
- Reserva pendente — envie `{"propositoId":1,"valorReservado":"-25.50"}`. Valores positivos aumentam o saldo, e negativos reduzem o saldo, que pode ficar abaixo de zero. O agrupamento usa o local atual do propósito.
- Valor esperado — envie `{"valorEsperado":"120.00"}`. O valor é próprio da conta e começa em `"0.00"`. O resumo informa `valorEsperadoAtingido` quando a soma dos lançamentos pendentes é exatamente igual ao valor esperado. A conferência é informativa.

O resumo devolve `propositos` e `reservasPendentes`, cada um com `totalReservado` e um mapa `totaisPorLocal` com os dois locais. Os valores monetários das respostas são textos decimais com duas casas.

A aplicação soma o valor líquido de cada propósito ao saldo atual, remove os lançamentos aplicados e zera o valor esperado na mesma transação. Com a lista vazia, a requisição retorna `204` sem gravar alterações. Dados inválidos retornam `400`, e propósitos ou lançamentos inexistentes ou de outra conta retornam `404`. Excluir um propósito com saldo positivo ou lançamentos pendentes retorna `409` com o código `CAPITAL_RESERVADO_PROPOSITO_COM_SALDO_POSITIVO` ou `CAPITAL_RESERVADO_PROPOSITO_COM_RESERVAS_PENDENTES`.

## API de usuários

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| POST | `/api/usuarios` | `201`, conta criada por convite e cabeçalho `Location` |

Envie `email`, `codigoConvite` e `senha` em JSON no cadastro. O backend consome o convite na mesma transação que cria a conta. Senhas novas devem ter entre 8 e 128 caracteres e incluir pelo menos uma letra maiúscula, um número e um símbolo. O e-mail é único sem distinguir maiúsculas de minúsculas, inclusive no banco. As respostas de conta contêm `id`, `email` e `criadoEm`. A senha é armazenada como hash Argon2id.

A API expõe apenas o cadastro em `/api/usuarios`. Consulte a conta autenticada em `GET /api/sessao`. Para alterar o e-mail ou desativar uma conta, use os comandos administrativos. Os caminhos de `/api` fora das rotas públicas e dos grupos de recursos com regra de sessão retornam `403`. Use HTTPS fora do ambiente local.

Erros usam Problem Details. Dados inválidos retornam `400`, convites inválidos retornam `403`, e-mail duplicado retorna `409` e excesso de tentativas retorna `429`.

## Sessão do aplicativo

| Método | Endpoint | Resposta de sucesso |
| --- | --- | --- |
| GET | `/api/sessao/csrf` | `200`, token CSRF usado para entrar e sair |
| POST | `/api/sessao` | `204`, sessão iniciada |
| GET | `/api/sessao` | `200`, dados da conta autenticada |
| DELETE | `/api/sessao` | `204`, sessão encerrada |

O `POST` recebe `email` e `senha` como `application/x-www-form-urlencoded`. Para entrar, sair ou gravar dados da conta, preserve o cookie de sessão `JSESSIONID` recebido pelo cliente e envie o `token` de `/api/sessao/csrf` no cabeçalho indicado por `headerName`. Faça uma nova consulta de CSRF após entrar. A API retorna `401` para credenciais inválidas ou consulta sem sessão válida e `403` para token CSRF ausente ou inválido nas operações de sessão.

### Limites de tentativas

O backend aceita até 30 tentativas de login e 10 de cadastro por IP a cada minuto, com contadores separados. A partir da quinta falha de login em uma conta, o intervalo obrigatório começa em 30 segundos e aumenta a cada nova falha até 5 minutos. Um login bem-sucedido ou 15 minutos sem novas falhas limpa o histórico dessa conta. O e-mail é comparado sem distinguir maiúsculas de minúsculas.

Os bloqueios retornam `429` com o código `LIMITE_TENTATIVAS_EXCEDIDO` e o cabeçalho `Retry-After` em segundos. Os contadores ficam em memória por instância e são reiniciados com o backend. O endereço usado é o endereço remoto informado pelo servidor HTTP. Ao colocar um proxy na frente, configure a infraestrutura para reconhecer o IP do cliente apenas por meio de proxies confiáveis. Sem isso, clientes que chegam pelo mesmo proxy podem compartilhar o limite.

## Testes e builds

Backend, a partir de `backend/`:

```bash
./mvnw test
./mvnw verify
```

`verify` executa os testes e gera o JAR executável em `target/backend-0.0.1-SNAPSHOT.jar`.

Os testes de service verificam as regras de negócio; os de controller verificam HTTP, validação e erros. `CategoriaIntegrationTest` usa PostgreSQL 18 descartável via Testcontainers para verificar a atualização de um banco existente, o CRUD, o isolamento entre contas e as restrições no banco. O banco de teste é iniciado pelo Testcontainers.

`UsuarioIntegrationTest` verifica o cadastro, as operações sobre a própria conta e a sessão com PostgreSQL 18 via Testcontainers, incluindo o hash de senha, a unicidade do e-mail e a proteção da API.

`TransacaoIntegrationTest` verifica gravação, isolamento entre contas, paginação, filtros e integridade dos vínculos com PostgreSQL 18 via Testcontainers.

`PrevisaoGastoIntegrationTest` verifica a API de previsões de gastos, os totais por categoria, o zeramento por conta e as restrições do banco.

`DistribuicaoValorIntegrationTest` verifica os cálculos, a lista de gastos, o zeramento, a concorrência no primeiro uso e o isolamento entre contas com PostgreSQL 18 via Testcontainers.

`OrcamentoMensalIntegrationTest` verifica a API de orçamento mensal, os cálculos das parcelas e das listas, o isolamento entre contas e as restrições do banco.

`GrupoOrcamentarioIntegrationTest` verifica o cadastro e os vínculos dos grupos, a exclusão, o isolamento entre contas e as restrições do banco.

Sem acesso ao Docker, os testes de integração são marcados como **pulados**, enquanto os demais continuam executando. Para executar apenas a integração com Docker disponível:

```bash
./mvnw '-Dtest=*IntegrationTest' test
```

Frontend, a partir de `frontend/`:

```bash
npm run test:unit -- --run
npm run build
npm run lint
```

Os testes usam Vitest e Vue Test Utils com HTTP simulado. A suíte cobre o fluxo de acesso e as operações de categorias, transações, previsões de gastos, orçamentos mensais e grupos orçamentários. O build verifica TypeScript e gera arquivos em `dist/`. O script de lint existente aplica correções automáticas.

O proxy Vite é uma configuração de desenvolvimento. Ao hospedar `dist/`, configure o servidor para encaminhar `/api` ao backend na mesma origem e servir `index.html` para rotas do Vue Router, incluindo `/distribuicao-valor`, `/orcamentos-mensais`, `/orcamentos-mensais/{id}` e `/grupos-orcamentarios`.

Se aparecer `Non-resolvable parent POM` junto de `maven.logusinfo.com.br: Name or service not known`, o Maven está tentando acessar um espelho corporativo cujo domínio não foi encontrado. Confirme que o comando foi executado dentro de `backend/`, usando a configuração `.mvn/` deste projeto. No IntelliJ, caso a importação Maven ignore `maven.config`, selecione `backend/.mvn/settings.xml` como arquivo de configurações do Maven deste projeto e recarregue-o.
