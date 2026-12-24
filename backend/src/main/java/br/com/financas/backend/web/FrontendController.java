package br.com.financas.backend.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class FrontendController {

    private final Resource pagina = new ClassPathResource("static/index.html");

    @GetMapping(value = {
            "/",
            "/index.html",
            "/login",
            "/conexao",
            "/dashboard",
            "/categorias",
            "/transacoes",
            "/transacoes/importacao",
            "/previsoes-gastos",
            "/distribuicao-valor",
            "/orcamentos-mensais",
            "/orcamentos-mensais/{id:[0-9]+}",
            "/grupos-orcamentarios",
            "/capital-reservado",
            "/capital-reservado/reservar"
    }, produces = MediaType.TEXT_HTML_VALUE)
    ResponseEntity<Resource> abrirPagina() {
        if (!pagina.exists()) {
            return ResponseEntity.notFound().build();
        }
        // Os JARs reproduzíveis podem atribuir a mesma data ao HTML em builds diferentes.
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).cacheControl(CacheControl.noStore()).body(pagina);
    }
}
