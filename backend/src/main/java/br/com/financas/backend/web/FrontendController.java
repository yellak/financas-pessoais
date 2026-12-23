package br.com.financas.backend.web;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class FrontendController {

    @GetMapping(value = {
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
    String abrirPagina() {
        return "forward:/index.html";
    }
}
