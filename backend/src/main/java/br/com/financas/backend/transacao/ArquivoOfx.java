package br.com.financas.backend.transacao;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

import com.webcohesion.ofx4j.io.OFXHandler;
import com.webcohesion.ofx4j.io.OFXParseException;
import com.webcohesion.ofx4j.io.OFXSyntaxException;
import com.webcohesion.ofx4j.io.OFXV2ContentHandler;
import com.webcohesion.ofx4j.io.nanoxml.NanoXMLOFXReader;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

@Component
class ArquivoOfx {

    static final int MAX_LANCAMENTOS = 5000;
    private static final Pattern CODIFICACAO_XML = Pattern.compile(
            "(?i)<\\?xml\\s+[^>]*?encoding\\s*=\\s*['\"]([\\w.-]+)['\"]");
    private static final Pattern DATA_OFX = Pattern.compile(
            "[0-9]{8}(?:[0-9]{6}(?:\\.[0-9]+)?(?:\\[[^\\[\\]]+\\])?)?");
    private static final Pattern VALOR_OFX = Pattern.compile("[+-]?[0-9]{1,17}(?:[.,][0-9]{1,6})?");
    private static final Set<String> CAMPOS_TRANSACAO = Set.of(
            "DTPOSTED", "TRNAMT", "FITID", "NAME", "MEMO", "CORRECTFITID", "CORRECTACTION");
    private static final Set<String> CAMPOS_CONTA = Set.of("BANKID", "BRANCHID", "ACCTID");

    List<Lancamento> ler(byte[] bytes) {
        var extrato = new Extrato();
        var leitor = new NanoXMLOFXReader() {
            @Override
            protected void parseV2FromFirstElement(Reader reader) throws IOException, OFXParseException {
                lerXml(reader, extrato);
            }
        };
        leitor.setContentHandler(extrato);
        try {
            String texto = decodificar(bytes);
            leitor.parse(new StringReader(texto));
            return extrato.lancamentos();
        } catch (OFXParseException | IOException | IllegalArgumentException | IllegalStateException | DateTimeException e) {
            throw new ImportacaoOfxException(ImportacaoOfxException.Motivo.ARQUIVO_INVALIDO);
        }
    }

    private static void lerXml(Reader texto, Extrato extrato) throws IOException, OFXParseException {
        try {
            var fabrica = SAXParserFactory.newDefaultInstance();
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var parser = fabrica.newSAXParser().getXMLReader();
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            parser.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var handler = new OFXV2ContentHandler(extrato);
            parser.setContentHandler(handler);
            parser.setErrorHandler(handler);
            parser.parse(new InputSource(texto));
        } catch (ParserConfigurationException | SAXException e) {
            throw new OFXParseException(e);
        }
    }

    private static String decodificar(byte[] bytes) throws IOException {
        if (bytes.length >= 2 && ((bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xfe)
                || (bytes[0] == (byte) 0xfe && bytes[1] == (byte) 0xff))) {
            return StandardCharsets.UTF_16.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        }
        var prefixo = new String(bytes, 0, Math.min(bytes.length, 4096), StandardCharsets.ISO_8859_1);
        var xml = CODIFICACAO_XML.matcher(prefixo);
        String charset = xml.find() ? xml.group(1) : codificacaoSgml(prefixo);
        return Charset.forName(charset).newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    }

    private static String codificacaoSgml(String prefixo) {
        var cabecalho = prefixo.split("<", 2)[0];
        String encoding = "UTF-8";
        String charset = null;
        for (String linha : cabecalho.lines().toList()) {
            var campo = linha.split(":", 2);
            if (campo.length == 2 && "ENCODING".equalsIgnoreCase(campo[0].strip())) {
                encoding = campo[1].strip();
            } else if (campo.length == 2 && "CHARSET".equalsIgnoreCase(campo[0].strip())) {
                charset = campo[1].strip();
            }
        }

        if (charset != null && !charset.isBlank() && !"NONE".equalsIgnoreCase(charset)) {
            encoding = charset;
        }
        return switch (encoding.toUpperCase(Locale.ROOT)) {
            case "NONE", "UNICODE", "65001" -> "UTF-8";
            case "USASCII" -> "US-ASCII";
            default -> encoding.matches("125[0-8]") ? "windows-" + encoding : encoding;
        };
    }

    record Identificacao(String conta, String codigo) {
        boolean completa() {
            return conta != null && codigo != null;
        }
    }

    record Lancamento(LocalDate data, String descricao, BigDecimal valor, Identificacao identificacao) {
    }

    private record Demonstrativo(String tipo, Map<String, String> conta, List<Map<String, String>> transacoes) {
        Demonstrativo(String tipo) {
            this(tipo, new HashMap<>(), new ArrayList<>());
        }
    }

    private static class Extrato implements OFXHandler {
        private final Deque<String> caminho = new ArrayDeque<>();
        private final List<Demonstrativo> demonstrativos = new ArrayList<>();
        private final Map<String, String> instituicao = new HashMap<>();
        private Demonstrativo demonstrativo;
        private Map<String, String> transacao;
        private boolean raizFechada;
        private int total;

        @Override
        public void onHeader(String tag, String valor) {
            // O cabeçalho já foi usado para selecionar a codificação e a sintaxe.
        }

        @Override
        public void startAggregate(String tag) throws OFXSyntaxException {
            String pai = caminho.peek();
            if (caminho.size() >= 64 || (pai == null && !"OFX".equals(tag))) {
                throw new OFXSyntaxException();
            }
            if (("STMTRS".equals(tag) && "STMTTRNRS".equals(pai))
                    || ("CCSTMTRS".equals(tag) && "CCSTMTTRNRS".equals(pai))) {
                if (demonstrativo != null) throw new OFXSyntaxException();
                demonstrativo = new Demonstrativo(tag);
            }
            if (demonstrativo != null && "STMTTRN".equals(tag) && "BANKTRANLIST".equals(pai)) {
                if (++total > MAX_LANCAMENTOS) {
                    throw new ImportacaoOfxException(ImportacaoOfxException.Motivo.MUITOS_LANCAMENTOS);
                }
                transacao = new HashMap<>();
            }
            caminho.push(tag);
        }

        @Override
        public void onElement(String tag, String valor) {
            String pai = caminho.peek();
            if (transacao != null && "STMTTRN".equals(pai) && CAMPOS_TRANSACAO.contains(tag)) {
                transacao.put(tag, valor);
            } else if (demonstrativo != null && ("BANKACCTFROM".equals(pai) || "CCACCTFROM".equals(pai))
                    && CAMPOS_CONTA.contains(tag)) {
                demonstrativo.conta().put(tag, valor);
            } else if (demonstrativo != null && demonstrativo.tipo().equals(pai) && "CURDEF".equals(tag)
                    && !"BRL".equalsIgnoreCase(valor)) {
                throw new ImportacaoOfxException(ImportacaoOfxException.Motivo.MOEDA_INCOMPATIVEL);
            } else if ("FI".equals(pai) && caminho.contains("SONRS") && ("ORG".equals(tag) || "FID".equals(tag))) {
                instituicao.put(tag, valor);
            }
        }

        @Override
        public void endAggregate(String tag) throws OFXSyntaxException {
            if (!tag.equals(caminho.peek())) {
                // O leitor XML sinaliza o fim de folhas vazias mesmo sem iniciar um agregado.
                if (caminho.contains(tag)) throw new OFXSyntaxException();
                return;
            }
            caminho.pop();
            if ("STMTTRN".equals(tag) && transacao != null) {
                demonstrativo.transacoes().add(transacao);
                transacao = null;
            } else if (demonstrativo != null && demonstrativo.tipo().equals(tag)) {
                demonstrativos.add(demonstrativo);
                demonstrativo = null;
            } else if ("OFX".equals(tag)) {
                raizFechada = caminho.isEmpty();
            }
        }

        List<Lancamento> lancamentos() throws OFXSyntaxException {
            if (!raizFechada || demonstrativos.isEmpty()) throw new OFXSyntaxException();
            var lancamentos = new ArrayList<Lancamento>();
            for (var extrato : demonstrativos) {
                String conta = contaOrigem(extrato);
                for (var dados : extrato.transacoes()) {
                    lancamentos.add(lancamento(conta, dados));
                }
            }
            return lancamentos;
        }

        private String contaOrigem(Demonstrativo extrato) {
            var dados = extrato.conta();
            String conta = componenteConta(dados.get("ACCTID"), 64);
            if (conta == null) return null;
            if ("CCSTMTRS".equals(extrato.tipo())) {
                String org = componenteConta(instituicao.get("ORG"), 32);
                String fid = componenteConta(instituicao.get("FID"), 32);
                if (org == null || fid == null) return null;
                return "cartao:%d:%s:%s;;%s".formatted(org.length(), org, fid, conta);
            }
            String banco = componenteConta(dados.get("BANKID"), 32);
            String agencia = componenteConta(dados.get("BRANCHID"), 32);
            if (banco == null || (agencia == null && dados.containsKey("BRANCHID")
                    && !dados.get("BRANCHID").isBlank())) return null;
            return banco + ";" + (agencia == null ? "" : agencia) + ";" + conta;
        }

        private Lancamento lancamento(String conta, Map<String, String> dados) {
            if (dados.containsKey("CORRECTFITID") || dados.containsKey("CORRECTACTION")) {
                throw new ImportacaoOfxException(ImportacaoOfxException.Motivo.CORRECAO_INCOMPATIVEL);
            }
            String dataOfx = dados.get("DTPOSTED");
            LocalDate data = dataOfx == null ? null
                    : LocalDate.parse(validar(dataOfx, DATA_OFX).substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
            String valorOfx = dados.get("TRNAMT");
            BigDecimal valor = valorOfx == null ? null : new BigDecimal(validar(valorOfx, VALOR_OFX).replace(',', '.'));
            String descricao = dados.getOrDefault("NAME", "");
            if (descricao.isBlank()) descricao = dados.getOrDefault("MEMO", "");

            String codigo = identificador(dados.get("FITID"), 255);
            return new Lancamento(data, descricao, valor, new Identificacao(conta, codigo));
        }
    }

    private static String validar(String texto, Pattern padrao) {
        if (!padrao.matcher(texto).matches()) throw new IllegalArgumentException();
        return texto;
    }

    private static String identificador(String texto, int limite) {
        if (texto == null || texto.isBlank() || texto.length() > limite
                || texto.chars().anyMatch(Character::isISOControl)) return null;
        return texto.strip();
    }

    private static String componenteConta(String texto, int limite) {
        return texto != null && texto.indexOf(';') >= 0 ? null : identificador(texto, limite);
    }
}
